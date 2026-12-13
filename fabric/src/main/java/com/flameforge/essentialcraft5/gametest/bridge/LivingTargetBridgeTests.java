package com.flameforge.essentialcraft5.gametest.bridge;

import java.util.Optional;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingChangeTargetEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingChangeTargetEvent.LivingTargetType;
import com.flameforge.essentialcraft5.shim.event.entity.living.MobSpawnEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.ZombieEvent.SummonAidEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.behavior.StartAttacking;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.level.block.Blocks;

@GameTestHolder(ShimLoading.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LivingTargetBridgeTests {
    private LivingTargetBridgeTests() {
    }

    @GameTest(template = "empty")
    public static void fabricLivingMobTarget(GameTestHelper helper) {
        Husk mob = helper.spawn(EntityType.HUSK, 2, 1, 2);
        Pig first = helper.spawn(EntityType.PIG, 1, 1, 1);
        Pig replacement = helper.spawn(EntityType.PIG, 3, 1, 1);
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(mob, LivingChangeTargetEvent.class, event -> {
                helper.assertTrue(event.getTargetType() == LivingTargetType.MOB_TARGET, "普通仇恨目标类型不符");
                if (event.getOriginalTarget() == first) {
                    event.setNewTarget(replacement);
                } else if (event.getOriginalTarget() == null) {
                    event.setCanceled(true);
                } else {
                    event.setNewTarget(null);
                }
            });
            mob.setTarget(first);
            helper.assertTrue(mob.getTarget() == replacement, "没有换成替代目标");
            mob.setTarget(null);
            helper.assertTrue(mob.getTarget() == replacement, "取消清空目标后原目标丢失");
            mob.setTarget(replacement);
            helper.assertTrue(mob.getTarget() == null, "没有写入空目标");
            listeners.expect(helper, LivingChangeTargetEvent.class, LivingChangeTargetEvent.class, LivingChangeTargetEvent.class);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingBrainTarget(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Piglin mob = helper.spawn(EntityType.PIGLIN, 2, 1, 2);
        Pig first = helper.spawn(EntityType.PIG, 1, 1, 1);
        Pig replacement = helper.spawn(EntityType.PIG, 3, 1, 1);
        mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        mob.getBrain().setMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE, 10L);
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(mob, LivingChangeTargetEvent.class, event -> {
                helper.assertTrue(event.getTargetType() == LivingTargetType.BEHAVIOR_TARGET, "大脑目标类型不符");
                if (event.getOriginalTarget() == first) {
                    event.setCanceled(true);
                } else {
                    event.setNewTarget(first);
                }
            });
            boolean denied = StartAttacking.<Piglin>create(entity -> Optional.of(first)).tryStart(level, mob, 11L);
            helper.assertFalse(denied, "取消换目标后行为仍启动了");
            helper.assertFalse(mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET), "取消后仍写入了目标");
            helper.assertTrue(mob.getBrain().hasMemoryValue(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE), "取消后误删寻路记忆");
            boolean started = StartAttacking.<Piglin>create(entity -> Optional.of(replacement)).tryStart(level, mob, 12L);
            helper.assertTrue(started && mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == first,
                    "行为没有记住替代目标");
            helper.assertFalse(mob.getBrain().hasMemoryValue(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE), "成功后应清除寻路记忆");
            listeners.expect(helper, LivingChangeTargetEvent.class, LivingChangeTargetEvent.class);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingSummonAidDenied(GameTestHelper helper) {
        Zombie caller = helper.spawn(EntityType.ZOMBIE, 2, 1, 2);
        Pig attacker = helper.spawn(EntityType.PIG, 1, 1, 1);
        Pig target = helper.spawn(EntityType.PIG, 3, 1, 1);
        caller.setNoAi(true);
        caller.getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE).setBaseValue(0.25D);
        float health = caller.getHealth();
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(caller, SummonAidEvent.class, event -> {
                helper.assertTrue(caller.getHealth() < health, "召援事件应在伤害结算后发出");
                helper.assertTrue(event.getLevel() == helper.getLevel() && event.getX() == caller.getBlockX()
                        && event.getY() == caller.getBlockY() && event.getZ() == caller.getBlockZ(), "召援坐标不符");
                helper.assertTrue(event.getSummonChance() == 0.25D, "召援概率不符");
                helper.assertTrue(event.getAttacker() == (caller.getTarget() == null ? attacker : target), "召援目标不符");
                event.setResult(Event.Result.DENY);
            });
            helper.assertTrue(caller.hurt(attacker.damageSources().mobAttack(attacker), 3F), "拒绝召援不能取消受伤");
            helper.assertFalse(caller.hurt(attacker.damageSources().mobAttack(attacker), 1F), "无敌期应拦下第二次攻击");
            listeners.expect(helper, SummonAidEvent.class);
            caller.invulnerableTime = 0;
            caller.setTarget(target);
            helper.assertTrue(caller.hurt(attacker.damageSources().mobAttack(attacker), 3F), "已有目标时应能受伤");
            listeners.expect(helper, SummonAidEvent.class);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingSummonCustomAid(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos floor = new BlockPos(2, 1, 2);
        helper.setBlock(floor, Blocks.STONE);
        BlockPos spawn = helper.absolutePos(floor.above());
        // 召唤者不加入世界，给援军留出同一格的碰撞空间。
        Zombie caller = new Zombie(level);
        caller.moveTo(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D, 0F, 0F);
        caller.getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE).setBaseValue(0D);
        Zombie aid = new Zombie(level);
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(caller, SummonAidEvent.class, event -> {
                helper.assertTrue(event.getAttacker() == null, "环境伤害不应有攻击者");
                event.setResult(Event.Result.ALLOW);
                event.setCustomSummonedAid(aid);
                // 第一轮选点三个方向的偏移都是零。
                caller.getRandom().setSeed(16L);
            });
            listeners.on(MobSpawnEvent.SpawnPlacementCheck.class,
                    event -> event.getLevel() == level && event.getSpawnType() == MobSpawnType.REINFORCEMENT
                            && event.getPos().equals(spawn), event -> event.setResult(Event.Result.ALLOW));
            listeners.on(aid, MobSpawnEvent.FinalizeSpawn.class, event -> {
                helper.assertTrue(event.getSpawnType() == MobSpawnType.REINFORCEMENT, "援军的生成来源不符");
                event.setCanceled(true);
            });
            helper.assertTrue(caller.hurt(caller.damageSources().generic(), 2F), "召唤者未受伤");
            listeners.expect(helper, SummonAidEvent.class, MobSpawnEvent.SpawnPlacementCheck.class, MobSpawnEvent.FinalizeSpawn.class);
            helper.assertTrue(level.getEntity(aid.getUUID()) == aid, "取消初始化不应拦截自定义援军加入世界");
            helper.assertTrue(aid.getTarget() == null, "没有攻击者时不应把召唤者当成目标");
        } finally {
            aid.discard();
        }
        helper.succeed();
    }
}
