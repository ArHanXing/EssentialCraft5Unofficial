package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

// 不管血怎么掉都按同一份封顶 + 每秒桶结算：绕开伤害流程的 setHealth、直接改血量同步数据、没到 0 就 die()、generic_kill 都能秒首领
// 伤害流程放行过的量先抵掉这次掉血，正常扣血正好抵完、不多扣桶；绕开的部分没有受击无敌，每 10 刻合起来最多算一下封顶
// 生命上限被压到当前生命以下时生命先留在上限之上（getMaxHealth 是 final），每刻按规则往下结算
// 限额乘「生命上限 ÷ 基础值」（最小 1），出生几刻后认下并存盘：上限被倍乘抬高的首领不至于打几个小时，战斗中挂生命提升也抬不了限额
public final class BossHealthGuard {

    public interface Guarded {

        BossHealthGuard healthGuard();

        BossDamageBudget guardBudget();

        BossDamageBudget.Limits guardLimits();

        default float guardFloor() {
            return 0F;
        }
    }

    private static final EntityDataAccessor<Float> HEALTH = ObfuscationReflectionHelper.getPrivateValue(LivingEntity.class, null, "DATA_HEALTH_ID");

    // 原版受击无敌 20 刻、过半就能再挨打，等于 10 刻一下
    public static final int DIRECT_WINDOW = 10;

    private static final float EPSILON = 1.0E-4F;

    // 生命上限多在加入世界时被抬高，晚的也在头几刻里
    public static final int SCALE_SETTLE_TICKS = 20;
    public static final String TAG_LIMIT_SCALE = EssentialCraft5.MODID + ":limit_scale";

    private float limitScale = Float.NaN;
    // NaN = 还没认过：刚生成时按配置设上限、回满血，读档恢复生命，都要照收
    private float accepted = Float.NaN;
    private float allowance;
    private long allowanceTick = Long.MIN_VALUE;
    private float directUsed;
    private long directWindow = Long.MIN_VALUE;
    private int writing;

    public static boolean isHealth(EntityDataAccessor<?> key) {
        return HEALTH.equals(key);
    }

    public void allow(float amount, long gameTime) {
        if (!(amount > 0F)) {
            return;
        }
        if (allowanceTick != gameTime) {
            allowance = 0F;
            allowanceTick = gameTime;
        }
        allowance = Float.isInfinite(amount) ? Float.POSITIVE_INFINITY : allowance + amount;
    }

    public void set(LivingEntity entity, Guarded guarded, float requested) {
        if (writing > 0 || Float.isNaN(accepted)) {
            rawWrite(entity, Mth.clamp(requested, 0F, entity.getMaxHealth()));
            return;
        }
        observe(entity, guarded);
        float wanted = Float.isNaN(requested) ? entity.getHealth() : requested;
        settleAndWrite(entity, guarded, wanted);
    }

    public void observe(LivingEntity entity, Guarded guarded) {
        if (writing > 0) {
            return;
        }
        if (Float.isNaN(limitScale) && entity.tickCount >= SCALE_SETTLE_TICKS) {
            limitScale(entity);
        }
        float now = entity.getHealth();
        if (Float.isNaN(accepted)) {
            if (Float.isFinite(now)) {
                accepted = now;
            } else {
                write(entity, entity.getMaxHealth());
            }
            return;
        }
        // 负无穷放着不管下一刻就走死亡流程，所以和 NaN 一样当成扣到 0 结算
        if (!Float.isFinite(now) || now < accepted - EPSILON) {
            settleAndWrite(entity, guarded, Float.isNaN(now) ? 0F : now);
            return;
        }
        accepted = now;
        settleMaxHealth(entity, guarded);
    }

    public void unguarded(LivingEntity entity, float health) {
        write(entity, Mth.clamp(health, 0F, entity.getMaxHealth()));
    }

    public boolean refusesDeath(LivingEntity entity) {
        return entity.getHealth() > 0F;
    }

