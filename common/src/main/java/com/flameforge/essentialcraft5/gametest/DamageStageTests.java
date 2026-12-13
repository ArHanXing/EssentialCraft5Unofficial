package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.event.damage.DamageStages;
import com.flameforge.essentialcraft5.event.damage.ECDamageHooks;
import com.flameforge.essentialcraft5.event.damage.ECLivingHurtEvent;
import com.flameforge.essentialcraft5.util.ECLandedHit;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

// 受击的用尸壳不用僵尸，白天不会被晒着
@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class DamageStageTests {

    private static final String EMPTY = "empty";
    private static final float EPS = 1.0E-3F;

    private DamageStageTests() {
    }

    private static final class Recorder implements AutoCloseable {
        final LivingEntity victim;
        final List<String> log = new ArrayList<>();
        final List<DamageContainer> containers = new ArrayList<>();
        float preAfterAbsorption = Float.NaN;
        boolean postLanded;
        float postAbsorbed = Float.NaN;
        boolean cancelIncoming;
        boolean cancelHurt;
        private final List<Consumer<? extends Event>> listeners = new ArrayList<>();

        Recorder(LivingEntity victim) {
            this.victim = victim;
            listen(LivingIncomingDamageEvent.class, true, e -> {
                if (e.getEntity() == victim) {
                    log.add("A " + e.getAmount());
                    containers.add(e.getContainer());
                    if (cancelIncoming) {
                        e.setCanceled(true);
                    }
                }
            });
            listen(ECLivingHurtEvent.class, true, e -> {
                if (e.getEntity() == victim) {
                    log.add("H " + e.getAmount());
                    containers.add(e.getContainer());
                    if (cancelHurt) {
                        e.setCanceled(true);
                    }
                }
            });
            listen(LivingDamageEvent.Pre.class, false, e -> {
                if (e.getEntity() == victim) {
                    log.add("Pre " + e.getNewDamage());
                    containers.add(e.getContainer());
                    preAfterAbsorption = DamageStages.afterAbsorption(e);
                }
            });
            listen(LivingDamageEvent.Post.class, false, e -> {
                if (e.getEntity() == victim) {
                    log.add("Post " + e.getNewDamage());
                    containers.add(ECDamageHooks.current(victim));
                    postLanded = ECLandedHit.landed(e);
                    postAbsorbed = ECLandedHit.absorbed(e);
                }
            });
            listen(LivingDeathEvent.class, false, e -> {
                if (e.getEntity() == victim) {
                    log.add("Death");
                }
            });
        }

        private <T extends Event> void listen(Class<T> type, boolean receiveCanceled, Consumer<T> consumer) {
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, receiveCanceled, type, consumer);
            listeners.add(consumer);
        }

        void clear() {
            log.clear();
            containers.clear();
        }

        boolean oneContainer() {
            for (DamageContainer container : containers) {
                if (container == null || container != containers.get(0)) {
                    return false;
                }
            }
            return !containers.isEmpty();
        }

        @Override
        public void close() {
            for (Consumer<? extends Event> listener : listeners) {
                NeoForge.EVENT_BUS.unregister(listener);
            }
        }
    }

    private static Husk victim(GameTestHelper helper) {
        Husk husk = helper.spawn(EntityType.HUSK, new BlockPos(2, 1, 1));
        husk.setNoAi(true);
        husk.getAttribute(Attributes.ARMOR).setBaseValue(0D);
        Vec3 at = helper.absoluteVec(new Vec3(2.5D, 1D, 1.5D));
        // 面朝正南（+Z），攻击者在正南，举盾才挡得住
        husk.moveTo(at.x, at.y, at.z, 0F, 0F);
        husk.setYHeadRot(0F);
        husk.setYBodyRot(0F);
        husk.setHealth(20F);
        return husk;
    }

    private static DamageSource melee(GameTestHelper helper) {
        Zombie attacker = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 1, 3));
        attacker.setNoAi(true);
        return helper.getLevel().damageSources().mobAttack(attacker);
    }

    private static void expectLog(GameTestHelper helper, Recorder recorder, String what, String... expected) {
        helper.assertTrue(recorder.log.equals(List.of(expected)), what + "：阶段应为 " + List.of(expected) + "，实际 " + recorder.log);
    }

    private static void expectNear(GameTestHelper helper, float actual, float expected, String what) {
        helper.assertTrue(Math.abs(actual - expected) < EPS, what + "应为 " + expected + "，实际 " + actual);
    }

    @GameTest(template = EMPTY)
    public static void damageStagesPlainHit(GameTestHelper helper) {
        Husk husk = victim(helper);
        DamageSource source = melee(helper);
        try (Recorder recorder = new Recorder(husk)) {
            husk.hurt(source, 6F);
            expectLog(helper, recorder, "普通一下", "A 6.0", "H 6.0", "Pre 6.0", "Post 6.0");
            helper.assertTrue(recorder.oneContainer(), "同一下的几个阶段应是同一个容器");
            expectNear(helper, husk.getHealth(), 14F, "生命");
            helper.assertTrue(ECDamageHooks.current(husk) == null, "结算完容器栈应是空的");

            husk.invulnerableTime = 0;
            ECDamageTests.allowAbsorption(husk, 4F);
            recorder.clear();
            husk.hurt(source, 6F);
            expectLog(helper, recorder, "带伤害吸收", "A 6.0", "H 6.0", "Pre 6.0", "Post 2.0");
            expectNear(helper, recorder.preAfterAbsorption, 2F, "Pre 里的吸收后伤害");
            expectNear(helper, recorder.postAbsorbed, 4F, "Post 里吃掉的伤害吸收");
            helper.assertTrue(recorder.postLanded, "掉了血的一下应算打实");
            expectNear(helper, husk.getHealth(), 12F, "生命");
            expectNear(helper, husk.getAbsorptionAmount(), 0F, "伤害吸收");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void damageStagesShieldBlocks(GameTestHelper helper) {
        Husk husk = victim(helper);
        DamageSource source = melee(helper);
        husk.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        husk.startUsingItem(InteractionHand.OFF_HAND);
        // 举盾满 5 刻才算挡
        for (int i = 0; i < 6; i++) {
            husk.tick();
        }
        Vec3 at = helper.absoluteVec(new Vec3(2.5D, 1D, 1.5D));
        husk.moveTo(at.x, at.y, at.z, 0F, 0F);
        husk.setYHeadRot(0F);
        husk.invulnerableTime = 0;
        husk.setHealth(20F);
        helper.assertTrue(husk.isBlocking(), "前提：尸壳应在举盾");
        try (Recorder recorder = new Recorder(husk)) {
            husk.hurt(source, 6F);
            expectLog(helper, recorder, "举盾挡满", "A 6.0", "H 0.0");
            expectNear(helper, husk.getHealth(), 20F, "生命");
            helper.assertTrue(ECDamageHooks.current(husk) == null, "结算完容器栈应是空的");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void damageStagesInvulnerableSecondHit(GameTestHelper helper) {
        Husk husk = victim(helper);
        DamageSource source = melee(helper);
        try (Recorder recorder = new Recorder(husk)) {
            husk.hurt(source, 6F);
            helper.assertTrue(husk.invulnerableTime > 10, "前提：第一下以后应在受击无敌里，实际 " + husk.invulnerableTime);
            recorder.clear();
            husk.hurt(source, 4F);
            expectLog(helper, recorder, "无敌期间小的一下", "A 4.0");
            expectNear(helper, husk.getHealth(), 14F, "生命");
            helper.assertTrue(ECDamageHooks.current(husk) == null, "被吞掉的一下也应弹出容器");
            recorder.clear();
            husk.hurt(source, 9F);
            expectLog(helper, recorder, "无敌期间大的一下", "A 9.0", "H 3.0", "Pre 3.0", "Post 3.0");
            expectNear(helper, husk.getHealth(), 11F, "生命");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void damageStagesLethal(GameTestHelper helper) {
        Husk husk = victim(helper);
        DamageSource source = melee(helper);
        husk.setHealth(5F);
        try (Recorder recorder = new Recorder(husk)) {
            husk.hurt(source, 6F);
            expectLog(helper, recorder, "致死", "A 6.0", "H 6.0", "Pre 6.0", "Post 6.0", "Death");
            helper.assertTrue(husk.isDeadOrDying(), "应已死亡");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void damageStagesCancelled(GameTestHelper helper) {
        Husk husk = victim(helper);
        DamageSource source = melee(helper);
        try (Recorder recorder = new Recorder(husk)) {
            recorder.cancelIncoming = true;
            husk.hurt(source, 6F);
            expectLog(helper, recorder, "攻击阶段取消", "A 6.0");
            helper.assertTrue(ECDamageHooks.current(husk) == null, "攻击阶段被取消时容器应弹掉");
            recorder.cancelIncoming = false;
            recorder.cancelHurt = true;
            recorder.clear();
            husk.hurt(source, 6F);
            expectLog(helper, recorder, "受伤阶段取消", "A 6.0", "H 6.0");
            expectNear(helper, husk.getHealth(), 20F, "生命");
            helper.assertTrue(ECDamageHooks.current(husk) == null, "结算完容器栈应是空的");
        }
        helper.succeed();
    }
}
