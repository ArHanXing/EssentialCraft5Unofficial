package com.flameforge.essentialcraft5.entity.mob;

import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECMobFramework;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import com.flameforge.essentialcraft5.util.SpawnOrigin.Origin;
import com.flameforge.essentialcraft5.data.ECModifierIds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.ToDoubleFunction;

// 精英名字走 getTypeName，不调 setCustomName：自定义名会让 isSpared 判真，怪就永不消失。
// 本模组代码自己放出来的怪先 SpawnOrigin.set 或走 EventHooks.onFinalizeSpawn，公平击杀和精英几率都按来源判。
public abstract class ECMonster extends Monster {

    // 存盘值，以后要别的固定变体往后排
    public static final String TAG_VARIANT = "variant";
    public static final byte VARIANT_NORMAL = 0;
    public static final byte VARIANT_ELITE = 1;
    /** 精英的体型倍数。不做成配置：碰撞箱两边各算各的，改了配置没同步到的客户端会和服务端对不上 */
    public static final float ELITE_SCALE = 1.15F;

    // id 不能变：读档时按它摘掉再挂，才不会叠两层；旧档的 UUID 由 ECModifierIds.LEGACY 改名成这几个，不能另起
    public static final ResourceLocation ELITE_HEALTH_ID = ECModifierIds.ELITE_HEALTH;
    public static final ResourceLocation ELITE_ATTACK_ID = ECModifierIds.ELITE_ATTACK;
    public static final ResourceLocation ELITE_ARMOR_ID = ECModifierIds.ELITE_ARMOR;
    public static final ResourceLocation ELITE_KNOCKBACK_ID = ECModifierIds.ELITE_KNOCKBACK;

    private static final EntityDataAccessor<Byte> DATA_VARIANT = SynchedEntityData.defineId(ECMonster.class, EntityDataSerializers.BYTE);

    private static final List<ToDoubleFunction<Mob>> ELITE_CHANCE_MULTIPLIERS = new CopyOnWriteArrayList<>();

