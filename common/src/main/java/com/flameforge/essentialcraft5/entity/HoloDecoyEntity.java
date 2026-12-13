package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.registry.ECHoloDecoy;
import com.flameforge.essentialcraft5.registry.ECHologram;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

// 首领的上当窗口按首领记、几个人的诱饵共用：各算各的话，同队几个人错开投放就能接力一直骗着
// 靠记忆找目标的怪（猪灵、监守者这类）照原版行为树的口径先发一次 LivingChangeTargetEvent，没被拦才改记忆
public class HoloDecoyEntity extends LivingEntity {

    public static final double MAX_HEALTH = 20D;
    public static final int SCAN_INTERVAL = 10;
    public static final int FLOOR_SEARCH = 4;

    private static final EntityDataAccessor<Optional<UUID>> DATA_OWNER =
            SynchedEntityData.defineId(HoloDecoyEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    // 各个世界的怪换目标时都来查，诱饵在自己的世界里登记和摘掉
    private static final Map<UUID, WeakReference<HoloDecoyEntity>> ACTIVE = new ConcurrentHashMap<>();
    // gameTime 各维度共用；首领没了键自己回收，关服时清空
    private static final Map<Mob, Long> BOSS_WINDOW = Collections.synchronizedMap(new WeakHashMap<>());

    // 诱饵不存盘，所以不用存 UUID 再找人
    @Nullable
    private Player owner;
    private int lifetime = ECHoloDecoy.Config.DEFAULTS.lifetimeTicks();
    private int radius = ECHoloDecoy.Config.DEFAULTS.radius();
    private int bossTicks = ECHoloDecoy.Config.DEFAULTS.bossTicks();
    private int bossPeriod = Math.max(ECHoloDecoy.Config.DEFAULTS.cooldownTicks(), ECHoloDecoy.Config.DEFAULTS.bossTicks());
    private final Map<UUID, BossLure> bosses = new HashMap<>();
    private boolean active;

    private static final class BossLure {
        final WeakReference<Mob> boss;
        @Nullable
        final WeakReference<LivingEntity> original;
        boolean released;

        BossLure(Mob boss, @Nullable LivingEntity original) {
            this.boss = new WeakReference<>(boss);
            this.original = original == null ? null : new WeakReference<>(original);
        }
    }

    public HoloDecoyEntity(EntityType<? extends HoloDecoyEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return LivingEntity.createLivingAttributes()
                .add(Attributes.MAX_HEALTH, MAX_HEALTH)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_OWNER, Optional.empty());
    }

    // 两端都能算：客户端据此决定要不要挥手
    @Nullable
    public static Vec3 findSpot(Level level, Player player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = eye.add(look.scale(range));
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 point;
        if (hit.getType() == HitResult.Type.BLOCK) {
            point = hit.getDirection() == Direction.UP ? hit.getLocation() : hit.getLocation().subtract(look.scale(0.4D));
        } else {
            point = end;
        }
        BlockPos start = BlockPos.containing(point.x, point.y + 0.01D, point.z);
        for (int dy = 0; dy <= FLOOR_SEARCH; dy++) {
            BlockPos feet = start.below(dy);
            if (!level.isLoaded(feet)) {
                return null;
            }
            VoxelShape here = level.getBlockState(feet).getCollisionShape(level, feet);
            double top;
            if (!here.isEmpty()) {
                // 比准星那一点高出半格以上说明是墙，不往里塞
                top = feet.getY() + here.max(Direction.Axis.Y);
                if (top > point.y + 0.6D) {
                    return null;
                }
            } else {
                BlockPos below = feet.below();
                BlockState belowState = level.getBlockState(below);
                VoxelShape floor = belowState.getCollisionShape(level, below);
                if (floor.isEmpty()) {
                    continue;
                }
                top = below.getY() + floor.max(Direction.Axis.Y);
            }
            Vec3 spot = new Vec3(point.x, top, point.z);
            AABB box = ECHoloDecoy.HOLO_DECOY.get().getDimensions().makeBoundingBox(spot);
            if (!level.getWorldBorder().isWithinBounds(box) || !level.noCollision(box)) {
                return null;
            }
            return spot;
        }
        return null;
    }

    // 生成后还没开始骗怪，调用方付完钱再调 activate()
    @Nullable
    public static HoloDecoyEntity spawn(ServerLevel level, Player owner, Vec3 at, ECHoloDecoy.Config.Values config) {
        HoloDecoyEntity decoy = ECHoloDecoy.HOLO_DECOY.get().create(level);
        if (decoy == null) {
            return null;
        }
        decoy.moveTo(at.x, at.y, at.z, owner.getYRot(), 0F);
        decoy.setYHeadRot(owner.getYRot());
        decoy.yBodyRot = owner.getYRot();
        decoy.owner = owner;
        decoy.entityData.set(DATA_OWNER, Optional.of(owner.getUUID()));
        decoy.lifetime = config.lifetimeTicks();
        decoy.radius = config.radius();
        decoy.bossTicks = config.bossTicks();
        decoy.bossPeriod = Math.max(config.cooldownTicks(), config.bossTicks());
        return level.addFreshEntity(decoy) && !decoy.isRemoved() ? decoy : null;
    }

