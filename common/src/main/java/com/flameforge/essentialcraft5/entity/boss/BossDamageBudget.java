package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.event.damage.DamageStages;
import com.flameforge.essentialcraft5.util.ECLandedHit;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// 在 LivingDamageEvent LOWEST 里夹：扣血前最后一个事件，别处乘过的加成都已算进去，混合端的伤害事件也在它之前
// 同在 LOWEST、登记得比这里晚的监听器还能再加，所以死亡时再兜一道：按夹过的数本来死不了就取消死亡
// /kill、掉出世界这类没有攻击者的不夹；每秒桶不存盘，读档从满桶开始，多给的至多一秒的份
public final class BossDamageBudget {

    public static final int MAX_ENTRIES = 4096;
    private static final float TICKS_PER_SECOND = 20F;

    public record Limits(float perHit, float perSecond) {

        public static final Limits NONE = new Limits(0F, 0F);

        public Limits {
            perHit = sanitize(perHit);
            perSecond = sanitize(perSecond);
        }

        public static Limits of(double perHit, double perSecond) {
            return new Limits((float) perHit, (float) perSecond);
        }

        public Limits withoutBucket() {
            return perSecond > 0F ? new Limits(perHit, 0F) : this;
        }

        public Limits scaled(float scale) {
            return scale > 1F && Float.isFinite(scale) ? new Limits(perHit * scale, perSecond * scale) : this;
        }

        private static float sanitize(float value) {
            return Float.isFinite(value) && value > 0F ? value : 0F;
        }
    }

    // NaN = 还没用过，按满桶算
    private float tokens = Float.NaN;
    private long lastTick;

    public float take(float amount, Limits limits, long gameTime) {
        if (!(amount > 0F)) {
            return 0F;
        }
        float allowed = amount;
        if (limits.perHit() > 0F) {
            allowed = Math.min(allowed, limits.perHit());
        }
        if (limits.perSecond() > 0F) {
            refill(limits.perSecond(), gameTime);
            allowed = Math.max(0F, Math.min(allowed, tokens));
            tokens -= allowed;
        }
        return allowed;
    }

    public float tokens(Limits limits, long gameTime) {
        if (limits.perSecond() <= 0F) {
            return Float.POSITIVE_INFINITY;
        }
        refill(limits.perSecond(), gameTime);
        return tokens;
    }

    public void reset() {
        tokens = Float.NaN;
    }

    private void refill(float capacity, long gameTime) {
        if (Float.isNaN(tokens)) {
            tokens = capacity;
            lastTick = gameTime;
            return;
        }
        long elapsed = gameTime - lastTick;
        if (elapsed > 0L) {
            tokens = (float) Math.min(capacity, tokens + elapsed * (double) capacity / TICKS_PER_SECOND);
        }
        lastTick = gameTime;
        tokens = Math.min(tokens, capacity);
    }

    // 两张表各个世界的首领共用，几个世界可能同时在记
    private static final Map<DamageContainer, Float> RESOLVED = Collections.synchronizedMap(new IdentityHashMap<>());
    private static final Map<LivingEntity, Guard> GUARDS = Collections.synchronizedMap(new IdentityHashMap<>());

    private record Guard(DamageSource source, float healthBefore, float allowed) {
    }

    // 每秒桶只在第一次问时扣，同一下谁再问都拿同一个数，矩阵图谱的参战记账也调它；
    // 在 LivingDamageEvent.Pre 的监听器里调，进出都是扣完伤害吸收以后的量
    public static float resolve(LivingDamageEvent.Pre event) {
        Float known = RESOLVED.get(event.getContainer());
        if (known != null) {
            return known;
        }
        LivingEntity entity = event.getEntity();
        float amount = DamageStages.afterAbsorption(event);
        float allowed = amount;
        if (entity instanceof ECBoss boss && !entity.level().isClientSide && !BossRules.unblockable(entity, event.getSource())) {
            Limits limits = boss.effectiveLimits();
            if (!boss.bossTier().usesBucket()) {
                limits = limits.withoutBucket();
            }
            allowed = Math.min(amount, boss.bossBudget().take(amount, limits, entity.level().getGameTime()));
        }
        if (RESOLVED.size() < MAX_ENTRIES) {
            RESOLVED.put(event.getContainer(), allowed);
        }
        return allowed;
    }

    // 类名带模块前缀：同一个包里事件类撞名时只会调到其中一个
    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class BossBudgetEvents {

        private BossBudgetEvents() {
        }

        // 夹完的数记给 BossHealthGuard，随后扣血那次 setHealth 由它抵掉，不重复扣桶
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void bossBudgetDamage(LivingDamageEvent.Pre event) {
            LivingEntity entity = event.getEntity();
            if (entity.level().isClientSide || !(entity instanceof BossHealthGuard.Guarded guarded)) {
                return;
            }
            if (!(entity instanceof ECBoss boss) || BossRules.unblockable(entity, event.getSource())) {
                float cap = guarded.guardLimits().perHit();
                if (!(entity instanceof ECBoss) && !BossRules.unblockable(entity, event.getSource()) && cap > 0F
                        && DamageStages.afterAbsorption(event) > cap) {
                    DamageStages.setAfterAbsorption(event, cap);
                }
                // allow 要抵掉随后那次 setHealth，只能记吸收后的量，多记会把同一刻绕开伤害流程的掉血也抵掉
                guarded.healthGuard().allow(DamageStages.afterAbsorption(event), entity.level().getGameTime());
                return;
            }
            float allowed = resolve(event);
            if (allowed < DamageStages.afterAbsorption(event)) {
                DamageStages.setAfterAbsorption(event, allowed);
            }
            float loss = DamageStages.afterAbsorption(event);
            float health = entity.getHealth();
            if (GUARDS.size() < MAX_ENTRIES || GUARDS.containsKey(entity)) {
                GUARDS.put(entity, new Guard(event.getSource(), health, loss));
            }
            if (ECLandedHit.landed(event)) {
                float effective = Math.min(loss, Math.max(0F, health)) + ECLandedHit.absorbed(event);
                boss.bossRoster().noteDamage(event.getSource(), effective);
            }
            guarded.healthGuard().allow(loss, entity.level().getGameTime());
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void bossBudgetDeathGuard(LivingDeathEvent event) {
            if (GUARDS.isEmpty()) {
                return;
            }
            LivingEntity entity = event.getEntity();
            Guard guard = GUARDS.get(entity);
            if (guard == null || guard.source() != event.getSource() || !(entity instanceof ECBoss)) {
                return;
            }
            float expected = guard.healthBefore() - guard.allowed();
            if (expected > 1.0E-3F && Float.isFinite(expected)) {
                event.setCanceled(true);
                entity.setHealth(expected);
            }
        }

        @SubscribeEvent
        public static void bossBudgetServerTick(ServerTickEvent.Post event) {
            clear();
        }

        @SubscribeEvent
        public static void bossBudgetServerStopped(ServerStoppedEvent event) {
            clear();
        }

        private static void clear() {
            if (!RESOLVED.isEmpty()) {
                RESOLVED.clear();
            }
            if (!GUARDS.isEmpty()) {
                GUARDS.clear();
            }
        }
    }
}
