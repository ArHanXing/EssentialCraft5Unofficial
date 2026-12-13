package com.flameforge.essentialcraft5.entity.boss;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

// 通用件都按「是不是 ECBoss」认，不按具体实体类；只能由 LivingEntity 实现，bossEntity() 直接强转
// 不继承 ECBossMonster 时要照它做：服务端每刻 bossRoster().tick()，进出世界 attach / detach，存读档 save / load，
// Boss 档 isPushable、isPushedByFluid 返回 false（推不动没有事件可挂），shouldDespawnInPeaceful 返回 false（和平难度由名单处理）
public interface ECBoss {

    BossTier bossTier();

    BossRoster bossRoster();

    BossDamageBudget bossBudget();

    BossDamageBudget.Limits bossLimits();

    default BossDamageBudget.Limits effectiveLimits() {
        BossDamageBudget.Limits limits = bossLimits();
        return this instanceof LivingEntity entity ? limits.scaled(BossHealthGuard.limitScaleOf(entity)) : limits;
    }

    BossRoster.Settings rosterSettings();

    @Nullable
    default BlockPos arenaFloor() {
        return null;
    }

    // 和参战者上下可能隔几十格的首领（聚能魔像出在埋着的遗迹正上方）覆盖成按水平量
    default boolean beyondEscape(ServerPlayer player, Vec3 center, double range) {
        return player.position().distanceTo(center) > range;
    }

    // 名单在调它之后不再管这只首领，实现里要把实体移除，或者交给自己的散去计时
    void endBoss(BossEnd reason);

    // 掉落发完、首杀和异兽录进度记过之后才调
    default void onBossDefeated(List<ServerPlayer> winners) {
    }

    default void onFighterLeft(UUID player, @Nullable ServerPlayer online) {
    }

    default LivingEntity bossEntity() {
        return (LivingEntity) this;
    }

    enum BossEnd {
        ABANDONED,
        PEACEFUL
    }
}