    public float limitScale(LivingEntity entity) {
        if (!Float.isNaN(limitScale)) {
            return limitScale;
        }
        CompoundTag data = entity.getPersistentData();
        if (data.contains(TAG_LIMIT_SCALE, Tag.TAG_FLOAT)) {
            float saved = data.getFloat(TAG_LIMIT_SCALE);
            limitScale = Float.isFinite(saved) ? Math.max(1F, saved) : 1F;
            return limitScale;
        }
        float live = liveScale(entity);
        if (entity.tickCount >= SCALE_SETTLE_TICKS && !entity.level().isClientSide) {
            limitScale = live;
            data.putFloat(TAG_LIMIT_SCALE, live);
        }
        return live;
    }

    public static float limitScaleOf(LivingEntity entity) {
        BossHealthGuard guard = entity instanceof Guarded guarded ? guarded.healthGuard() : null;
        return guard != null ? guard.limitScale(entity) : liveScale(entity);
    }

    private static float liveScale(LivingEntity entity) {
        AttributeInstance instance = entity.getAttribute(Attributes.MAX_HEALTH);
        if (instance == null) {
            return 1F;
        }
        double base = instance.getBaseValue();
        double ratio = instance.getValue() / base;
        return base > 0D && ratio > 1D && Double.isFinite(ratio) ? (float) ratio : 1F;
    }

    public void reset() {
        accepted = Float.NaN;
        allowance = 0F;
        allowanceTick = Long.MIN_VALUE;
        directUsed = 0F;
        directWindow = Long.MIN_VALUE;
    }

    private void settleAndWrite(LivingEntity entity, Guarded guarded, float wanted) {
        float target = wanted;
        if (wanted < accepted) {
            long now = entity.level().getGameTime();
            // 打不打得动、夹多少，hurt 和伤害事件已经判过
            float covered = 0F;
            if (allowanceTick == now && allowance > 0F) {
                covered = Math.min(accepted - wanted, allowance);
                allowance -= covered;
            }
            float afterHit = accepted - covered;
            // 打不动的那段不占封顶和桶
            float floor = Math.min(afterHit, Math.max(0F, guarded.guardFloor()));
            float limit = Math.max(wanted, floor);
            target = limit < afterHit ? afterHit - takeDirect(entity, guarded, afterHit - limit, covered, now) : afterHit;
        }
        float attribute = entity.getMaxHealth();
        float upper = Math.max(attribute, Math.min(target, accepted));
        float value = Mth.clamp(target, 0F, upper);
        if (!(Math.abs(value - entity.getHealth()) <= EPSILON)) {
            write(entity, value);
        } else {
            accepted = entity.getHealth();
        }
    }

    private float takeDirect(LivingEntity entity, Guarded guarded, float drop, float covered, long now) {
        BossDamageBudget.Limits limits = guarded.guardLimits();
        float room = drop;
        if (limits.perHit() > 0F) {
            long window = Math.floorDiv(now, DIRECT_WINDOW);
            if (directWindow != window) {
                directWindow = window;
                directUsed = 0F;
            }
            room = Math.min(room, Math.max(0F, Math.min(limits.perHit() - covered, limits.perHit() - directUsed)));
        }
        if (!(room > 0F)) {
            return 0F;
        }
        float granted = guarded.guardBudget().take(room, new BossDamageBudget.Limits(0F, limits.perSecond()), now);
        directUsed += granted;
        return granted;
    }

    private void settleMaxHealth(LivingEntity entity, Guarded guarded) {
        float attribute = (float) entity.getAttributeValue(Attributes.MAX_HEALTH);
        float health = entity.getHealth();
        if (health > attribute + EPSILON) {
            float target = Math.max(attribute, health - takeDirect(entity, guarded, health - attribute, 0F, entity.level().getGameTime()));
            if (target < health - EPSILON) {
                write(entity, target);
            }
        }
    }

    // 不经过 setHealth：它会夹到上限，这里要能留在上限之上
    private void write(LivingEntity entity, float value) {
        rawWrite(entity, value);
        accepted = entity.getHealth();
    }

    private void rawWrite(LivingEntity entity, float value) {
        writing++;
        try {
            entity.getEntityData().set(HEALTH, value);
        } finally {
            writing--;
        }
    }
}
