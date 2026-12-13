package com.flameforge.essentialcraft5.entity.mob.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.anim.MobAnimStates;
import com.flameforge.essentialcraft5.entity.mob.ECMonster;
import com.flameforge.essentialcraft5.hoanna.Radiation;
import com.flameforge.essentialcraft5.network.S2CGunBeamPacket;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesA;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesA.Config.ScavengerValues;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import com.flameforge.essentialcraft5.util.SpawnOrigin.Origin;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Locale;
import java.util.UUID;

// 指令带了别的 NBT 会跳过初始化，没定武器的第一刻按 UUID 补一件，同一只每次补的都一样
public class HoannaScavengerEntity extends ECMonster {

    public static final int ANIM_SWING = 0;
    public static final int ANIM_AIM = 1;
    public static final int ANIM_SHOOT = 2;
    public static final int ANIM_STIM = 3;
    public static final int ANIM_FLARE = 4;

    public static final String TAG_WEAPON = "weapon";
    public static final String TAG_CAPTAIN = EssentialCraft5.MODID + ":scavenger_captain";
    public static final int MINION_RADIUS = 32;
    // 枪械光束包的 balance 值，0 = 中性青色
    public static final int RIFLE_COLOR = 0;
    public static final double SHIELD_COS = Math.cos(Math.toRadians(45D));
    // 0 起算，1 = 再生 II
    public static final int STIM_AMPLIFIER = 1;

    private static final String TAG_STIM_COOLDOWN = "stim_cooldown";
    private static final String TAG_FLARE_USED = "flare_used";

    private static final EntityDataAccessor<Byte> DATA_WEAPON = SynchedEntityData.defineId(HoannaScavengerEntity.class, EntityDataSerializers.BYTE);

    public enum Weapon {
        CROWBAR,
        RIFLE;

        public String serializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Weapon byName(String name) {
            for (Weapon weapon : values()) {
                if (weapon.serializedName().equals(name)) {
                    return weapon;
                }
            }
            return CROWBAR;
        }

        public static Weapon byId(int id) {
            return id == RIFLE.ordinal() ? RIFLE : CROWBAR;
        }
    }

    public final MobAnimStates anims = new MobAnimStates(5).channel(ANIM_SWING, 1).channel(ANIM_AIM, 1).channel(ANIM_SHOOT, 1)
            .channel(ANIM_STIM, 1).channel(ANIM_FLARE, 1);

    private boolean weaponKnown;
    private int stimCooldown;
    private boolean flareUsed;

    public HoannaScavengerEntity(EntityType<? extends HoannaScavengerEntity> type, Level level) {
        super(type, level);
        this.xpReward = 10;
    }

