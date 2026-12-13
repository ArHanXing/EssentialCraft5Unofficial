package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.gun.RayHitGate;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECEffects;
import com.flameforge.essentialcraft5.registry.ECHoloWeapons;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Explosion;

// 原作构造器没存攻击者，射手站在 3 格内也被减半，这里一律跳过攻击者；原作写死跳过全息投影，改成 divider_immune 标签
// 玩家射出的场先对每个目标打一下 0 伤害的 divider（攻击者 = 射手），放行才生效，PvP、领地、混合端都按射手问得到
// 探测前后的无敌帧计时要原样放回：bypasses_cooldown 会把它设成 20，不放回的话接下来 10 刻里打它不推不闪
// 首领模式只走 addEffect，免疫状态效果的首领照它的设计不吃；不用 forceAddEffect，它绕过免疫，也不发 MobEffectEvent.Added
public class DividerFieldEntity extends Entity {

    public static final double RADIUS = 3D;
    public static final double QUERY = 3.5D;
    public static final int SOUND_INTERVAL = 10;
    public static final int WEAKEN_TICKS = 200;
    public static final int WEAKEN_AMPLIFIER = 4;
    public static final int BLIND_TICKS = 100;
    public static final int BLIND_AMPLIFIER = 0;

    public static final byte EVENT_OPEN = 90;

    private int delay = 40;
    @Nullable
    private LivingEntity attacker;
    private boolean expectsAttacker;
    private Predicate<? super LivingEntity> affects = living -> false;
    private Predicate<? super LivingEntity> bossMode = living -> false;
    private int bossModeTicks;
    private boolean gated;
    private boolean armed;
    private boolean fired;
    private boolean openedClient;
    private boolean showroomHold;

    public DividerFieldEntity(EntityType<? extends DividerFieldEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    @Nullable
    public static DividerFieldEntity spawn(ServerLevel level, Vec3 pos, int delayTicks, @Nullable LivingEntity attacker,
                                           Predicate<? super LivingEntity> affects, boolean gated) {
        return spawn(level, pos, delayTicks, attacker, affects, gated, living -> false, 0);
    }

    @Nullable
    public static DividerFieldEntity spawn(ServerLevel level, Vec3 pos, int delayTicks, @Nullable LivingEntity attacker,
                                           Predicate<? super LivingEntity> affects, boolean gated,
                                           Predicate<? super LivingEntity> bossMode, int bossModeTicks) {
        Objects.requireNonNull(affects, "affects");
        Objects.requireNonNull(bossMode, "bossMode");
        DividerFieldEntity field = new DividerFieldEntity(ECHoloWeapons.DIVIDER_FIELD.get(), level);
        field.moveTo(pos.x, pos.y, pos.z, 0F, 0F);
        field.delay = Math.max(1, delayTicks);
        field.attacker = attacker;
        field.expectsAttacker = attacker != null;
        field.affects = affects;
        field.bossMode = bossMode;
        field.bossModeTicks = Math.max(0, bossModeTicks);
        field.gated = gated;
        field.armed = true;
        return level.addFreshEntity(field) ? field : null;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        if (isRemoved()) {
            return;
        }
        if (!armed) {
            discard();
            return;
        }
        if (showroomHold) {
            return;
        }
        if (tickCount % SOUND_INTERVAL == 0) {
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.CREEPER_PRIMED, soundSource(), 1F, 0.5F);
        }
        if (tickCount >= delay) {
            detonate();
        }
    }

    public void detonate() {
        detonate(List.of());
    }