    protected ECMonster(EntityType<? extends ECMonster> type, Level level) {
        super(type, level);
        setCanPickUpLoot(false);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_VARIANT, VARIANT_NORMAL);
    }

    public static boolean isElite(@Nullable Entity entity) {
        return entity instanceof ECMonster monster && monster.isElite();
    }

    public boolean isElite() {
        return entityData.get(DATA_VARIANT) == VARIANT_ELITE;
    }

    public byte getVariant() {
        return entityData.get(DATA_VARIANT);
    }

    public boolean hasEliteVariant() {
        return !getType().is(Tags.EntityTypes.BOSSES);
    }

    public void setElite(boolean elite) {
        if (elite && !hasEliteVariant()) {
            return;
        }
        applyVariant(elite ? VARIANT_ELITE : VARIANT_NORMAL);
    }

    private void applyVariant(byte variant) {
        boolean elite = variant == VARIANT_ELITE;
        float oldMax = getMaxHealth();
        boolean full = getHealth() >= oldMax;
        entityData.set(DATA_VARIANT, variant);
        boolean added = applyEliteModifiers(elite);
        if (elite && added && full) {
            setHealth(getMaxHealth());
        } else if (getHealth() > getMaxHealth()) {
            setHealth(getMaxHealth());
        }
    }

    // 读档时存档里已经带着这几个修饰符，先摘再挂才不会叠两层
    private boolean applyEliteModifiers(boolean elite) {
        boolean hadHealth = hasModifier(Attributes.MAX_HEALTH, ELITE_HEALTH_ID);
        modifier(Attributes.MAX_HEALTH, ELITE_HEALTH_ID, elite, ECMobFramework.Config.eliteHealth() - 1D, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        modifier(Attributes.ATTACK_DAMAGE, ELITE_ATTACK_ID, elite, ECMobFramework.Config.eliteAttack() - 1D, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        modifier(Attributes.ARMOR, ELITE_ARMOR_ID, elite, ECMobFramework.Config.eliteArmor(), AttributeModifier.Operation.ADD_VALUE);
        modifier(Attributes.KNOCKBACK_RESISTANCE, ELITE_KNOCKBACK_ID, elite, ECMobFramework.Config.eliteKnockback(), AttributeModifier.Operation.ADD_VALUE);
        return elite && !hadHealth;
    }

    private boolean hasModifier(Holder<Attribute> attribute, ResourceLocation id) {
        AttributeInstance instance = getAttribute(attribute);
        return instance != null && instance.getModifier(id) != null;
    }

    private void modifier(Holder<Attribute> attribute, ResourceLocation id, boolean present, double amount, AttributeModifier.Operation operation) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance == null) {
            return;
        }
        instance.removeModifier(id);
        if (present && amount != 0D) {
            instance.addPermanentModifier(new AttributeModifier(id, amount, operation));
        }
    }

    // 在模组构造期或 FMLCommonSetup 里登记
    public static void addEliteChanceMultiplier(ToDoubleFunction<Mob> multiplier) {
        ELITE_CHANCE_MULTIPLIERS.add(multiplier);
    }

    public static void removeEliteChanceMultiplier(ToDoubleFunction<Mob> multiplier) {
        ELITE_CHANCE_MULTIPLIERS.remove(multiplier);
    }

    public double eliteChance() {
        double chance = ECMobFramework.Config.eliteChance(ECHoanna.isHoanna(level()));
        for (ToDoubleFunction<Mob> multiplier : ELITE_CHANCE_MULTIPLIERS) {
            chance *= multiplier.applyAsDouble(this);
        }
        return Math.max(0D, Math.min(1D, chance));
    }

    protected boolean rollElite(ServerLevelAccessor level, MobSpawnType reason) {
        if (!hasEliteVariant() || isElite()) {
            return false;
        }
        Origin origin = SpawnOrigin.of(this);
        if (origin == Origin.UNKNOWN) {
            origin = SpawnOrigin.classify(reason, false);
        }
        if (!rollsElite(origin)) {
            return false;
        }
        double chance = eliteChance();
        if (chance <= 0D || getRandom().nextDouble() >= chance) {
            return false;
        }
        if (!eliteFits(level)) {
            return false;
        }
        return elitesNearby(level) < ECMobFramework.Config.eliteMaxNearby();
    }

    // 自然刷怪按普通体型做碰撞检查，精英体型在 finalizeSpawn 里才变，那时不会再挪位置：
    // 两格高矿道里的矩阵游魂（1.9 → 2.185）当了精英，头就卡进天花板。放不下的就不当精英。
    public boolean eliteFits(CollisionGetter level) {
        EntityDimensions grown = getDimensions(getPose()).scale(ELITE_SCALE);
        return level.noCollision(this, grown.makeBoundingBox(position()));
    }

    public static boolean rollsElite(Origin origin) {
        return origin == Origin.NATURAL || origin == Origin.EVENT || origin == Origin.STRUCTURE || origin == Origin.NEST;
    }

    // 世界生成时的区域查不到实体，按 0 算
    public int elitesNearby(ServerLevelAccessor level) {
        int radius = ECMobFramework.Config.eliteRadius();
        double radiusSq = (double) radius * radius;
        AABB box = getBoundingBox().inflate(radius);
        return level.getEntitiesOfClass(ECMonster.class, box,
                other -> other != this && other.getType() == getType() && other.isElite() && other.isAlive() && other.distanceToSqr(this) <= radiusSq).size();
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData spawnData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
        if (rollElite(level, reason)) {
            setElite(true);
        }
        return data;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_VARIANT.equals(key)) {
            refreshDimensions();
        }
    }

    @Override
    public float getScale() {
        float scale = super.getScale();
        return isElite() ? scale * ELITE_SCALE : scale;
    }

    @Override
    protected Component getTypeName() {
        if (isElite()) {
            return Component.translatable(getType().getDescriptionId() + ".elite");
        }
        return super.getTypeName();
    }

    @Override
    protected int getBaseExperienceReward() {
        int base = super.getBaseExperienceReward();
        return isElite() ? base * ECMobFramework.Config.eliteXp() : base;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte(TAG_VARIANT, getVariant());
    }

    // 属性和生命父类已经读回来了：修饰符按 id 摘了再挂，不改生命
    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(TAG_VARIANT, Tag.TAG_ANY_NUMERIC)) {
            byte variant = tag.getByte(TAG_VARIANT);
            applyVariant(variant == VARIANT_ELITE && hasEliteVariant() ? VARIANT_ELITE : VARIANT_NORMAL);
        }
    }

    public boolean isSkillTarget(@Nullable LivingEntity target) {
        return isSkillTarget(this, target);
    }

    public static boolean isSkillTarget(Mob self, @Nullable LivingEntity target) {
        if (target == null || target == self || !target.isAlive() || target.isRemoved()) {
            return false;
        }
        if (target instanceof Player player) {
            return !player.isSpectator() && !player.isCreative();
        }
        if (target != self.getTarget()) {
            return false;
        }
        return !(target instanceof ArmorStand) && !(target instanceof AbstractVillager) && !(target instanceof Animal)
                && target.getType() != self.getType() && !ECEntityRules.isSpared(target);
    }

    public List<LivingEntity> skillTargets(AABB box) {
        return level().getEntitiesOfClass(LivingEntity.class, box, this::isSkillTarget);
    }

    public boolean hasTrait(TagKey<EntityType<?>> trait) {
        return getType().is(trait);
    }

    public float weaknessMultiplier(DamageSource source) {
        return MobWeakness.multiplier(this::hasTrait, source);
    }

    public float playerDamageShare() {
        return MobDamageShare.share(this);
    }

    public float playerDamage(UUID player) {
        return MobDamageShare.damageBy(this, player);
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        return false;
    }

    @Override
    public boolean canTrample(BlockState state, BlockPos pos, float fallDistance) {
        return false;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        GroundPathNavigation navigation = new GroundPathNavigation(this, level);
        navigation.setCanOpenDoors(false);
        return navigation;
    }

    @Nullable
    protected ServerLevel serverLevel() {
        return level() instanceof ServerLevel server ? server : null;
    }
}
