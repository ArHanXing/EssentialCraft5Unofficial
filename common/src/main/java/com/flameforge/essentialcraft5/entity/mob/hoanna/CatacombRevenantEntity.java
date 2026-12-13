package com.flameforge.essentialcraft5.entity.mob.hoanna;

import com.flameforge.essentialcraft5.entity.anim.MobAnimStates;
import com.flameforge.essentialcraft5.entity.mob.ECMonster;
import com.flameforge.essentialcraft5.entity.mob.MobSpawnRules;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesC;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesC.Config.RevenantValues;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

// 弹射物穿不穿过按这一发和这一只的 UUID 定死：同一发箭不会这一刻穿过、下一刻又打中，
// 两端算出来一样，客户端的箭也不会先弹开再被拉回去
public class CatacombRevenantEntity extends ECMonster {

    public static final int ANIM_SLASH = 0;
    public static final int ANIM_CALL = 1;
    public static final int NEARBY_RADIUS = 32;
    public static final int BLADE_RADIUS = 48;
    public static final int CALL_WIND_UP = 10;
    private static final double BLADE_SIDE = 0.9D;
    private static final double BLADE_HEIGHT = 2.1D;

    private static final String TAG_BLADE_COOLDOWN = "blade_cooldown";

    public static final SpawnPlacements.SpawnPredicate<CatacombRevenantEntity> SPAWN_RULES =
            MobSpawnRules.capped(CatacombRevenantEntity::checkRevenantSpawnRules, () -> NEARBY_RADIUS,
                    () -> ECHoannaNativesC.Config.revenant().nearbyCap());

    public final MobAnimStates anims = new MobAnimStates(2).channel(ANIM_SLASH, 1).channel(ANIM_CALL, 1);

    private int bladeCooldown = 80;
    private int callTicks;

    public CatacombRevenantEntity(EntityType<? extends CatacombRevenantEntity> type, Level level) {
        super(type, level);
        this.xpReward = 8;
    }

