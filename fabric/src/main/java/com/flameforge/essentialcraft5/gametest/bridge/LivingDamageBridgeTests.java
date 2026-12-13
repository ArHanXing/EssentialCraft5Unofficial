package com.flameforge.essentialcraft5.gametest.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.flameforge.essentialcraft5.gametest.ProtectionFrameworkTests;
import com.flameforge.essentialcraft5.gun.RayHitGate;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECGuns;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingAttackEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingDamageEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingHurtEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.ShieldBlockEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.EventPriority;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import com.flameforge.essentialcraft5.util.ECShieldBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

@GameTestHolder(ShimLoading.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LivingDamageBridgeTests {
    private LivingDamageBridgeTests() {
    }

    private static final class Trace implements AutoCloseable {
        private final LivingEntity target;
        private final List<String> stages = new ArrayList<>();
        private final List<Consumer<?>> listeners = new ArrayList<>();

        Trace(LivingEntity target) {
            this.target = target;
            listen(LivingAttackEvent.class, e -> stages.add("攻击 " + e.getAmount()));
            listen(ShieldBlockEvent.class, e -> stages.add("举盾 " + e.getOriginalBlockedDamage()));
            listen(LivingHurtEvent.class, e -> stages.add("受伤 " + e.getAmount()));
            listen(LivingDamageEvent.class, e -> stages.add("扣血 " + e.getAmount()));
        }

        <T extends LivingEvent> void listen(Class<T> type, Consumer<T> action) {
            Consumer<T> listener = event -> {
                if (event.getEntity() == target) {
                    action.accept(event);
                }
            };
            ShimLoading.GAME_BUS.addListener(EventPriority.HIGHEST, true, type, listener);
            listeners.add(listener);
        }

        void check(GameTestHelper helper, String... expected) {
            helper.assertTrue(stages.equals(List.of(expected)), "伤害阶段应为 " + List.of(expected) + "，实际 " + stages);
            stages.clear();
        }

        @Override
        public void close() {
            listeners.forEach(ShimLoading.GAME_BUS::unregister);
        }
    }

    private static Husk target(GameTestHelper helper) {
        Husk husk = helper.spawn(EntityType.HUSK, new BlockPos(2, 1, 1));
        husk.setNoAi(true);
        husk.getAttribute(Attributes.ARMOR).setBaseValue(0D);
        husk.setHealth(20F);
        return husk;
    }

    private static DamageSource melee(GameTestHelper helper) {
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(2, 1, 3));
        pig.setNoAi(true);
        return pig.damageSources().mobAttack(pig);
    }

    private static Husk blocking(GameTestHelper helper) {
        Husk husk = target(helper);
        husk.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        husk.startUsingItem(InteractionHand.OFF_HAND);
        // 举盾五刻后才会挡，重置朝向让攻击者在正前方。
        for (int i = 0; i < 6; i++) {
            husk.tick();
        }
        Vec3 pos = helper.absoluteVec(new Vec3(2.5D, 1D, 1.5D));
        husk.moveTo(pos.x, pos.y, pos.z, 0F, 0F);
        husk.setYHeadRot(0F);
        husk.setYBodyRot(0F);
        husk.invulnerableTime = 0;
        helper.assertTrue(husk.isBlocking(), "尸壳还没有举起盾");
        return husk;
    }

    private static void expectHealth(GameTestHelper helper, LivingEntity entity, float expected) {
        helper.assertTrue(Math.abs(entity.getHealth() - expected) < 0.001F,
                "生命应为 " + expected + "，实际 " + entity.getHealth());
    }

    private static void changeDamage(GameTestHelper helper, LivingEntity target) {
        target.setAbsorptionAmount(2F);
        try (Trace trace = new Trace(target)) {
            trace.listen(LivingHurtEvent.class, event -> event.setAmount(5F));
            trace.listen(LivingDamageEvent.class, event -> event.setAmount(1F));
            target.hurt(target.damageSources().generic(), 6F);
            trace.check(helper, "攻击 6.0", "受伤 6.0", "扣血 3.0");
            expectHealth(helper, target, 19F);
            helper.assertTrue(target.getAbsorptionAmount() == 0F, "改扣血量不能退还黄心");
        }
    }

    @GameTest(template = "empty")
    public static void fabricDamageMobChanges(GameTestHelper helper) {
        changeDamage(helper, target(helper));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricDamagePlayerChanges(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        player.getAbilities().invulnerable = false;
        changeDamage(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricDamagePlayerDifficulty(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        player.getAbilities().invulnerable = false;
        float scaled = switch (helper.getLevel().getDifficulty()) {
            case PEACEFUL -> 0F;
            case EASY -> 4F;
            case NORMAL -> 6F;
            case HARD -> 9F;
        };
        try (Trace trace = new Trace(player)) {
            player.hurt(melee(helper), 6F);
            if (scaled == 0F) {
                trace.check(helper);
            } else {
                trace.check(helper, "攻击 " + scaled, "受伤 " + scaled, "扣血 " + scaled);
            }
            expectHealth(helper, player, 20F - scaled);
        }
        helper.succeed();
    }

    private static RayHitGate.Watch zeroRay(ServerPlayer shooter, ServerPlayer player) {
        DamageSource source = new DamageSource(ECDamageTypes.holder(player.level(), ECGuns.MRU_RAY), null, shooter);
        return RayHitGate.observe(player, source, 0F);
    }

    @GameTest(template = "empty")
    public static void fabricDamageZeroRay(GameTestHelper helper) {
        ServerPlayer shooter = ProtectionFrameworkTests.realPlayer(helper, UUID.randomUUID(), "ec5-zero-from");
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper, UUID.randomUUID(), "ec5-zero-to");
        MinecraftServer server = helper.getLevel().getServer();
        boolean pvp = server.isPvpAllowed();
        try {
            server.setPvpAllowed(true);
            try (Trace trace = new Trace(player)) {
                helper.assertFalse(zeroRay(shooter, player).attackAllowed(), "出生无敌时不能命中");
                trace.check(helper);
            }
            for (int i = 0; i <= 60; i++) {
                player.tick();
            }
            float before = player.getHealth();
            try (Trace trace = new Trace(player)) {
                server.setPvpAllowed(false);
                helper.assertFalse(zeroRay(shooter, player).attackAllowed(), "关闭 PvP 时不能命中");
                server.setPvpAllowed(true);
                player.hurt(player.damageSources().generic(), 0F);
                trace.check(helper);

                RayHitGate.Watch hit = zeroRay(shooter, player);
                helper.assertTrue(hit.attackAllowed() && !hit.hurtResult(), "零倍率只算命中，不应扣血");
                trace.check(helper, "攻击 0.0");
                trace.listen(LivingAttackEvent.class, event -> event.setCanceled(true));
                helper.assertFalse(zeroRay(shooter, player).attackAllowed(), "被取消的零倍率攻击不能命中");
                trace.check(helper, "攻击 0.0");
                expectHealth(helper, player, before);
            }
        } finally {
            server.setPvpAllowed(pvp);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricDamageCancelAttack(GameTestHelper helper) {
        Husk husk = target(helper);
        try (Trace trace = new Trace(husk)) {
            trace.listen(LivingAttackEvent.class, event -> event.setCanceled(true));
            helper.assertFalse(husk.hurt(melee(helper), 6F), "攻击被取消应当返回 false");
            trace.check(helper, "攻击 6.0");
            expectHealth(helper, husk, 20F);
            helper.assertTrue(husk.invulnerableTime == 0, "取消攻击不应开启无敌帧");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricDamageCancelHurt(GameTestHelper helper) {
        Husk husk = target(helper);
        husk.setAbsorptionAmount(2F);
        try (Trace trace = new Trace(husk)) {
            trace.listen(LivingHurtEvent.class, event -> event.setCanceled(true));
            husk.hurt(melee(helper), 6F);
            trace.check(helper, "攻击 6.0", "受伤 6.0");
            expectHealth(helper, husk, 20F);
            helper.assertTrue(husk.getAbsorptionAmount() == 2F, "取消受伤应保留黄心");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricDamageCancelFinal(GameTestHelper helper) {
        Husk husk = target(helper);
        husk.setAbsorptionAmount(2F);
        try (Trace trace = new Trace(husk)) {
            trace.listen(LivingDamageEvent.class, event -> event.setCanceled(true));
            husk.hurt(melee(helper), 6F);
            trace.check(helper, "攻击 6.0", "受伤 6.0", "扣血 4.0");
            expectHealth(helper, husk, 20F);
            helper.assertTrue(husk.getAbsorptionAmount() == 0F, "取消扣血前黄心已经消耗");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricDamageFullBlock(GameTestHelper helper) {
        Husk husk = blocking(helper);
        DamageSource source = melee(helper);
        try (Trace trace = new Trace(husk)) {
            husk.hurt(source, 6F);
            trace.check(helper, "攻击 6.0", "举盾 6.0", "受伤 0.0");
            expectHealth(helper, husk, 20F);
            helper.assertTrue(ECShieldBlocks.fullyShielded(husk, source, 0F), "整挡没有进入本刻格挡记录");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricDamagePartialBlock(GameTestHelper helper) {
        Husk husk = blocking(helper);
        DamageSource source = melee(helper);
        try (Trace trace = new Trace(husk)) {
            trace.listen(ShieldBlockEvent.class, event -> event.setBlockedDamage(2F));
            helper.assertTrue(husk.hurt(source, 6F), "部分格挡仍应命中");
            trace.check(helper, "攻击 6.0", "举盾 6.0", "受伤 4.0", "扣血 4.0");
            expectHealth(helper, husk, 16F);
            helper.assertFalse(ECShieldBlocks.fullyShielded(husk, source, 0F), "部分格挡不算整挡");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricDamageCancelBlock(GameTestHelper helper) {
        Husk husk = blocking(helper);
        DamageSource source = melee(helper);
        try (Trace trace = new Trace(husk)) {
            trace.listen(ShieldBlockEvent.class, event -> event.setCanceled(true));
            husk.hurt(source, 6F);
            trace.check(helper, "攻击 6.0", "举盾 6.0", "受伤 6.0", "扣血 6.0");
            expectHealth(helper, husk, 14F);
            helper.assertFalse(ECShieldBlocks.fullyShielded(husk, source, 0F), "取消格挡不能留下整挡记录");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricDamageCooldown(GameTestHelper helper) {
        Husk husk = target(helper);
        DamageSource source = melee(helper);
        try (Trace trace = new Trace(husk)) {
            husk.hurt(source, 6F);
            trace.check(helper, "攻击 6.0", "受伤 6.0", "扣血 6.0");
            helper.assertTrue(husk.invulnerableTime > 10, "第一下后应有无敌帧");
            helper.assertFalse(husk.hurt(source, 4F), "较轻的第二下应被吞掉");
            trace.check(helper, "攻击 4.0");
            expectHealth(helper, husk, 14F);
            husk.hurt(source, 9F);
            trace.check(helper, "攻击 9.0", "受伤 3.0", "扣血 3.0");
            expectHealth(helper, husk, 11F);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricDamageLethal(GameTestHelper helper) {
        Husk husk = target(helper);
        husk.setHealth(5F);
        try (Trace trace = new Trace(husk)) {
            husk.hurt(melee(helper), 6F);
            trace.check(helper, "攻击 6.0", "受伤 6.0", "扣血 6.0");
            helper.assertTrue(husk.isDeadOrDying(), "致死伤害应该结算");
            husk.hurt(melee(helper), 1F);
            trace.check(helper);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricDamageEarlyRejection(GameTestHelper helper) {
        Husk husk = target(helper);
        try (Trace trace = new Trace(husk)) {
            husk.setInvulnerable(true);
            husk.hurt(melee(helper), 6F);
            husk.setInvulnerable(false);
            husk.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 100));
            husk.hurt(husk.damageSources().inFire(), 2F);
            trace.check(helper);
            expectHealth(helper, husk, 20F);
        }
        Player player = helper.makeMockPlayer();
        player.getAbilities().invulnerable = true;
        try (Trace trace = new Trace(player)) {
            player.hurt(player.damageSources().generic(), 6F);
            trace.check(helper);
        }
        helper.succeed();
    }
}
