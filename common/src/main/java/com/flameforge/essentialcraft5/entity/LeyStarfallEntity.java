package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.hoanna.HoannaVisuals;
import com.flameforge.essentialcraft5.hoanna.event.LeyStorm;
import com.flameforge.essentialcraft5.registry.ECHoannaStorm;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.UUID;
import net.minecraft.world.level.Explosion;

// 服务端的位置一生成就在悬停高度，下落只是客户端的画法：混合端的实体激活距离、纯 Forge 里加载着但不 tick 实体的区块都会让实体停刻，
// 下落和寿命要是靠服务端 tick，停刻时碰撞箱会一直挂在半空、永不过期，还一直占着那名玩家的名额。
// 落地、过期时刻按主世界 gameTime 记，各世界的 gameTime 不一样；每人名下的上限靠加进 / 离开世界时登记的计数表，不做实体查询
public class LeyStarfallEntity extends Entity {

    public static final int LIFETIME = 2_400;
    public static final double FALL_SPEED = 0.05D;
    public static final double HOVER = 1D;
    private static final float TRAIL_CHANCE = 0.25F;
    private static final DustParticleOptions TRAIL = new DustParticleOptions(new Vector3f(
            HoannaVisuals.red(HoannaVisuals.STORM_MOTE_COLOR), HoannaVisuals.green(HoannaVisuals.STORM_MOTE_COLOR),
            HoannaVisuals.blue(HoannaVisuals.STORM_MOTE_COLOR)), HoannaVisuals.STORM_MOTE_SCALE);

    private static final EntityDataAccessor<Float> DROP = SynchedEntityData.defineId(LeyStarfallEntity.class, EntityDataSerializers.FLOAT);
    // 低 32 位；两端同一个世界的 gameTime 是同步的
    private static final EntityDataAccessor<Integer> SPAWN_TICK = SynchedEntityData.defineId(LeyStarfallEntity.class, EntityDataSerializers.INT);

    @Nullable
    private UUID owner;
    private boolean counted;
    private long landAt;
    private long expireAt;

    public LeyStarfallEntity(EntityType<? extends LeyStarfallEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
        if (!level.isClientSide) {
            long now = now(level);
            this.landAt = now;
            this.expireAt = now + LIFETIME;
            this.entityData.set(SPAWN_TICK, (int) level.getGameTime());
        }
    }

    public LeyStarfallEntity(Level level, double x, double startY, double z, double hoverY, @Nullable UUID owner) {
        this(ECHoannaStorm.LEY_STARFALL.get(), level);
        setPos(x, hoverY, z);
        float drop = (float) Math.max(0D, startY - hoverY);
        this.entityData.set(DROP, drop);
        this.landAt = now(level) + fallTicks(drop);
        this.owner = owner;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DROP, 0F);
        builder.define(SPAWN_TICK, 0);
    }

    public static long now(Level level) {
        MinecraftServer server = level.getServer();
        return server != null ? server.overworld().getGameTime() : level.getGameTime();
    }

    public static int fallTicks(double drop) {
        return drop > 0D ? (int) Math.ceil(drop / FALL_SPEED) : 0;
    }

    public static double fallOffset(double drop, double elapsed) {
        return Math.max(0D, drop - Math.max(0D, elapsed) * FALL_SPEED);
    }

    @Nullable
    public UUID owner() {
        return owner;
    }

    public double dropHeight() {
        return this.entityData.get(DROP);
    }

    // 按这个世界的 gameTime 算，实体停刻也照样往下落
    public double visualOffset(float partialTick) {
        int elapsed = (int) level().getGameTime() - this.entityData.get(SPAWN_TICK);
        return fallOffset(dropHeight(), elapsed + (double) partialTick);
    }

    public long landAt() {
        return landAt;
    }

    public long expireAt() {
        return expireAt;
    }

    public boolean landed() {
        return now(level()) >= landAt;
    }

    public boolean expired() {
        return now(level()) >= expireAt;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            double offset = visualOffset(0F);
            if (offset > 0D && this.random.nextFloat() < TRAIL_CHANCE) {
                level().addParticle(TRAIL, getX() + (this.random.nextDouble() - 0.5D) * 0.3D, getY() + offset + 0.25D,
                        getZ() + (this.random.nextDouble() - 0.5D) * 0.3D, 0D, 0.02D, 0D);
            }
        } else if (expired()) {
            discard();
        }
    }

    // 剔除用的包围盒往上加上下落高度，免得还在空中时被当成出了视野
    @Override
    public AABB getBoundingBoxForCulling() {
        double drop = dropHeight();
        return drop > 0D ? getBoundingBox().expandTowards(0D, drop, 0D) : getBoundingBox();
    }

    // 旁观者原版不调；假玩家、客户端在 LeyStorm.collect 里挡掉
    @Override
    public void playerTouch(Player player) {
        if (!level().isClientSide && player instanceof ServerPlayer serverPlayer) {
            LeyStorm.collect(this, serverPlayer);
        }
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!level().isClientSide && owner != null && !counted) {
            counted = true;
            LeyStorm.track(owner, getUUID(), expireAt);
        }
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        if (counted && owner != null) {
            counted = false;
            LeyStorm.untrack(owner, getUUID());
        }
    }

    public void rewindForTest(long ticks) {
        landAt -= ticks;
        expireAt -= ticks;
        if (counted && owner != null) {
            LeyStorm.track(owner, getUUID(), expireAt);
        }
    }

    public void landNowForTest() {
        long left = landAt - now(level());
        if (left > 0L) {
            rewindForTest(left);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean ignoreExplosion(Explosion explosion) {
        return true;
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public void setDeltaMovement(Vec3 motion) {
        super.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    // 落点在 12~40 格外，原版按体积算的渲染距离只有 32 格左右
    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double max = 64D * getViewScale();
        return distance < max * max;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