    public static AttributeSupplier.Builder createAttributes() {
        RevenantValues defaults = ECHoannaNativesC.Config.REVENANT_DEFAULTS;
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, defaults.maxHealth())
                .add(Attributes.ARMOR, defaults.armor())
                .add(Attributes.ATTACK_DAMAGE, defaults.attackDamage())
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.FOLLOW_RANGE, 24D);
    }

    public static boolean checkRevenantSpawnRules(EntityType<CatacombRevenantEntity> type, ServerLevelAccessor level, MobSpawnType reason,
                                                  BlockPos pos, RandomSource random) {
        return level.getDifficulty() != Difficulty.PEACEFUL && level.getMaxLocalRawBrightness(pos) <= ECHoannaNativesC.Config.revenant().maxLight()
                && Mob.checkMobSpawnRules(type, level, reason, pos, random);
    }

    public void applyConfiguredAttributes() {
        RevenantValues cfg = ECHoannaNativesC.Config.revenant();
        setBase(Attributes.MAX_HEALTH, cfg.maxHealth());
        setBase(Attributes.ARMOR, cfg.armor());
        setBase(Attributes.ATTACK_DAMAGE, cfg.attackDamage());
        setHealth(getMaxHealth());
    }

    private void setBase(Attribute attribute, double value) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData spawnData, @Nullable CompoundTag dataTag) {
        applyConfiguredAttributes();
        return super.finalizeSpawn(level, difficulty, reason, spawnData, dataTag);
    }

    @Override
    public MobType getMobType() {
        return MobType.UNDEAD;
    }

    public static boolean passesThrough(UUID projectile, UUID revenant, double chance) {
        if (chance <= 0D) {
            return false;
        }
        if (chance >= 1D) {
            return true;
        }
        long h = projectile.getMostSignificantBits() * 0x9E3779B97F4A7C15L ^ projectile.getLeastSignificantBits();
        h ^= revenant.getMostSignificantBits() * 0xC2B2AE3D27D4EB4FL ^ revenant.getLeastSignificantBits() * 0x165667B19E3779F9L;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53 < chance;
    }

    public boolean passesThrough(Projectile projectile) {
        return passesThrough(projectile.getUUID(), getUUID(), ECHoannaNativesC.Config.revenant().passChance());
    }

    public void showPhase(Vec3 at) {
        if (level().isClientSide) {
            for (int i = 0; i < 4; i++) {
                level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y, at.z, (random.nextDouble() - 0.5D) * 0.05D, 0.03D,
                        (random.nextDouble() - 0.5D) * 0.05D);
            }
        }
    }

    @Override
    public void die(DamageSource source) {
        boolean wasAlive = !isRemoved() && !dead;
        super.die(source);
        // 死亡事件被别的模组 / 插件取消时父类不会把 dead 置上，这时不算死、不发骨誓
        if (wasAlive && dead && level() instanceof ServerLevel server) {
            boneOath(server);
        }
    }

    public int boneOath(ServerLevel server) {
        RevenantValues cfg = ECHoannaNativesC.Config.revenant();
        if (cfg.oathTicks() <= 0) {
            return 0;
        }
        double radius = cfg.oathRadius();
        List<CatacombRevenantEntity> allies = server.getEntitiesOfClass(CatacombRevenantEntity.class, getBoundingBox().inflate(radius),
                other -> other != this && other.isAlive() && other.distanceToSqr(this) <= radius * radius);
        for (CatacombRevenantEntity ally : allies) {
            ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, cfg.oathTicks(), 0), this);
        }
        if (!allies.isEmpty()) {
            playSound(ECHoannaNativesC.SOUND_REVENANT_OATH.get(), 1F, 1F);
        }
        return allies.size();
    }

    public int bladeCount() {
        UUID self = getUUID();
        return level().getEntitiesOfClass(RevenantBladeEntity.class, getBoundingBox().inflate(BLADE_RADIUS),
                blade -> blade.isAlive() && blade.getOwner() != null && self.equals(blade.getOwner().getUUID())).size();
    }

    public int summonBlades(LivingEntity target) {
        if (!(level() instanceof ServerLevel server) || !isElite() || !isSkillTarget(target)) {
            return 0;
        }
        RevenantValues cfg = ECHoannaNativesC.Config.revenant();
        int want = cfg.bladeCount() - bladeCount();
        int spawned = 0;
        for (int i = 0; i < want; i++) {
            double side = (i % 2 == 0 ? 1D : -1D) * BLADE_SIDE * (1 + i / 2);
            Vec3 right = Vec3.directionFromRotation(0F, getYRot() + 90F);
            Vec3 at = position().add(right.scale(side)).add(0D, BLADE_HEIGHT, 0D);
            if (RevenantBladeEntity.launch(server, this, target, at, (float) cfg.bladeDamage(), cfg.bladeHoming()) != null) {
                spawned++;
            }
        }
        if (spawned > 0) {
            playSound(ECHoannaNativesC.SOUND_REVENANT_BLADES.get(), 1F, 1F);
        }
        return spawned;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!isElite()) {
            return;
        }
        RevenantValues cfg = ECHoannaNativesC.Config.revenant();
        LivingEntity target = getTarget();
        if (callTicks > 0) {
            if (--callTicks == 0 && target != null) {
                summonBlades(target);
            }
            return;
        }
        if (bladeCooldown > 0) {
            bladeCooldown--;
            return;
        }
        if (cfg.bladeInterval() > 0 && target != null && isSkillTarget(target) && getSensing().hasLineOfSight(target)) {
            bladeCooldown = cfg.bladeInterval();
            if (bladeCount() < cfg.bladeCount()) {
                callTicks = CALL_WIND_UP;
                anims.play(this, ANIM_CALL);
            }
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0D, false));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, CatacombRevenantEntity.class).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        anims.play(this, ANIM_SLASH);
        return super.doHurtTarget(target);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide && random.nextInt(isElite() ? 4 : 8) == 0) {
            level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, getRandomX(0.25D), getY(0.6D), getRandomZ(0.25D), 0D, 0.01D, 0D);
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (!anims.handle(id, tickCount)) {
            super.handleEntityEvent(id);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ECHoannaNativesC.SOUND_REVENANT_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECHoannaNativesC.SOUND_REVENANT_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECHoannaNativesC.SOUND_REVENANT_DEATH.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(ECHoannaNativesC.SOUND_REVENANT_STEP.get(), 0.15F, 1F);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(TAG_BLADE_COOLDOWN, bladeCooldown);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        bladeCooldown = Math.max(0, tag.getInt(TAG_BLADE_COOLDOWN));
    }
}