    // GameTest 里的真玩家不在世界的实体列表里，查不出来
    public void detonate(Collection<? extends LivingEntity> extra) {
        if (fired || !(level() instanceof ServerLevel level)) {
            return;
        }
        fired = true;
        try {
            if (!armed || (expectsAttacker && !attackerPresent(level))) {
                return;
            }
            level.broadcastEntityEvent(this, EVENT_OPEN);
            for (LivingEntity target : targets(level, extra)) {
                // 先定好是减半还是首领模式，探测之后不再重判
                boolean halve = affects.test(target);
                if (gated && !probe(level, target)) {
                    continue;
                }
                if (!target.isAlive()) {
                    continue;
                }
                if (halve) {
                    apply(target);
                } else {
                    applyBossMode(target);
                }
            }
        } finally {
            discard();
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_OPEN) {
            openedClient = true;
            return;
        }
        super.handleEntityEvent(id);
    }

    public boolean openedOnClient() {
        return openedClient;
    }

    private boolean probe(ServerLevel level, LivingEntity target) {
        int invulnerable = target.invulnerableTime;
        RayHitGate.Watch watch = HoloStrikeEvents.strike(target, ECDamageTypes.divider(level, attacker), 0F);
        target.invulnerableTime = invulnerable;
        return watch.probePassed();
    }

    private void apply(LivingEntity target) {
        target.setHealth(target.getHealth() / 2F);
        addEffect(target, MobEffects.WEAKNESS, WEAKEN_TICKS, WEAKEN_AMPLIFIER);
        addEffect(target, MobEffects.MOVEMENT_SLOWDOWN, WEAKEN_TICKS, WEAKEN_AMPLIFIER);
        addEffect(target, MobEffects.DIG_SLOWDOWN, WEAKEN_TICKS, WEAKEN_AMPLIFIER);
        addEffect(target, MobEffects.BLINDNESS, BLIND_TICKS, BLIND_AMPLIFIER);
    }

    private void applyBossMode(LivingEntity target) {
        if (bossModeTicks <= 0 || !ECEffects.BISECTED.isBound()) {
            return;
        }
        target.addEffect(new MobEffectInstance(ECEffects.BISECTED, bossModeTicks, 0), attacker);
    }

    // 同原作 ambient = true、showParticles = true
    private void addEffect(LivingEntity target, Holder<MobEffect> effect, int ticks, int amplifier) {
        target.addEffect(new MobEffectInstance(effect, ticks, amplifier, true, true), attacker);
    }

    private List<LivingEntity> targets(ServerLevel level, Collection<? extends LivingEntity> extra) {
        AABB box = new AABB(position(), position()).inflate(QUERY);
        List<LivingEntity> found = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, box, this::eligible));
        for (LivingEntity candidate : extra) {
            if (candidate.level() == level && !found.contains(candidate) && candidate.getBoundingBox().intersects(box) && eligible(candidate)) {
                found.add(candidate);
            }
        }
        return found;
    }

    private boolean eligible(LivingEntity living) {
        if (!living.isAlive() || living == attacker || living.isSpectator() || living.isInvulnerable()
                || living.getType().is(ECHoloWeapons.DIVIDER_IMMUNE)) {
            return false;
        }
        if (living instanceof Player player && player.isCreative()) {
            return false;
        }
        return living.distanceTo(this) <= RADIUS && (affects.test(living) || inBossMode(living));
    }

    private boolean inBossMode(LivingEntity living) {
        return bossModeTicks > 0 && bossMode.test(living);
    }

    private boolean attackerPresent(ServerLevel level) {
        LivingEntity source = attacker;
        return source != null && !source.isRemoved() && source.isAlive() && source.level() == level;
    }

    private SoundSource soundSource() {
        return attacker instanceof Player ? SoundSource.PLAYERS : SoundSource.HOSTILE;
    }

    public int delayTicks() {
        return delay;
    }

    public int bossModeTicks() {
        return bossModeTicks;
    }

    public boolean gated() {
        return gated;
    }

    @Nullable
    public LivingEntity attacker() {
        return attacker;
    }

    public void setShowroomHold(boolean hold) {
        this.showroomHold = hold;
    }

    // 球体半径 3，视锥剔除按整个球算
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(RADIUS);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public boolean shouldBeSaved() {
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
    public boolean isPushedByFluid(FluidType type) {
        return false;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }
}