    public static AttributeSupplier.Builder createAttributes() {
        ScavengerValues defaults = ECHoannaNativesA.Config.SCAVENGER_DEFAULTS;
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, defaults.maxHealth())
                .add(Attributes.ARMOR, defaults.armor())
                .add(Attributes.ATTACK_DAMAGE, defaults.crowbarDamage())
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.FOLLOW_RANGE, 24.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_WEAPON, (byte) Weapon.CROWBAR.ordinal());
    }

    public static boolean checkScavengerSpawnRules(EntityType<HoannaScavengerEntity> type, ServerLevelAccessor level, MobSpawnType reason,
                                                   BlockPos pos, RandomSource random) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        if (isSurfaceSpot(level, pos)) {
            return Mob.checkMobSpawnRules(type, level, reason, pos, random);
        }
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random);
    }

    public static boolean isSurfaceSpot(LevelReader level, BlockPos pos) {
        return surfaceRule(pos.getY(), level.canSeeSky(pos), ECHoannaNativesA.Config.scavenger().surfaceMinY());
    }

    public static boolean surfaceRule(int y, boolean openSky, int minY) {
        return openSky && y >= minY;
    }

    // 原版怪物在亮处会被走向价值这一关拦下（PathfinderMob.checkSpawnRules），白天地表变体的位置要在这里放行
    @Override
    public boolean checkSpawnRules(LevelAccessor level, MobSpawnType reason) {
        if (isSurfaceSpot(level, blockPosition())) {
            return true;
        }
        return super.checkSpawnRules(level, reason);
    }

    public void applyConfiguredAttributes() {
        ScavengerValues cfg = ECHoannaNativesA.Config.scavenger();
        setBase(Attributes.MAX_HEALTH, cfg.maxHealth());
        setBase(Attributes.ARMOR, cfg.armor());
        setBase(Attributes.ATTACK_DAMAGE, weapon() == Weapon.RIFLE ? cfg.rifleDamage() : cfg.crowbarDamage());
        setHealth(getMaxHealth());
    }

    private void setBase(Holder<Attribute> attribute, double value) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData spawnData) {
        setWeapon(level.getRandom().nextDouble() < ECHoannaNativesA.Config.scavenger().rifleChance() ? Weapon.RIFLE : Weapon.CROWBAR);
        applyConfiguredAttributes();
        return super.finalizeSpawn(level, difficulty, reason, spawnData);
    }

    public Weapon weapon() {
        return Weapon.byId(entityData.get(DATA_WEAPON));
    }

    public void setWeapon(Weapon weapon) {
        entityData.set(DATA_WEAPON, (byte) weapon.ordinal());
        weaponKnown = true;
        ScavengerValues cfg = ECHoannaNativesA.Config.scavenger();
        setBase(Attributes.ATTACK_DAMAGE, weapon == Weapon.RIFLE ? cfg.rifleDamage() : cfg.crowbarDamage());
    }

    private void ensureWeapon() {
        if (!weaponKnown) {
            setWeapon((getUUID().getLeastSignificantBits() & 1L) == 0L ? Weapon.CROWBAR : Weapon.RIFLE);
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new RifleGoal());
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.0D, false) {
            @Override
            public boolean canUse() {
                return weapon() == Weapon.CROWBAR && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return weapon() == Weapon.CROWBAR && super.canContinueToUse();
            }
        });
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, HoannaScavengerEntity.class).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void tick() {
        if (!level().isClientSide) {
            ensureWeapon();
        }
        super.tick();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (stimCooldown > 0) {
            stimCooldown--;
        }
        if (wantsStim()) {
            stim();
        }
        if (wantsFlare()) {
            fireFlare(getTarget());
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit) {
            anims.play(this, ANIM_SWING);
        }
        return hit;
    }

    public boolean rifleCanHit(LivingEntity target) {
        double range = ECHoannaNativesA.Config.scavenger().rifleRange();
        Vec3 eye = getEyePosition();
        Vec3 center = target.getBoundingBox().getCenter();
        return eye.distanceToSqr(center) <= range * range && level().clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    public boolean shootRifle(LivingEntity target) {
        if (!(level() instanceof ServerLevel server)) {
            return false;
        }
        Vec3 eye = getEyePosition();
        Vec3 center = target.getBoundingBox().getCenter();
        boolean clear = isSkillTarget(target) && rifleCanHit(target);
        Vec3 end = center;
        if (!clear) {
            HitResult block = level().clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            end = block.getLocation();
        }
        S2CGunBeamPacket.sendAround(server, getId(), eye, end, RIFLE_COLOR);
        playSound(ECHoannaNativesA.SOUND_SCAVENGER_SHOOT.get(), 1F, 0.9F + random.nextFloat() * 0.2F);
        anims.play(this, ANIM_SHOOT);
        return clear && target.hurt(ECDamageTypes.mobBolt(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE));
    }

    public int irradiate(ServerPlayer player, DamageSource source) {
        ScavengerValues cfg = ECHoannaNativesA.Config.scavenger();
        int dose;
        if (source.getDirectEntity() == this && source.is(DamageTypes.MOB_ATTACK)) {
            dose = cfg.crowbarDose();
        } else if (source.getDirectEntity() == null && source.is(ECDamageTypes.MOB_BOLT)) {
            dose = cfg.rifleDose();
        } else {
            return Radiation.get(player);
        }
        return Radiation.addFloored(player, dose, 0F);
    }

    public boolean wantsStim() {
        double threshold = ECHoannaNativesA.Config.scavenger().stimHealth();
        return threshold > 0D && stimCooldown <= 0 && isAlive() && getHealth() <= getMaxHealth() * threshold;
    }

    public void stim() {
        ScavengerValues cfg = ECHoannaNativesA.Config.scavenger();
        addEffect(new MobEffectInstance(MobEffects.REGENERATION, cfg.stimTicks(), STIM_AMPLIFIER));
        stimCooldown = cfg.stimCooldown();
        anims.play(this, ANIM_STIM);
        playSound(ECHoannaNativesA.SOUND_SCAVENGER_STIM.get(), 1F, 1F);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY(0.6D), getZ(), 6, 0.3D, 0.4D, 0.3D, 0D);
        }
    }

    public int stimCooldown() {
        return stimCooldown;
    }

    public boolean wantsFlare() {
        ScavengerValues cfg = ECHoannaNativesA.Config.scavenger();
        return isElite() && !flareUsed && cfg.eliteSummonCount() > 0 && isAlive() && getHealth() <= getMaxHealth() * cfg.eliteFlareHealth();
    }

    public boolean flareUsed() {
        return flareUsed;
    }

    @Nullable
    public UUID captain() {
        CompoundTag data = getPersistentData();
        return data.hasUUID(TAG_CAPTAIN) ? data.getUUID(TAG_CAPTAIN) : null;
    }

    public int minionCount() {
        UUID self = getUUID();
        return level().getEntitiesOfClass(HoannaScavengerEntity.class, getBoundingBox().inflate(MINION_RADIUS),
                s -> s != this && s.isAlive() && self.equals(s.captain())).size();
    }

    public int fireFlare(@Nullable LivingEntity target) {
        if (!(level() instanceof ServerLevel server) || !isElite() || flareUsed) {
            return 0;
        }
        int want = ECHoannaNativesA.Config.scavenger().eliteSummonCount();
        if (want <= 0) {
            return 0;
        }
        flareUsed = true;
        anims.play(this, ANIM_FLARE);
        playSound(ECHoannaNativesA.SOUND_SCAVENGER_FLARE.get(), 1.5F, 1F);
        server.sendParticles(ParticleTypes.FIREWORK, getX(), getY() + 3D, getZ(), 24, 0.3D, 0.6D, 0.3D, 0.05D);
        server.sendParticles(ParticleTypes.FLAME, getX(), getY() + 3D, getZ(), 8, 0.2D, 0.2D, 0.2D, 0.01D);
        int spawned = 0;
        for (int i = 0; i < want; i++) {
            HoannaScavengerEntity minion = ECHoannaNativesA.HOANNA_SCAVENGER.get().create(server);
            if (minion == null) {
                break;
            }
            Vec3 at = minionSpot(minion);
            if (at == null) {
                continue;
            }
            minion.moveTo(at.x, at.y, at.z, getYRot(), 0F);
            minion.getPersistentData().putUUID(TAG_CAPTAIN, getUUID());
            SpawnOrigin.set(minion, Origin.SUMMONED);
            EventHooks.finalizeMobSpawn(minion, server, server.getCurrentDifficultyAt(minion.blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            if (minion.isSpawnCancelled()) {
                continue;
            }
            if (target != null) {
                minion.setTarget(target);
            }
            if (server.addFreshEntity(minion)) {
                spawned++;
            }
        }
        return spawned;
    }

    @Nullable
    private Vec3 minionSpot(HoannaScavengerEntity minion) {
        for (int i = 0; i < 10; i++) {
            double angle = random.nextDouble() * Math.PI * 2D;
            double radius = 1.5D + random.nextDouble() * 1.5D;
            BlockPos.MutableBlockPos pos = BlockPos.containing(getX() + Math.cos(angle) * radius, getY() + 1D, getZ() + Math.sin(angle) * radius).mutable();
            for (int dy = 0; dy < 4; dy++) {
                BlockPos below = pos.below();
                if (!level().getBlockState(below).getCollisionShape(level(), below).isEmpty()) {
                    Vec3 at = new Vec3(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
                    AABB box = minion.getType().getDimensions().makeBoundingBox(at);
                    if (level().noCollision(minion, box) && !level().containsAnyLiquid(box)) {
                        return at;
                    }
                    break;
                }
                pos.move(0, -1, 0);
            }
        }
        return null;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && isElite() && source.is(DamageTypeTags.IS_PROJECTILE) && FrostbittenEntity.shieldFacing(this, source, SHIELD_COS)) {
            playSound(ECHoannaNativesA.SOUND_SCAVENGER_SHIELD.get(), 1F, 0.9F + random.nextFloat() * 0.2F);
            return false;
        }
        return super.hurt(source, amount);
    }

    /** 叫来的不给经验（队长打信号弹只一次，但困住队长和叫来的一起磨也不该多拿） */
    @Override
    protected int getBaseExperienceReward() {
        return captain() != null ? 0 : super.getBaseExperienceReward();
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (!anims.handle(id, tickCount)) {
            super.handleEntityEvent(id);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ECHoannaNativesA.SOUND_SCAVENGER_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECHoannaNativesA.SOUND_SCAVENGER_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECHoannaNativesA.SOUND_SCAVENGER_DEATH.get();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString(TAG_WEAPON, weapon().serializedName());
        tag.putInt(TAG_STIM_COOLDOWN, stimCooldown);
        tag.putBoolean(TAG_FLARE_USED, flareUsed);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(TAG_WEAPON)) {
            // 只换同步数据和标记，不动攻击属性：属性存档里已经带着生成时的值（改了配置也不跟着变）
            entityData.set(DATA_WEAPON, (byte) Weapon.byName(tag.getString(TAG_WEAPON)).ordinal());
            weaponKnown = true;
        }
        stimCooldown = Math.max(0, tag.getInt(TAG_STIM_COOLDOWN));
        flareUsed = tag.getBoolean(TAG_FLARE_USED);
    }

    private final class RifleGoal extends Goal {
        private int aimTicks;
        private int restTicks;
        private int repath;

        RifleGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return weapon() == Weapon.RIFLE && target != null && target.isAlive() && canAttack(target);
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            aimTicks = 0;
            repath = 0;
        }

        @Override
        public void stop() {
            aimTicks = 0;
            getNavigation().stop();
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null) {
                return;
            }
            getLookControl().setLookAt(target, 30F, 30F);
            if (restTicks > 0) {
                restTicks--;
            }
            ScavengerValues cfg = ECHoannaNativesA.Config.scavenger();
            boolean canHit = rifleCanHit(target) && getSensing().hasLineOfSight(target);
            if (!canHit) {
                aimTicks = 0;
                if (--repath <= 0) {
                    getNavigation().moveTo(target, 1.0D);
                    repath = 10;
                }
                return;
            }
            getNavigation().stop();
            if (restTicks > 0) {
                return;
            }
            if (aimTicks == 0) {
                anims.play(HoannaScavengerEntity.this, ANIM_AIM);
                playSound(ECHoannaNativesA.SOUND_SCAVENGER_AIM.get(), 0.8F, 1F);
            }
            if (++aimTicks >= cfg.rifleAim()) {
                shootRifle(target);
                aimTicks = 0;
                restTicks = cfg.rifleRest();
            }
        }
    }
}