    public void activate() {
        if (level().isClientSide || owner == null || active) {
            return;
        }
        active = true;
        WeakReference<HoloDecoyEntity> previousRef = ACTIVE.put(owner.getUUID(), new WeakReference<>(this));
        HoloDecoyEntity previous = previousRef == null ? null : previousRef.get();
        if (previous != null && previous != this && !previous.isRemoved()) {
            previous.vanish();
        }
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1D, getZ(), 12, 0.3D, 0.6D, 0.3D, 0.02D);
        }
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.6F, 1.6F);
        lure();
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        if (!active || ownerGone() || tickCount >= lifetime) {
            vanish();
            return;
        }
        releaseExpiredBosses();
        if (tickCount % SCAN_INTERVAL == 0) {
            lure();
        }
    }

    private boolean ownerGone() {
        Player p = owner;
        return p == null || p.isRemoved() || !p.isAlive() || p.level() != level();
    }

    public void vanish() {
        if (isRemoved()) {
            return;
        }
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1D, getZ(), 6, 0.25D, 0.5D, 0.25D, 0.01D);
        }
        discard();
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (owner != null) {
            UUID id = owner.getUUID();
            WeakReference<HoloDecoyEntity> ref = ACTIVE.get(id);
            if (ref != null && (ref.get() == this || ref.get() == null)) {
                ACTIVE.remove(id, ref);
            }
        }
    }

    public void lure() {
        if (!active || !isAlive() || level().isClientSide) {
            return;
        }
        double r = radius;
        AABB box = getBoundingBox().inflate(r);
        List<Mob> mobs = level().getEntitiesOfClass(Mob.class, box, mob -> mob instanceof Enemy && mob.isAlive() && distanceToSqr(mob) <= r * r);
        for (Mob mob : mobs) {
            LivingEntity target = currentTarget(mob);
            if (target == this || !(target instanceof Player player) || !protects(player) || !mayLure(mob, player)) {
                continue;
            }
            retarget(mob, this);
        }
    }

    public boolean protects(Player player) {
        Player p = owner;
        if (p == null) {
            return false;
        }
        return player == p || player.getUUID().equals(p.getUUID()) || p.isAlliedTo(player);
    }

    // 有副作用：Boss 为真时会开窗口，并在本诱饵这里记下原来盯着的人
    public boolean mayLure(Mob mob, @Nullable LivingEntity original) {
        if (mob.getType().is(ECHoloDecoy.DECOY_IMMUNE) || ECEntityRules.isSpared(mob)) {
            return false;
        }
        if (!isBoss(mob)) {
            return true;
        }
        if (bossTicks <= 0) {
            return false;
        }
        long now = level().getGameTime();
        Long start = BOSS_WINDOW.get(mob);
        if (start == null || now - start >= bossPeriod || now < start) {
            BOSS_WINDOW.put(mob, now);
        } else if (now - start >= bossTicks) {
            return false;
        }
        BossLure lure = bosses.get(mob.getUUID());
        if (lure == null || lure.released) {
            bosses.put(mob.getUUID(), new BossLure(mob, original));
        }
        return true;
    }

    private void releaseExpiredBosses() {
        if (bosses.isEmpty()) {
            return;
        }
        long now = level().getGameTime();
        // 先标记、收集，循环外再换目标：换目标会发 LivingChangeTargetEvent，监听里会回头查窗口和这张表
        List<BossLure> expired = null;
        for (Iterator<BossLure> it = bosses.values().iterator(); it.hasNext(); ) {
            BossLure lure = it.next();
            if (lure.released) {
                continue;
            }
            Mob boss = lure.boss.get();
            if (boss == null || boss.isRemoved()) {
                it.remove();
                continue;
            }
            Long start = BOSS_WINDOW.get(boss);
            if (start != null && now >= start && now - start < bossTicks) {
                continue;
            }
            lure.released = true;
            if (expired == null) {
                expired = new ArrayList<>();
            }
            expired.add(lure);
        }
        if (expired == null) {
            return;
        }
        for (BossLure lure : expired) {
            Mob boss = lure.boss.get();
            if (boss != null && !boss.isRemoved() && currentTarget(boss) == this) {
                LivingEntity original = lure.original == null ? null : lure.original.get();
                boolean valid = original != null && original.isAlive() && !original.isRemoved() && original.level() == boss.level();
                retarget(boss, valid ? original : null);
            }
        }
    }

    public static boolean isBoss(Entity entity) {
        return entity.getType().is(Tags.EntityTypes.BOSSES);
    }

    @Nullable
    public static LivingEntity currentTarget(Mob mob) {
        Brain<?> brain = mob.getBrain();
        if (brain.checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) {
            Optional<LivingEntity> memory = brain.getMemory(MemoryModuleType.ATTACK_TARGET);
            if (memory.isPresent()) {
                return memory.get();
            }
        }
        return mob.getTarget();
    }

    public static void retarget(Mob mob, @Nullable LivingEntity target) {
        Brain<?> brain = mob.getBrain();
        if (brain.checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) {
            if (target == null) {
                brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
                return;
            }
            LivingChangeTargetEvent event = CommonHooks.onLivingChangeTarget(mob, target, LivingChangeTargetEvent.LivingTargetType.BEHAVIOR_TARGET);
            if (!event.isCanceled() && event.getNewAboutToBeSetTarget() != null) {
                brain.setMemory(MemoryModuleType.ATTACK_TARGET, event.getNewAboutToBeSetTarget());
            }
            return;
        }
        mob.setTarget(target);
    }

    // LivingChangeTargetEvent 每刻都发很多次，没有诱饵时第一行就返回
    public static boolean noneActive() {
        return ACTIVE.isEmpty();
    }

    @Nullable
    public static HoloDecoyEntity lureFor(Mob mob, Player target) {
        if (ACTIVE.isEmpty() || !(mob instanceof Enemy)) {
            return null;
        }
        List<Map.Entry<UUID, WeakReference<HoloDecoyEntity>>> stale = null;
        HoloDecoyEntity found = null;
        for (Map.Entry<UUID, WeakReference<HoloDecoyEntity>> entry : ACTIVE.entrySet()) {
            HoloDecoyEntity decoy = entry.getValue().get();
            if (decoy == null || decoy.isRemoved()) {
                if (stale == null) {
                    stale = new ArrayList<>();
                }
                stale.add(Map.entry(entry.getKey(), entry.getValue()));
                continue;
            }
            if (found != null || !decoy.active || !decoy.isAlive() || decoy.level() != mob.level()) {
                continue;
            }
            double r = decoy.radius;
            if (decoy.distanceToSqr(mob) <= r * r && decoy.protects(target) && decoy.mayLure(mob, target)) {
                found = decoy;
            }
        }
        if (stale != null) {
            // 只摘看到的那一条：主人这时可能已经登记了新的诱饵
            stale.forEach(entry -> ACTIVE.remove(entry.getKey(), entry.getValue()));
        }
        return found;
    }

    @Nullable
    public static HoloDecoyEntity of(Player player) {
        WeakReference<HoloDecoyEntity> ref = ACTIVE.get(player.getUUID());
        HoloDecoyEntity decoy = ref == null ? null : ref.get();
        return decoy == null || decoy.isRemoved() ? null : decoy;
    }

    public static void dismiss(Player player) {
        HoloDecoyEntity decoy = of(player);
        if (decoy != null) {
            decoy.vanish();
        }
    }

    // 单人游戏换存档时不带进下一个世界
    public static void clearAll() {
        ACTIVE.clear();
        BOSS_WINDOW.clear();
    }

    @Nullable
    public UUID ownerId() {
        return entityData.get(DATA_OWNER).orElse(null);
    }

    @Nullable
    public Player owner() {
        return owner;
    }

    public int lifetime() {
        return lifetime;
    }

    public boolean isActive() {
        return active;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    // 横扫、范围武器不误伤自己的分身
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (super.isInvulnerableTo(source)) {
            return true;
        }
        return source.getEntity() instanceof Player player && !level().isClientSide && protects(player);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return false;
    }

    @Override
    public boolean isAffectedByPotions() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity entity) {
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {
    }

    @Override
    protected void createWitherRose(@Nullable LivingEntity killer) {
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    protected @Nullable SoundEvent getHurtSound(DamageSource source) {
        return ECHologram.SOUND_DAMAGE_MELEE.get();
    }

    @Override
    protected @Nullable SoundEvent getDeathSound() {
        return ECHologram.SOUND_SHUTDOWN.get();
    }

    @Override
    protected float getSoundVolume() {
        return 0.5F;
    }

    private static final NonNullList<ItemStack> NO_ARMOR = NonNullList.withSize(4, ItemStack.EMPTY);

    @Override
    public Iterable<ItemStack> getArmorSlots() {
        return NO_ARMOR;
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
    }

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }
}
