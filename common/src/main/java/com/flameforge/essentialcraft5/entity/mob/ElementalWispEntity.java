package com.flameforge.essentialcraft5.entity.mob;

import com.flameforge.essentialcraft5.entity.anim.MobAnimStates;
import com.flameforge.essentialcraft5.registry.ECEntities;
import com.flameforge.essentialcraft5.registry.ECWildMobs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.EnumSet;
import java.util.Locale;

// /summon 带了别的 NBT 会跳过初始化，没写元素的第一刻按脚下的群系补上
public class ElementalWispEntity extends ECFlyingMonster {

    public static final String TAG_ELEMENT = "Element";

    public static final int ANIM_CHARGE = 0;
    public static final int ANIM_DASH = 1;
    public static final int ANIM_CAST = 2;

    public static final double ORBIT_RADIUS = 3.5D;
    public static final int CHARGE_TICKS = 10;
    public static final int DASH_TICKS = 14;
    public static final double DASH_SPEED = 0.85D;

    public static final SpawnPlacements.SpawnPredicate<ElementalWispEntity> SPAWN_RULES = spawnRules(ElementalWispEntity::checkWispSpawnRules);

    private static final EntityDataAccessor<Byte> DATA_ELEMENT = SynchedEntityData.defineId(ElementalWispEntity.class, EntityDataSerializers.BYTE);

    public final MobAnimStates anims = new MobAnimStates(3).channel(ANIM_CHARGE, 1).channel(ANIM_DASH, 1).channel(ANIM_CAST, 2);

    private boolean elementKnown;
    private int boltIndex;
    private int boltCooldown;

