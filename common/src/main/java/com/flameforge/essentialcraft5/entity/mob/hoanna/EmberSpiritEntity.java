package com.flameforge.essentialcraft5.entity.mob.hoanna;

import com.flameforge.essentialcraft5.entity.anim.MobAnimStates;
import com.flameforge.essentialcraft5.entity.mob.ECFlyingMonster;
import com.flameforge.essentialcraft5.entity.mob.MobWeakness;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvents;
import com.flameforge.essentialcraft5.item.ember.EmberKind;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesB;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesB.Config.EmberValues;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.EnumSet;
import java.util.Locale;

// 指令带了别的 NBT 会跳过初始化，没写种类的第一刻补上
public class EmberSpiritEntity extends ECFlyingMonster {

    public static final int ANIM_CAST = 0;
    public static final int ANIM_VOLLEY = 1;

    public static final String TAG_EMBER = "Ember";
    public static final String TAG_EMBER_SECOND = "EmberSecond";

    public static final int VOLLEY_GAP = 6;
    public static final int WIND_UP = 4;
    public static final int WANDER_MAX_ALTITUDE = 5;
    private static final byte NO_SECOND = -1;

    private static final EntityDataAccessor<Byte> DATA_EMBER = SynchedEntityData.defineId(EmberSpiritEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_EMBER_SECOND = SynchedEntityData.defineId(EmberSpiritEntity.class, EntityDataSerializers.BYTE);

    public final MobAnimStates anims = new MobAnimStates(2).channel(ANIM_CAST, 1).channel(ANIM_VOLLEY, 1);

    private boolean emberKnown;
    private int shootCooldown = 20;
    private int volleyLeft;
    private int volleyDelay;

    public EmberSpiritEntity(EntityType<? extends EmberSpiritEntity> type, Level level) {
        super(type, level);
        this.xpReward = 10;
    }

    public static AttributeSupplier.Builder createAttributes() {
        EmberValues d = ECHoannaNativesB.Config.EMBER_DEFAULTS;
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, d.maxHealth())
                .add(Attributes.ARMOR, d.armor())
                .add(Attributes.ATTACK_DAMAGE, d.boltDamage())
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.FLYING_SPEED, 0.35D)
                .add(Attributes.FOLLOW_RANGE, 24.0D);
    }

    public static int color(EmberKind kind) {
        return switch (kind) {
            case ACIDIC -> 0x9CE04A;
            case CHAOS -> 0xD8324A;
            case COMMON -> 0xE08A3A;
            case CORRUPTED -> 0x8A4CC0;
            case CRYSTAL -> 0x7FDCF2;
            case DIVINE -> 0xFFE58A;
            case MAGICAL -> 0xE070E8;
            case FLAME -> 0xFF5A1E;
        };
    }

    public static Vector3f rgb(EmberKind kind) {
        int c = color(kind);
        return new Vector3f(((c >> 16) & 0xFF) / 255F, ((c >> 8) & 0xFF) / 255F, (c & 0xFF) / 255F);
    }

    public static String key(EmberKind kind) {
        return kind.name().toLowerCase(Locale.ROOT);
    }

    @Nullable
    public static EmberKind byKey(String key) {
        for (EmberKind kind : EmberKind.values()) {
            if (key(kind).equals(key)) {
                return kind;
            }
        }
        return null;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_EMBER, (byte) EmberKind.COMMON.ordinal());
        builder.define(DATA_EMBER_SECOND, NO_SECOND);
    }

    public EmberKind getEmber() {
        EmberKind[] all = EmberKind.values();
        return all[Math.floorMod(entityData.get(DATA_EMBER), all.length)];
    }

    @Nullable
    public EmberKind getSecondEmber() {
        byte b = entityData.get(DATA_EMBER_SECOND);
        EmberKind[] all = EmberKind.values();
        return b < 0 || b >= all.length ? null : all[b];
    }

    public void setEmber(EmberKind kind) {
        entityData.set(DATA_EMBER, (byte) kind.ordinal());
        emberKnown = true;
        EmberKind second = getSecondEmber();
        if (second == kind) {
            entityData.set(DATA_EMBER_SECOND, NO_SECOND);
            ensureSecond();
        }
    }

    public void setSecondEmber(@Nullable EmberKind kind) {
        entityData.set(DATA_EMBER_SECOND, kind == null || kind == getEmber() ? NO_SECOND : (byte) kind.ordinal());
    }

    public void pickEmber(RandomSource random) {
        EmberKind[] all = EmberKind.values();
        setEmber(all[random.nextInt(all.length)]);
        ensureSecond();
    }

    private void ensureSecond() {
        if (!isElite() || getSecondEmber() != null) {
            return;
        }
        EmberKind[] all = EmberKind.values();
        int pick = random.nextInt(all.length - 1);
        if (pick >= getEmber().ordinal()) {
            pick++;
        }
        setSecondEmber(all[pick]);
    }

    @Override
    public void setElite(boolean elite) {
        super.setElite(elite);
        if (isElite()) {
            ensureSecond();
        }
    }

    @Override
    public boolean hasTrait(TagKey<EntityType<?>> trait) {
        return trait == MobWeakness.WEAK_TO_FREEZING || super.hasTrait(trait);
    }

    public static boolean checkEmberSpawnRules(EntityType<EmberSpiritEntity> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos,
                                               RandomSource random) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        if (sunArrayOpenSky(level, pos)) {
            return Monster.checkAnyLightMonsterSpawnRules(type, level, reason, pos, random);
        }
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random);
    }

    // 原版怪物在亮处会被走向价值拦下（Monster.getWalkTargetValue 在亮度高于约 12 时为负），日阵正午露天亮度 15，
    // 光过了放置判定还是刷不出来，所以日阵里露天的位置在这里放行
    @Override
    public boolean checkSpawnRules(LevelAccessor level, MobSpawnType reason) {
        if (level instanceof ServerLevelAccessor server && sunArrayOpenSky(server, blockPosition())) {
            return true;
        }
        return super.checkSpawnRules(level, reason);
    }

    public static boolean sunArrayOpenSky(ServerLevelAccessor level, BlockPos pos) {
        return HoannaEvents.isActive(level.getLevel(), HoannaEvent.SUN_ARRAY) && level.canSeeSky(pos);
    }

    public void applyConfiguredAttributes() {
        EmberValues cfg = ECHoannaNativesB.Config.ember();
        setBase(Attributes.MAX_HEALTH, cfg.maxHealth());
        setBase(Attributes.ARMOR, cfg.armor());
        setBase(Attributes.ATTACK_DAMAGE, cfg.boltDamage());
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
        applyConfiguredAttributes();
        pickEmber(random);
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
        ensureSecond();
        return data;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString(TAG_EMBER, key(getEmber()));
        EmberKind second = getSecondEmber();
        if (second != null) {
            tag.putString(TAG_EMBER_SECOND, key(second));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(TAG_EMBER, Tag.TAG_STRING)) {
            EmberKind kind = byKey(tag.getString(TAG_EMBER));
            if (kind != null) {
                entityData.set(DATA_EMBER, (byte) kind.ordinal());
                emberKnown = true;
            }
        }
        if (tag.contains(TAG_EMBER_SECOND, Tag.TAG_STRING)) {
            setSecondEmber(byKey(tag.getString(TAG_EMBER_SECOND)));
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new AttackGoal());
        goalSelector.addGoal(7, new WanderGoal());
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8F));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (random.nextInt(2) == 0) {
                level().addParticle(new DustParticleOptions(rgb(getEmber()), 0.8F), getRandomX(0.45D), getY() + 0.2D + random.nextDouble() * 0.8D,
                        getRandomZ(0.45D), 0D, 0.02D, 0D);
            }
            if (random.nextInt(6) == 0) {
                level().addParticle(ParticleTypes.SMALL_FLAME, getRandomX(0.3D), getY(0.6D), getRandomZ(0.3D), 0D, 0.01D, 0D);
            }
        } else if (!emberKnown) {
            pickEmber(random);
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (!anims.handle(id, tickCount)) {
            super.handleEntityEvent(id);
        }
    }

    @Nullable
    public EmberSpiritBoltEntity shootAt(LivingEntity target, EmberKind kind) {
        EmberSpiritBoltEntity bolt = new EmberSpiritBoltEntity(level(), this, kind, (float) getAttributeValue(Attributes.ATTACK_DAMAGE));
        double dx = target.getX() - bolt.getX();
        double dy = target.getY(0.5D) - bolt.getY();
        double dz = target.getZ() - bolt.getZ();
        bolt.shoot(dx, dy, dz, EmberSpiritBoltEntity.SPEED, 2F);
        playSound(ECHoannaNativesB.SOUND_EMBER_SHOOT.get(), 0.8F, 1F + (random.nextFloat() - 0.5F) * 0.2F);
        return level().addFreshEntity(bolt) ? bolt : null;
    }

    @Nullable
    public Vec3 strafePoint(LivingEntity target) {
        double current = Math.atan2(getZ() - target.getZ(), getX() - target.getX());
        for (int i = 0; i < 6; i++) {
            double angle = current + (random.nextDouble() - 0.5D) * Math.PI * 0.8D;
            double radius = 5D + random.nextDouble() * 4D;
            Vec3 dest = new Vec3(target.getX() + Math.cos(angle) * radius, target.getY() + 2D + random.nextDouble() * 2D,
                    target.getZ() + Math.sin(angle) * radius);
            if (canFlyTo(dest)) {
                return dest;
            }
        }
        return null;
    }

    public boolean canFlyTo(Vec3 dest) {
        if (!level().isLoaded(BlockPos.containing(dest))) {
            return false;
        }
        AABB box = getBoundingBox().move(dest.subtract(position()));
        if (!level().noCollision(this, box) || level().containsAnyLiquid(box)) {
            return false;
        }
        double mid = getBbHeight() / 2D;
        return level().clip(new ClipContext(position().add(0D, mid, 0D), dest.add(0D, mid, 0D), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return 2;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ECHoannaNativesB.SOUND_EMBER_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECHoannaNativesB.SOUND_EMBER_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECHoannaNativesB.SOUND_EMBER_DEATH.get();
    }

    @Override
    protected float getSoundVolume() {
        return 0.7F;
    }

    private final class AttackGoal extends Goal {
        private int repositionTicks;

        AttackGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return target != null && target.isAlive() && canAttack(target);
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
            repositionTicks = 0;
        }

        @Override
        public void stop() {
            volleyLeft = 0;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null) {
                return;
            }
            getLookControl().setLookAt(target, 30F, 30F);
            if (--repositionTicks <= 0) {
                Vec3 dest = strafePoint(target);
                if (dest != null) {
                    getMoveControl().setWantedPosition(dest.x, dest.y, dest.z, 1D);
                }
                repositionTicks = 20 + random.nextInt(25);
            }
            if (volleyLeft > 0) {
                if (--volleyDelay <= 0) {
                    EmberKind second = getSecondEmber();
                    EmberKind kind = volleyLeft == 1 && second != null ? second : getEmber();
                    shootAt(target, kind);
                    volleyLeft--;
                    volleyDelay = VOLLEY_GAP;
                }
                return;
            }
            EmberValues cfg = ECHoannaNativesB.Config.ember();
            double range = cfg.shootRange();
            if (--shootCooldown <= 0 && getSensing().hasLineOfSight(target) && distanceToSqr(target) <= range * range) {
                volleyLeft = getSecondEmber() != null ? 2 : 1;
                volleyDelay = WIND_UP;
                anims.play(EmberSpiritEntity.this, volleyLeft > 1 ? ANIM_VOLLEY : ANIM_CAST);
                shootCooldown = cfg.shootInterval() + random.nextInt(21) - 10;
            }
        }
    }

    private final class WanderGoal extends Goal {

        WanderGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return getTarget() == null && !getMoveControl().hasWanted() && random.nextInt(reducedTickDelay(30)) == 0;
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }

        @Override
        public void start() {
            for (int i = 0; i < 6; i++) {
                Vec3 dest = position().add((random.nextDouble() - 0.5D) * 10D, (random.nextDouble() - 0.5D) * 4D, (random.nextDouble() - 0.5D) * 10D);
                if (canFlyTo(dest) && nearGround(dest)) {
                    getMoveControl().setWantedPosition(dest.x, dest.y, dest.z, 0.6D);
                    return;
                }
            }
        }

        private boolean nearGround(Vec3 dest) {
            BlockPos.MutableBlockPos pos = BlockPos.containing(dest).mutable();
            for (int i = 0; i <= WANDER_MAX_ALTITUDE; i++) {
                if (!level().getBlockState(pos).getCollisionShape(level(), pos).isEmpty()) {
                    return true;
                }
                pos.move(0, -1, 0);
            }
            return false;
        }
    }
}
