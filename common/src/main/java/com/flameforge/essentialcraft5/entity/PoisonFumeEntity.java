package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.entity.boss.BossRules;
import com.flameforge.essentialcraft5.entity.boss.ECBoss;
import com.flameforge.essentialcraft5.hoanna.HoannaHazards;
import com.flameforge.essentialcraft5.hoanna.HoannaHazardsConfig;
import com.flameforge.essentialcraft5.hoanna.Radiation;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvents;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fluids.FluidType;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

// 继承 Mob 不继承 Monster / PathfinderMob：后两者的 walkTargetValue 会让它在亮处刷不出来，原作 isValidLightLevel 恒为真
// 辐射不乘易伤，照原作：只有 μ 指环和创造免疫，μ「多吃辐射换免疫」才成立
public class PoisonFumeEntity extends Mob {

    public static final int LIFETIME = 1000;
    public static final int TURN_INTERVAL = 100;
    public static final int CHECK_INTERVAL = 20;
    public static final int AFFECT_INTERVAL = 10;
    public static final double MAX_SPEED = 0.1D;
    public static final double REACH_XZ = 7D;
    public static final double REACH_Y = 4D;
    public static final int DOSE = 100;
    public static final int POISON_TICKS = 200;
    public static final int POISON_AMPLIFIER = 1;
    public static final int POISON_REFRESH_BELOW = 100;

    private int age;
    private boolean natural;
    private double driftX;
    private double driftY;
    private double driftZ;
    @Nullable
    private ECBoss boss;
    private int bossLifetime = LIFETIME;

    public PoisonFumeEntity(EntityType<? extends PoisonFumeEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20D);
    }

    @Override
    @SuppressWarnings("deprecation")
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData data, @Nullable CompoundTag tag) {
        natural = reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION;
        return super.finalizeSpawn(level, difficulty, reason, data, tag);
    }

    public boolean isNatural() {
        return natural;
    }

    public int age() {
        return age;
    }

    public void bindBoss(ECBoss owner, int lifetime) {
        boss = owner;
        bossLifetime = Math.max(1, lifetime);
    }

    @Nullable
    public ECBoss boss() {
        return boss;
    }

    @Override
    public void aiStep() {
        if (level() instanceof ServerLevel level) {
            serverFumeTick(level);
            if (isRemoved()) {
                return;
            }
        }
        super.aiStep();
    }

    private void serverFumeTick(ServerLevel level) {
        age++;
        if (age > (boss != null ? bossLifetime : LIFETIME)) {
            discard();
            return;
        }
        if (boss != null && (boss.bossEntity().isRemoved() || !boss.bossEntity().isAlive())) {
            discard();
            return;
        }
        if (natural && (age + getId()) % CHECK_INTERVAL == 0 && !HoannaEvents.isActive(level, HoannaEvent.FUMES)) {
            discard();
            return;
        }
        if ((age - 1) % TURN_INTERVAL == 0) {
            driftX = random.nextDouble() * 2D - 1D;
            driftY = random.nextDouble() * 2D - 1D;
            driftZ = random.nextDouble() * 2D - 1D;
        }
        setDeltaMovement(driftX * MAX_SPEED, driftY * MAX_SPEED, driftZ * MAX_SPEED);
        if ((age + getId()) % AFFECT_INTERVAL == 0) {
            affectPlayers(boss != null ? boss.bossRoster().online() : level.players());
        }
    }

    public AABB reach() {
        return new AABB(getX() - 1D, getY() - 1D, getZ() - 1D, getX() + 1D, getY() + 1D, getZ() + 1D)
                .inflate(REACH_XZ - 1D, REACH_Y - 1D, REACH_XZ - 1D);
    }

    // GameTest 直接调：测试玩家不在世界的玩家列表里
    public int affectPlayers(Collection<? extends Player> players) {
        AABB reach = reach();
        boolean radiation = HoannaHazardsConfig.radiationEnabled();
        int hit = 0;
        for (Player player : players) {
            if (player instanceof FakePlayer || !player.isAlive() || player.isCreative() || player.isSpectator()
                    || !player.getBoundingBox().intersects(reach)
                    // 首领的毒雾是招式：只看是不是参战者，海纳尔调谐挡不住（环境抗性照常减）
                    || (boss == null ? CuriosCompat.has(player, ECBaubles.HOANNA_ATTUNED) : !BossRules.isSkillTarget(boss, player))) {
                continue;
            }
            if (radiation) {
                Radiation.add(player, DOSE);
            }
            HoannaHazards.fumePoison(player, this);
            hit++;
        }
        return hit;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ec5_age", age);
        tag.putBoolean("ec5_natural", natural);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        age = tag.getInt("ec5_age");
        natural = tag.getBoolean("ec5_natural");
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || super.isInvulnerableTo(source);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurt(source, amount);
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
    protected void pushEntities() {
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return false;
    }

    @Override
    protected MovementEmission getMovementEmission() {
        return MovementEmission.NONE;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean canDrownInFluidType(FluidType type) {
        return false;
    }

    @Override
    public boolean isAffectedByPotions() {
        return false;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    public boolean startRiding(Entity vehicle, boolean force) {
        return false;
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    // 读档后首领的技能实体都不回来
    @Override
    public boolean shouldBeSaved() {
        return boss == null && super.shouldBeSaved();
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return true;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }
}