    public ElementalWispEntity(EntityType<? extends ElementalWispEntity> type, Level level) {
        super(type, level);
        xpReward = 5;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 12D)
                .add(Attributes.ARMOR, 0D)
                .add(Attributes.FLYING_SPEED, 0.55D)
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                .add(Attributes.ATTACK_DAMAGE, 3D)
                .add(Attributes.FOLLOW_RANGE, 24D);
    }

    public enum Element {
        FIRE("fire", 0xFF7A33),
        WATER("water", 0x3FA9FF),
        EARTH("earth", 0xB58A4C),
        AIR("air", 0xD8F6FF);

        private final String id;
        private final int color;

        Element(String id, int color) {
            this.id = id;
            this.color = color;
        }

        public String id() {
            return id;
        }

        public int color() {
            return color;
        }

        public String dropId() {
            return id + "_drops";
        }

        public Vector3f rgb() {
            return new Vector3f(((color >> 16) & 0xFF) / 255F, ((color >> 8) & 0xFF) / 255F, (color & 0xFF) / 255F);
        }

        public static Element byIndex(int index) {
            Element[] all = values();
            return all[Math.floorMod(index, all.length)];
        }

        @Nullable
        public static Element byId(String id) {
            for (Element element : values()) {
                if (element.id.equals(id.toLowerCase(Locale.ROOT))) {
                    return element;
                }
            }
            return null;
        }

        // 山地排在温度前面：裸岩山峰的基础温度正好是 1.0，先判温度就成了火
        public static Element forBiome(Holder<Biome> biome) {
            if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_BEACH)
                    || biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP) || biome.is(Biomes.LUSH_CAVES)) {
                return WATER;
            }
            if (biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_HILL)) {
                return AIR;
            }
            float temperature = biome.value().getBaseTemperature();
            if (temperature >= 1.0F) {
                return FIRE;
            }
            return temperature < 0.15F ? AIR : EARTH;
        }

        public boolean hasTrait(TagKey<EntityType<?>> trait) {
            return switch (this) {
                case FIRE -> trait == MobWeakness.WEAK_TO_FREEZING;
                case WATER -> trait == MobWeakness.WEAK_TO_LIGHTNING;
                case EARTH -> trait == MobWeakness.WEAK_TO_MELEE;
                case AIR -> trait == MobWeakness.WEAK_TO_FIRE || trait == MobWeakness.RESISTS_PROJECTILE;
            };
        }
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_ELEMENT, (byte) Element.EARTH.ordinal());
    }

    public Element getElement() {
        return Element.byIndex(entityData.get(DATA_ELEMENT));
    }

    public void setElement(Element element) {
        entityData.set(DATA_ELEMENT, (byte) element.ordinal());
        elementKnown = true;
    }

    public void pickElementFromBiome() {
        setElement(Element.forBiome(level().getBiome(blockPosition())));
    }

    @Override
    public boolean hasTrait(TagKey<EntityType<?>> trait) {
        return getElement().hasTrait(trait) || super.hasTrait(trait);
    }

    @Override
    public boolean fireImmune() {
        return getElement() == Element.FIRE || super.fireImmune();
    }

    @Override
    public boolean isSensitiveToWater() {
        return getElement() == Element.FIRE;
    }

    // 拆成两层是为了 GameTest 能用恒真的 base 单独测外面这层
    public static SpawnPlacements.SpawnPredicate<ElementalWispEntity> spawnRules(SpawnPlacements.SpawnPredicate<ElementalWispEntity> base) {
        return ECEntities.notInBiomes(MobSpawnRules.capped(base, ECWildMobs.Config::wispNearbyRadius, ECWildMobs.Config::wispMaxNearby),
                Biomes.MUSHROOM_FIELDS, Biomes.DEEP_DARK);
    }

    public static boolean checkWispSpawnRules(EntityType<ElementalWispEntity> type, ServerLevelAccessor level, MobSpawnType reason,
                                              BlockPos pos, RandomSource random) {
        return placeAllowed(level, pos) && Monster.checkMonsterSpawnRules(type, level, reason, pos, random);
    }

    public static boolean placeAllowed(LevelReader level, BlockPos pos) {
        return pos.getY() <= ECWildMobs.Config.wispMaxY() && !level.canSeeSky(pos);
    }

    @Nullable
    @Override
    @SuppressWarnings("deprecation")
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData spawnData, @Nullable CompoundTag dataTag) {
        setElement(Element.forBiome(level.getBiome(blockPosition())));
        return super.finalizeSpawn(level, difficulty, reason, spawnData, dataTag);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString(TAG_ELEMENT, getElement().id());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(TAG_ELEMENT, Tag.TAG_STRING)) {
            Element element = Element.byId(tag.getString(TAG_ELEMENT));
            if (element != null) {
                setElement(element);
            }
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new WispAttackGoal(this));
        goalSelector.addGoal(6, new WaterAvoidingRandomFlyingGoal(this, 1.0D));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, null));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (random.nextInt(3) == 0) {
                Vector3f rgb = getElement().rgb();
                level().addParticle(new DustParticleOptions(rgb, 0.8F), getRandomX(0.4D), getY() + 0.2D + random.nextDouble() * 0.4D,
                        getRandomZ(0.4D), 0D, -0.02D, 0D);
            }
        } else if (!elementKnown) {
            pickElementFromBiome();
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (!anims.handle(id, tickCount)) {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && target instanceof LivingEntity living) {
            applyElementHit(living, getElement(), living.position().subtract(position()), this);
        }
        return hit;
    }

    public static void applyElementHit(LivingEntity target, Element element, Vec3 push, @Nullable Entity source) {
        int seconds = ECWildMobs.Config.wispEffectSeconds();
        switch (element) {
            case FIRE -> {
                if (seconds > 0) {
                    target.setSecondsOnFire(seconds);
                }
            }
            case WATER -> {
                if (seconds > 0) {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, seconds * 20, 0), source);
                }
            }
            case EARTH -> {
                if (seconds > 0) {
                    target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, seconds * 20, 0), source);
                }
            }
            case AIR -> {
                double factor = 1D - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                if (factor > 0D) {
                    Vec3 flat = new Vec3(push.x, 0D, push.z);
                    Vec3 dir = flat.lengthSqr() < 1.0E-6D ? Vec3.ZERO : flat.normalize().scale(0.6D * factor);
                    target.push(dir.x, 0.45D * factor, dir.z);
                    target.hurtMarked = true;
                }
            }
        }
    }

    public WispBoltEntity fireBolt(LivingEntity target) {
        Element element = Element.byIndex(boltIndex++);
        WispBoltEntity bolt = new WispBoltEntity(level(), this, element);
        double dx = target.getX() - bolt.getX();
        double dy = target.getY(0.5D) - bolt.getY();
        double dz = target.getZ() - bolt.getZ();
        bolt.shoot(dx, dy, dz, WispBoltEntity.SPEED, 2F);
        level().addFreshEntity(bolt);
        anims.play(this, ANIM_CAST);
        playSound(ECWildMobs.WISP_BOLT_SHOOT.get(), 0.8F, 1F);
        return bolt;
    }

    public Element nextBoltElement() {
        return Element.byIndex(boltIndex);
    }

    private void tickBolt(LivingEntity target, boolean canSee) {
        if (!isElite()) {
            return;
        }
        if (boltCooldown > 0) {
            boltCooldown--;
            return;
        }
        if (canSee && isSkillTarget(target)) {
            fireBolt(target);
            boltCooldown = ECWildMobs.Config.wispBoltInterval();
        }
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return 2;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ECWildMobs.WISP_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECWildMobs.WISP_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECWildMobs.WISP_DEATH.get();
    }

    @Override
    protected float getSoundVolume() {
        return 0.6F;
    }

    public enum Phase { ORBIT, CHARGE, DASH, RECOVER }

    static final class WispAttackGoal extends Goal {

        private final ElementalWispEntity wisp;
        private Phase phase = Phase.ORBIT;
        private int timer;
        private int cooldown;
        private int repath;
        private float angle;
        private float spin = 1F;
        private Vec3 dashDir = Vec3.ZERO;

        WispAttackGoal(ElementalWispEntity wisp) {
            this.wisp = wisp;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = wisp.getTarget();
            return target != null && target.isAlive() && wisp.canAttack(target);
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity target = wisp.getTarget();
            return target != null && target.isAlive() && wisp.canAttack(target) && wisp.distanceToSqr(target) < 32D * 32D;
        }

        @Override
        public void start() {
            LivingEntity target = wisp.getTarget();
            phase = Phase.ORBIT;
            cooldown = 30 + wisp.getRandom().nextInt(30);
            spin = wisp.getRandom().nextBoolean() ? 1F : -1F;
            if (target != null) {
                angle = (float) Mth.atan2(wisp.getZ() - target.getZ(), wisp.getX() - target.getX());
            }
        }

        @Override
        public void stop() {
            phase = Phase.ORBIT;
            wisp.getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = wisp.getTarget();
            if (target == null) {
                return;
            }
            wisp.getLookControl().setLookAt(target, 30F, 30F);
            switch (phase) {
                case ORBIT -> orbit(target);
                case CHARGE -> {
                    wisp.getNavigation().stop();
                    wisp.setDeltaMovement(wisp.getDeltaMovement().scale(0.5D));
                    if (--timer <= 0) {
                        dashDir = target.getBoundingBox().getCenter().subtract(wisp.getBoundingBox().getCenter()).normalize();
                        phase = Phase.DASH;
                        timer = DASH_TICKS;
                        wisp.anims.play(wisp, ANIM_DASH);
                        wisp.playSound(ECWildMobs.WISP_DASH.get(), 0.8F, 1F);
                    }
                }
                case DASH -> {
                    wisp.setDeltaMovement(dashDir.scale(DASH_SPEED));
                    if (wisp.getBoundingBox().inflate(0.35D).intersects(target.getBoundingBox())) {
                        wisp.doHurtTarget(target);
                        recover(dashDir.scale(-0.45D).add(0D, 0.2D, 0D));
                    } else if (wisp.horizontalCollision || wisp.verticalCollision || --timer <= 0) {
                        recover(Vec3.ZERO);
                    }
                }
                case RECOVER -> {
                    if (--timer <= 0) {
                        phase = Phase.ORBIT;
                        cooldown = 40 + wisp.getRandom().nextInt(30);
                    }
                }
            }
        }

        private void orbit(LivingEntity target) {
            angle += 0.09F * spin;
            boolean canSee = wisp.getSensing().hasLineOfSight(target);
            double distSq = wisp.distanceToSqr(target);
            if (canSee && distSq < 144D) {
                double bob = Mth.sin(wisp.tickCount * 0.1F) * 0.4D;
                wisp.getMoveControl().setWantedPosition(target.getX() + Mth.cos(angle) * ORBIT_RADIUS,
                        target.getY() + target.getBbHeight() * 0.6D + 0.6D + bob, target.getZ() + Mth.sin(angle) * ORBIT_RADIUS, 1.0D);
            } else if (--repath <= 0) {
                repath = 10;
                wisp.getNavigation().moveTo(target, 1.0D);
            }
            wisp.tickBolt(target, canSee);
            if (--cooldown <= 0 && canSee && distSq < 100D) {
                phase = Phase.CHARGE;
                timer = CHARGE_TICKS;
                wisp.getNavigation().stop();
                wisp.anims.play(wisp, ANIM_CHARGE);
                wisp.playSound(ECWildMobs.WISP_CHARGE.get(), 0.7F, 1F);
            }
        }

        private void recover(Vec3 bounce) {
            wisp.setDeltaMovement(bounce);
            phase = Phase.RECOVER;
            timer = 15;
        }
    }

    @Nullable
    public Phase attackPhase() {
        return goalSelector.getAvailableGoals().stream().map(wrapped -> wrapped.getGoal())
                .filter(goal -> goal instanceof WispAttackGoal).map(goal -> ((WispAttackGoal) goal).phase).findFirst().orElse(null);
    }

    public static Element elementAt(Level level, BlockPos pos) {
        return Element.forBiome(level.getBiome(pos));
    }

    public static Element elementOf(Level level, ResourceKey<Biome> biome) {
        return Element.forBiome(level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME).getHolderOrThrow(biome));
    }
}
