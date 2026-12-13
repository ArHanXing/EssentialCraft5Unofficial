package com.flameforge.essentialcraft5.entity.mob.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.mob.ECMonster;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesB;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

// 技能实体：进 growth_excluded，不放进 hoanna_natives，矩阵图谱的「海纳尔原生」不记它
public class ChaosLarvaEntity extends ECMonster {

    public static final String TAG_MOTHER = EssentialCraft5.MODID + ":larva_mother";

    public static final int DEFAULT_LIFETIME = 800;

    private int lifetime = DEFAULT_LIFETIME;
    private int age;

    public ChaosLarvaEntity(EntityType<? extends ChaosLarvaEntity> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 6.0D)
                .add(Attributes.ARMOR, 0.0D)
                .add(Attributes.ATTACK_DAMAGE, 2.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                .add(Attributes.FOLLOW_RANGE, 24.0D);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1D, false));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.9D));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Nullable
    public UUID mother() {
        CompoundTag data = getPersistentData();
        return data.hasUUID(TAG_MOTHER) ? data.getUUID(TAG_MOTHER) : null;
    }

    public void setMother(UUID mother) {
        getPersistentData().putUUID(TAG_MOTHER, mother);
    }

    public int ticksLeft() {
        return Math.max(0, lifetime - age);
    }

    public void setLifetime(int ticks) {
        this.lifetime = Math.max(1, ticks);
    }

    // 不算死亡：不掉东西、不给经验、不发死亡事件
    public void tickLifetime() {
        if (level().isClientSide || isRemoved()) {
            return;
        }
        if (++age >= lifetime) {
            if (level() instanceof ServerLevel server) {
                server.sendParticles(new DustParticleOptions(ChaosAberrantEntity.CHAOS_RED, 1F), getX(), getY(0.5D), getZ(), 8, 0.2D, 0.15D, 0.2D, 0D);
            }
            discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        tickLifetime();
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean hasEliteVariant() {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    protected int getBaseExperienceReward() {
        return 0;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ECHoannaNativesB.SOUND_LARVA_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECHoannaNativesB.SOUND_LARVA_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECHoannaNativesB.SOUND_LARVA_DEATH.get();
    }

    @Override
    protected float getSoundVolume() {
        return 0.6F;
    }
}
