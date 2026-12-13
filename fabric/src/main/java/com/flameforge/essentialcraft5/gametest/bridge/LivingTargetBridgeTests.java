package com.flameforge.essentialcraft5.gametest.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.flameforge.essentialcraft5.event.ECZombieSummonAidEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.living.FinalizeSpawnEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingChangeTargetEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingChangeTargetEvent.LivingTargetType;
import com.flameforge.essentialcraft5.shim.event.entity.living.MobSpawnEvent;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.behavior.StartAttacking;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.level.GameRules;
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
                if (event.getOriginalAboutToBeSetTarget() == first) {
                    event.setNewAboutToBeSetTarget(replacement);
                } else if (event.getOriginalAboutToBeSetTarget() == null) {
                    event.setCanceled(true);
                } else {
                    event.setNewAboutToBeSetTarget(null);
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
        Pig ignored = helper.spawn(EntityType.PIG, 3, 1, 3);
        mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        mob.getBrain().setMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE, 10L);
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(mob, LivingChangeTargetEvent.class, event -> {
                helper.assertTrue(event.getTargetType() == LivingTargetType.BEHAVIOR_TARGET, "大脑目标类型不符");
                if (event.getOriginalAboutToBeSetTarget() == first) {
                    event.setCanceled(true);
                } else if (event.getOriginalAboutToBeSetTarget() == ignored) {
                    event.setNewAboutToBeSetTarget(null);
                } else {
                    event.setNewAboutToBeSetTarget(first);
                }
            });
            boolean denied = StartAttacking.<Piglin>create(entity -> Optional.of(first)).tryStart(level, mob, 11L);
            helper.assertFalse(denied, "取消换目标后行为仍启动了");
            helper.assertFalse(mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET), "取消后仍写入了目标");
            helper.assertTrue(mob.getBrain().hasMemoryValue(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE), "取消后误删寻路记忆");
            boolean cleared = StartAttacking.<Piglin>create(entity -> Optional.of(ignored)).tryStart(level, mob, 12L);
            helper.assertFalse(cleared, "改为空目标时行为不能启动");
            helper.assertTrue(mob.getBrain().hasMemoryValue(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE), "空目标误删寻路记忆");
            boolean started = StartAttacking.<Piglin>create(entity -> Optional.of(replacement)).tryStart(level, mob, 13L);
            helper.assertTrue(started && mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == first,
                    "行为没有记住替代目标");
            helper.assertFalse(mob.getBrain().hasMemoryValue(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE), "成功后应清除寻路记忆");
            listeners.expect(helper, LivingChangeTargetEvent.class, LivingChangeTargetEvent.class, LivingChangeTargetEvent.class);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingSummonAidDenied(GameTestHelper helper) {
        Zombie caller = helper.spawn(EntityType.ZOMBIE, 2, 1, 2);
        Pig attacker = helper.spawn(EntityType.PIG, 1, 1, 1);
        caller.setNoAi(true);
        float health = caller.getHealth();
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(caller, ECZombieSummonAidEvent.class, event -> {
                helper.assertTrue(caller.getHealth() < health, "召援事件应在伤害结算后发出");
                event.setCanceled(true);
            });
            helper.assertTrue(caller.hurt(caller.damageSources().generic(), 2F), "环境伤害未生效");
            listeners.expect(helper);
            caller.invulnerableTime = 0;
            helper.assertTrue(caller.hurt(attacker.damageSources().mobAttack(attacker), 3F), "拒绝召援不能取消受伤");
            helper.assertFalse(caller.hurt(attacker.damageSources().mobAttack(attacker), 1F), "无敌期应拦下第二次攻击");
            listeners.expect(helper, ECZombieSummonAidEvent.class);
            caller.invulnerableTime = 0;
            caller.setTarget(attacker);
            helper.assertTrue(caller.hurt(caller.damageSources().generic(), 2F), "已有目标时应能受伤");
            listeners.expect(helper, ECZombieSummonAidEvent.class);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingSummonReinforcement(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos floor = new BlockPos(2, 1, 2);
        helper.setBlock(floor, Blocks.STONE);
        BlockPos spawn = helper.absolutePos(floor.above());
        // 召唤者不加入世界，给援军留出同一格的碰撞空间。
        Zombie caller = new Zombie(level);
        caller.moveTo(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D, 0F, 0F);
        caller.getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE).setBaseValue(1D);
        SpawnOrigin.set(caller, SpawnOrigin.Origin.SPAWNER);
        Pig attacker = helper.spawn(EntityType.PIG, 1, 1, 1);
        List<Mob> reinforcements = new ArrayList<>();
        Difficulty difficulty = level.getDifficulty();
        GameRules.BooleanValue spawning = level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING);
        boolean enabled = spawning.get();
        try (LivingListeners listeners = new LivingListeners()) {
            level.getServer().setDifficulty(Difficulty.HARD, true);
            spawning.set(true, level.getServer());
            listeners.on(caller, ECZombieSummonAidEvent.class, event -> {
                // 消耗一次召援概率后，第一轮选点三个方向的偏移都是零。
                caller.getRandom().setSeed(12L);
            });
            listeners.on(MobSpawnEvent.SpawnPlacementCheck.class,
                    event -> event.getLevel() == level && event.getSpawnType() == MobSpawnType.REINFORCEMENT
                            && event.getPos().equals(spawn),
                    event -> event.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.SUCCEED));
            listeners.on(FinalizeSpawnEvent.class,
                    event -> event.getLevel() == level && event.getSpawnType() == MobSpawnType.REINFORCEMENT
                            && event.getEntity().blockPosition().equals(spawn), event -> {
                        reinforcements.add(event.getEntity());
                        event.setCanceled(true);
                    });
            helper.assertTrue(caller.hurt(attacker.damageSources().mobAttack(attacker), 2F), "召唤者未受伤");
            listeners.expect(helper, ECZombieSummonAidEvent.class, MobSpawnEvent.SpawnPlacementCheck.class, FinalizeSpawnEvent.class);
            Mob aid = reinforcements.getFirst();
            helper.assertTrue(level.getEntity(aid.getUUID()) == aid, "取消初始化不应拦截援军加入世界");
            helper.assertTrue(aid.getTarget() == attacker, "援军没有继承仇恨目标");
            helper.assertTrue(SpawnOrigin.of(aid) == SpawnOrigin.Origin.SPAWNER, "援军丢失了召唤者的生成来源");
        } finally {
            spawning.set(enabled, level.getServer());
            level.getServer().setDifficulty(difficulty, true);
            reinforcements.forEach(Entity::discard);
        }
        helper.succeed();
    }
}
