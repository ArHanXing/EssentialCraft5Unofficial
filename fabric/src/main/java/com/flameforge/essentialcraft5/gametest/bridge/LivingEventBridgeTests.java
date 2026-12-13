package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.registry.ECGuns;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingEvent.LivingJumpEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingEvent.LivingVisibilityEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingFallEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingHealEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingKnockBackEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.MobEffectEvent.Applicable;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerEvent.BreakSpeed;
import com.flameforge.essentialcraft5.shim.event.tick.EntityTickEvent;
import com.flameforge.essentialcraft5.shim.event.tick.PlayerTickEvent;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

@GameTestHolder(ShimLoading.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LivingEventBridgeTests {
    private LivingEventBridgeTests() {
    }

    private static Pig pig(GameTestHelper helper) {
        Pig pig = helper.spawn(EntityType.PIG, 2, 1, 2);
        pig.setNoAi(true);
        return pig;
    }

    @GameTest(template = "empty")
    public static void fabricLivingHeal(GameTestHelper helper) {
        Pig pig = pig(helper);
        pig.setHealth(2F);
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(pig, LivingHealEvent.class, event -> {
                if (event.getAmount() == 1F) {
                    event.setAmount(3F);
                } else if (event.getAmount() == 2F) {
                    event.setCanceled(true);
                } else {
                    event.setAmount(-1F);
                }
            });
            pig.heal(1F);
            helper.assertTrue(pig.getHealth() == 5F, "治疗量应改成 3");
            pig.heal(2F);
            pig.heal(4F);
            helper.assertTrue(pig.getHealth() == 5F, "取消和负治疗都不能改变生命");
            listeners.expect(helper, LivingHealEvent.class, LivingHealEvent.class, LivingHealEvent.class);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingFall(GameTestHelper helper) {
        Pig pig = pig(helper);
        float before = pig.getHealth();
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(pig, LivingFallEvent.class, event -> {
                if (event.getDistance() == 12F) {
                    event.setCanceled(true);
                } else {
                    event.setDistance(7F);
                    event.setDamageMultiplier(0.5F);
                }
            });
            helper.assertFalse(pig.causeFallDamage(12F, 1F, pig.damageSources().fall()), "取消摔落应返回假");
            helper.assertTrue(pig.getHealth() == before, "取消摔落不扣血");
            helper.assertTrue(pig.causeFallDamage(10F, 1F, pig.damageSources().fall()), "第二次摔落应该有效");
            helper.assertTrue(pig.getHealth() == before - 2F, "七格摔落乘一半应扣两点");
            listeners.expect(helper, LivingFallEvent.class, LivingFallEvent.class);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingKnockback(GameTestHelper helper) {
        Pig pig = pig(helper);
        pig.setDeltaMovement(Vec3.ZERO);
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(pig, LivingKnockBackEvent.class, event -> {
                if (event.getStrength() == 2F) {
                    event.setCanceled(true);
                } else {
                    event.setStrength(0.5F);
                    event.setRatioX(0D);
                    event.setRatioZ(1D);
                }
            });
            pig.knockback(2D, 1D, 0D);
            helper.assertTrue(pig.getDeltaMovement().equals(Vec3.ZERO), "取消击退仍改变了速度");
            pig.knockback(1D, 1D, 0D);
            Vec3 motion = pig.getDeltaMovement();
            helper.assertTrue(motion.x == 0D && motion.z == -0.5D, "击退方向和强度都要写回");
            listeners.expect(helper, LivingKnockBackEvent.class, LivingKnockBackEvent.class);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingEffectRules(GameTestHelper helper) {
        Husk husk = helper.spawn(EntityType.HUSK, 2, 1, 2);
        Pig source = helper.spawn(EntityType.PIG, 1, 1, 1);
        MobEffectInstance poison = new MobEffectInstance(MobEffects.POISON, 80);
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(husk, Applicable.class, event -> {
                if (event.getEffectInstance().getEffect() == MobEffects.POISON) {
                    helper.assertTrue(event.getEffectSource() == source, "普通添加丢失了效果来源");
                    event.setResult(Applicable.Result.APPLY);
                } else if (event.getEffectInstance().getEffect() == MobEffects.MOVEMENT_SPEED) {
                    helper.assertTrue(event.getEffectSource() == source, "强制添加丢失了效果来源");
                    event.setResult(Applicable.Result.DO_NOT_APPLY);
                } else {
                    helper.assertTrue(event.getEffectSource() == null, "无来源添加不应沿用前次来源");
                }
            });
            helper.assertFalse(husk.canBeAffected(poison), "原版判定中尸壳应免疫中毒");
            listeners.expect(helper);
            helper.assertTrue(husk.addEffect(poison, source), "允许后尸壳应能中毒");
            husk.forceAddEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80), source);
            helper.assertFalse(husk.hasEffect(MobEffects.MOVEMENT_SPEED), "强制添加仍应遵循拒绝结果");
            helper.assertTrue(husk.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80)), "默认结果应沿用原版判定");
            listeners.expect(helper, Applicable.class, Applicable.class, Applicable.class);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingVisibility(GameTestHelper helper) {
        Pig pig = pig(helper);
        Player observer = helper.makeMockPlayer(GameType.SURVIVAL);
        double before = pig.getVisibilityPercent(observer);
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(pig, LivingVisibilityEvent.class, event -> {
                event.modifyVisibility(event.getLookingEntity() == observer ? 0.5D : -1D);
                event.modifyVisibility(0.5D);
            });
            helper.assertTrue(pig.getVisibilityPercent(observer) == before * 0.25D, "可见度应在原值上连续相乘");
            helper.assertTrue(pig.getVisibilityPercent(null) == 0D, "没有观察者时仍应发事件，负数按零算");
            listeners.expect(helper, LivingVisibilityEvent.class, LivingVisibilityEvent.class);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingTickCancellation(GameTestHelper helper) {
        Pig pig = pig(helper);
        MobEffectInstance effect = new MobEffectInstance(MobEffects.GLOWING, 80);
        pig.addEffect(effect);
        int before = pig.tickCount;
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(pig, EntityTickEvent.Pre.class, event -> event.setCanceled(pig.tickCount == before + 1));
            listeners.on(pig, EntityTickEvent.Post.class, event -> {});
            helper.getLevel().tickNonPassenger(pig);
            listeners.expect(helper, EntityTickEvent.Pre.class);
            helper.assertTrue(effect.getDuration() == 80, "取消实体刻后药水仍在倒计时");
            helper.getLevel().tickNonPassenger(pig);
            listeners.expect(helper, EntityTickEvent.Pre.class, EntityTickEvent.Post.class);
            helper.assertTrue(effect.getDuration() == 79, "恢复实体刻后药水应减少一刻");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingPassengerTick(GameTestHelper helper) {
        Pig mount = pig(helper);
        Pig passenger = helper.spawn(EntityType.PIG, 1, 1, 1);
        passenger.setNoAi(true);
        helper.assertTrue(passenger.startRiding(mount, true), "无法建立骑乘关系");
        passenger.setDeltaMovement(1D, 2D, 3D);
        MobEffectInstance effect = new MobEffectInstance(MobEffects.GLOWING, 80);
        passenger.addEffect(effect);
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(passenger, EntityTickEvent.Pre.class, event -> {
                helper.assertTrue(passenger.getDeltaMovement().equals(Vec3.ZERO), "乘客刻应在速度清零后发出");
                event.setCanceled(true);
            });
            listeners.on(passenger, EntityTickEvent.Post.class, event -> {});
            passenger.rideTick();
            listeners.expect(helper, EntityTickEvent.Pre.class);
            helper.assertTrue(effect.getDuration() == 80, "取消后仍执行了乘客刻");
            helper.assertTrue(passenger.isPassenger() && passenger.distanceToSqr(mount) < 2D, "取消后乘客没有跟随坐骑");
        }
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(passenger, EntityTickEvent.Pre.class, event -> {});
            listeners.on(passenger, EntityTickEvent.Post.class, event -> {});
            passenger.rideTick();
            listeners.expect(helper, EntityTickEvent.Pre.class, EntityTickEvent.Post.class);
            helper.assertTrue(effect.getDuration() == 79, "放行后乘客应只走一刻");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingPlayerTickAndJump(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(helper.absolutePos(new BlockPos(2, 1, 2)), 0F, 0F);
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(player, EntityTickEvent.Pre.class, event -> {});
            listeners.on(player, PlayerTickEvent.Pre.class, event -> {});
            listeners.on(player, PlayerTickEvent.Post.class, event -> {});
            listeners.on(player, EntityTickEvent.Post.class, event -> {});
            listeners.on(player, LivingJumpEvent.class, event ->
                    helper.assertTrue(player.getDeltaMovement().y > 0D, "起跳事件应在竖直速度写入后发出"));
            helper.getLevel().tickNonPassenger(player);
            listeners.expect(helper, EntityTickEvent.Pre.class, PlayerTickEvent.Pre.class,
                    PlayerTickEvent.Post.class, EntityTickEvent.Post.class);
            player.jumpFromGround();
            listeners.expect(helper, LivingJumpEvent.class);
            player.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(0D);
            player.jumpFromGround();
            listeners.expect(helper);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingBreakSpeed(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockState state = Blocks.DIRT.defaultBlockState();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        float before = state.getDestroyProgress(player, helper.getLevel(), pos);
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(player, BreakSpeed.class, event -> {
                helper.assertTrue(event.getState() == state, "挖掘方块不符");
                if (event.getPosition().isPresent()) {
                    helper.assertTrue(pos.equals(event.getPosition().get()), "挖掘坐标不符");
                    event.setNewSpeed(event.getOriginalSpeed() * 2F);
                } else {
                    event.setCanceled(true);
                }
            });
            float changed = state.getDestroyProgress(player, helper.getLevel(), pos);
            helper.assertTrue(before > 0F && changed == before * 2F, "挖掘速度没有翻倍");
            helper.assertTrue(player.getDestroySpeed(state) == -1F, "直接查询不应沿用上次坐标，取消时返回负一");
            listeners.expect(helper, BreakSpeed.class, BreakSpeed.class);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingContinueUse(GameTestHelper helper) {
        Husk husk = helper.spawn(EntityType.HUSK, 2, 1, 2);
        husk.setNoAi(true);
        ItemStack shield = new ItemStack(Items.SHIELD);
        husk.setItemInHand(InteractionHand.MAIN_HAND, shield);
        husk.startUsingItem(InteractionHand.MAIN_HAND);
        ItemStack replacement = shield.copy();
        husk.setItemInHand(InteractionHand.MAIN_HAND, replacement);
        husk.tick();
        helper.assertTrue(husk.getUseItem() == replacement, "同种盾牌换对象后应接着使用");
        husk.stopUsingItem();

        ItemStack stack = new ItemStack(ECGuns.RIFLE.get());
        husk.setItemInHand(InteractionHand.MAIN_HAND, stack);
        husk.startUsingItem(InteractionHand.MAIN_HAND);
        helper.assertTrue(husk.isUsingItem(), "物品没有开始使用");
        husk.setItemInHand(InteractionHand.MAIN_HAND, stack.copy());
        husk.tick();
        helper.assertFalse(husk.isUsingItem(), "同种但部件无效的替换物品应中断使用");
        helper.succeed();
    }
}
