package com.flameforge.essentialcraft5.entity.mob;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

// 技能实体每发都是一次性的，不存盘；撞击走原版 ThrowableProjectile.tick，先发 ProjectileImpactEvent，插件拦得到
public abstract class WildMobBolt extends ThrowableProjectile {

    protected WildMobBolt(EntityType<? extends WildMobBolt> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    protected WildMobBolt(EntityType<? extends WildMobBolt> type, Level level, LivingEntity shooter) {
        super(type, shooter, level);
        setNoGravity(true);
    }

    protected abstract int lifetime();

    protected abstract void hitLiving(LivingEntity target, @Nullable Entity owner);

    protected abstract void trail();

    protected void burst() {
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected double getDefaultGravity() {
        return 0D;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            trail();
        } else if (tickCount > lifetime()) {
            discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (!super.canHitEntity(target) || !(target instanceof LivingEntity living)) {
            return false;
        }
        Entity owner = getOwner();
        if (owner instanceof ECMonster monster) {
            return monster.isSkillTarget(living);
        }
        if (owner instanceof Mob mob) {
            return ECMonster.isSkillTarget(mob, living);
        }
        // 射手已经没了（死了、区块卸载）：只撞生存 / 冒险玩家，不误伤村民、宠物和别的怪
        return living instanceof Player player && !player.isSpectator() && !player.isCreative();
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (!level().isClientSide && result.getEntity() instanceof LivingEntity living) {
            hitLiving(living, getOwner());
        }
    }

    // 不走原版的 onProjectileHit：标靶出信号、钟响、紫颂花 / 饰纹陶罐碎掉都算动了方块
    @Override
    protected void onHitBlock(BlockHitResult result) {
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide) {
            level().broadcastEntityEvent(this, (byte) 3);
            discard();
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 3) {
            burst();
        } else {
            super.handleEntityEvent(id);
        }
    }

    // 绊线、压力板、下界 / 末地传送门都从原版的 entityInside 触发，整个不跑
    @Override
    protected void checkInsideBlocks() {
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    /**
     * 不换世界：换过去的那份按 UUID 找不到射手，会当成「射手没了」只撞玩家、伤害也不带攻击者，寿命还从头数
     */
    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }
}
