package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.registry.ECHologram;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.enchantment.ConditionalEffect;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.effects.EnchantmentValueEffect;
import net.minecraft.world.level.storage.loot.LootTable;

// 继承 Monster 不继承僵尸：原作的会叫增援、把村民变成僵尸村民、捡东西吞掉；移速写进属性，原作挂的速度 IV 会被牛奶清掉
// 攻击力封顶：拿模组武器的玩家，原作的克隆体能一下打出上百点。装备只做外观：原作拷了主手真物品，缴械、偷取效果能把它变成真东西
public class PlayerCloneEntity extends Monster {

    public static final int LIFETIME = 200;
    public static final double BASE_ATTACK = 3D;
    // 原作每刻挂速度 IV：0.23 × (1 + 0.2 × 4)
    public static final double MOVEMENT_SPEED = 0.23D * 1.8D;
    public static final double MAX_HEALTH = 2D;
    // 克隆体生成在参战者 6 格内，参战者离 Boss 不超过 24 格
    public static final double FOLLOW_RANGE = 32D;

    private static final EntityDataAccessor<Optional<UUID>> DATA_CLONED =
            SynchedEntityData.defineId(PlayerCloneEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    @SuppressWarnings("unchecked")
    private static final EntityDataAccessor<ItemStack>[] DATA_LOOK = new EntityDataAccessor[SLOTS.length];

    static {
        for (int i = 0; i < SLOTS.length; i++) {
            DATA_LOOK[i] = SynchedEntityData.defineId(PlayerCloneEntity.class, EntityDataSerializers.ITEM_STACK);
        }
    }

    @Nullable
    private HologramEntity boss;
    private boolean boundToBoss;
    private boolean showroomKeep;

    public PlayerCloneEntity(EntityType<? extends PlayerCloneEntity> type, Level level) {
        super(type, level);
        this.xpReward = 0;
        setCanPickUpLoot(false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, MAX_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, MOVEMENT_SPEED)
                .add(Attributes.ATTACK_DAMAGE, BASE_ATTACK)
                .add(Attributes.FOLLOW_RANGE, FOLLOW_RANGE);
    }

    @Nullable
    public static PlayerCloneEntity spawn(ServerLevel level, @Nullable HologramEntity boss, Player cloned, Vec3 at) {
        PlayerCloneEntity clone = ECHologram.PLAYER_CLONE.get().create(level);
        if (clone == null) {
            return null;
        }
        clone.moveTo(at.x, at.y, at.z, cloned.getYRot(), cloned.getXRot());
        clone.setYHeadRot(cloned.getYHeadRot());
        clone.copyLook(cloned);
        clone.boss = boss;
        clone.boundToBoss = boss != null;
        return level.addFreshEntity(clone) && !clone.isRemoved() ? clone : null;
    }

    public void copyLook(Player cloned) {
        for (int i = 0; i < SLOTS.length; i++) {
            ItemStack stack = cloned.getItemBySlot(SLOTS[i]);
            entityData.set(DATA_LOOK[i], stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
        }
        entityData.set(DATA_CLONED, Optional.of(cloned.getUUID()));
        AttributeInstance attack = getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack != null) {
            attack.setBaseValue(attackDamageFor(cloned.getMainHandItem(), ECHologram.Config.values().cloneMaxAttackDamage()));
        }
    }

    public static double attackDamageFor(ItemStack weapon, double cap) {
        double[] damage = {BASE_ATTACK};
        if (!weapon.isEmpty()) {
            weapon.getAttributeModifiers().forEach(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
                if (attribute.is(Attributes.ATTACK_DAMAGE) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                    damage[0] += modifier.amount();
                }
            });
            damage[0] += unconditionalEnchantDamage(weapon);
        }
        return cap > 0D ? Math.min(damage[0], cap) : damage[0];
    }

    // 只算不挑目标的伤害附魔（锋利这类），等同 1.20.1 按 MobType.UNDEFINED 取的加成；亡灵杀手、节肢杀手带目标条件，不算
    private static float unconditionalEnchantDamage(ItemStack weapon) {
        float bonus = 0F;
        RandomSource random = RandomSource.create(0L);
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : weapon.getEnchantments().entrySet()) {
            for (ConditionalEffect<EnchantmentValueEffect> effect : entry.getKey().value().getEffects(EnchantmentEffectComponents.DAMAGE)) {
                if (effect.requirements().isEmpty()) {
                    bonus = effect.effect().process(entry.getIntValue(), random, bonus);
                }
            }
        }
        return bonus;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_CLONED, Optional.empty());
        for (EntityDataAccessor<ItemStack> look : DATA_LOOK) {
            builder.define(look, ItemStack.EMPTY);
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1D, false));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1D));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, this::isTarget));
    }

    @Nullable
    public HologramEntity boss() {
        return boss;
    }

    public boolean isTarget(LivingEntity entity) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        HologramEntity owner = boss;
        return !boundToBoss || (owner != null && owner.isParticipant(player.getUUID()));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        clearFire();
        HologramEntity owner = boss;
        if (!showroomKeep && (tickCount >= LIFETIME || (boundToBoss && (owner == null || owner.isRemoved() || owner.isDeadOrDying())))) {
            discard();
        }
    }

    public void setShowroomKeep(boolean keep) {
        this.showroomKeep = keep;
    }

    @Nullable
    public UUID clonedPlayer() {
        return entityData.get(DATA_CLONED).orElse(null);
    }

    public ItemStack lookInSlot(EquipmentSlot slot) {
        for (int i = 0; i < SLOTS.length; i++) {
            if (SLOTS[i] == slot) {
                return entityData.get(DATA_LOOK[i]);
            }
        }
        return ItemStack.EMPTY;
    }

    // 服务端装备格一直是空的，不会被缴械、偷走、掉出来
    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        if (level().isClientSide) {
            return lookInSlot(slot);
        }
        return super.getItemBySlot(slot);
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
        if (level().isClientSide || stack.isEmpty()) {
            super.setItemSlot(slot, stack);
        }
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return BuiltInLootTables.EMPTY;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
    }

    @Override
    public boolean canTrample(BlockState state, BlockPos pos, float fallDistance) {
        return false;
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected @Nullable SoundEvent getHurtSound(DamageSource source) {
        return null;
    }

    @Override
    protected @Nullable SoundEvent getDeathSound() {
        return null;
    }

    @Override
    public boolean isPersistenceRequired() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceSquared) {
        return true;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }
}
