package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.data.LegacyPos;
import com.flameforge.essentialcraft5.entity.anim.MobAnimStates;
import com.flameforge.essentialcraft5.entity.mob.MRUGolemTrigger;
import com.flameforge.essentialcraft5.entity.mob.hoanna.HoannaScavengerEntity;
import com.flameforge.essentialcraft5.network.S2CBossWarningPacket;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesA;
import com.flameforge.essentialcraft5.registry.ECTownSentry;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

// 刷怪蛋、指令放的不守哪座城，来源不公平，不掉关键材料
// 死了记这座城打倒了，被指令删掉记放弃，和平难度散去改回还没醒；区块卸载只是存进区块，不改存档
// 属性注册时按默认值登记，生成时按当时的配置改基础值；炮台、镇压、横扫带到的人都只打名单里的参战者
public class TownSentryEntity extends ECBossMonster {

    public static final int ANIM_SWEEP = 0;
    public static final int ANIM_SUPPRESS = 1;
    public static final int SUPPRESS_COLOR = 0xFF5A24;
    public static final int ANIM_ALARM = 2;
    public static final double ESCAPE_RANGE = 32D;
    // 城里的塔有二十几格高，打的人可能站在塔上
    public static final double VERTICAL_REACH = 16D;
    public static final String SKILL_TURRET = "turret";
    public static final double TURRET_OFFSET = 2.5D;
    public static final int TURRET_RECALL_TICKS = 100;
    public static final int ALARM_BELLS = 3;
    public static final int ALARM_BELL_GAP = 8;
    private static final double SCAVENGER_MIN_RADIUS = 2D;
    private static final double SCAVENGER_MAX_RADIUS = 4D;

    public static final String MSG_ALARM = "message.essentialcraft5.town_sentry.alarm";

    private static final EntityDataAccessor<Boolean> DATA_CHARGING = SynchedEntityData.defineId(TownSentryEntity.class, EntityDataSerializers.BOOLEAN);

    private static final String TAG_TOWN_DIMENSION = "town_dimension";
    private static final String TAG_TOWN_CHUNK = "town_chunk";
    private static final String TAG_HOME = "guard_home";
    private static final String TAG_ALARM = "alarm_used";

    public final MobAnimStates anims = new MobAnimStates(3).channel(ANIM_SWEEP, 1).channel(ANIM_SUPPRESS, 1).channel(ANIM_ALARM, 1);

    @Nullable
    private TownGuardians.Town town;
    @Nullable
    private BlockPos home;
    private boolean alarmUsed;
    private int suppressCooldown;
    private boolean turretsDeployed;
    private int turretRespawnAt = -1;
    private int idleTicks;
    private int bellsLeft;
    private int nextBell;
    // 存档已经改回还没醒，移除时不能再记成放弃
    private boolean peacefulEnd;

    public TownSentryEntity(EntityType<? extends TownSentryEntity> type, Level level) {
        super(type, level, BossTier.MINI, BossEvent.BossBarColor.YELLOW);
        this.xpReward = ECTownSentry.Config.DEFAULTS.stats().xp();
    }

    public static AttributeSupplier.Builder createAttributes() {
        ECTownSentry.Config.Stats stats = ECTownSentry.Config.DEFAULTS.stats();
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, stats.maxHealth())
                .add(Attributes.ARMOR, stats.armor())
                .add(Attributes.ARMOR_TOUGHNESS, stats.toughness())
                .add(Attributes.ATTACK_DAMAGE, ECTownSentry.Config.DEFAULTS.attacks().sweepDamage())
                .add(Attributes.ATTACK_KNOCKBACK, 1D)
                .add(Attributes.MOVEMENT_SPEED, 0.2D)
                .add(Attributes.KNOCKBACK_RESISTANCE, stats.knockbackResistance())
                .add(Attributes.FOLLOW_RANGE, 32.0D)
                .add(Attributes.STEP_HEIGHT, 1.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_CHARGING, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new ReturnHomeGoal());
        goalSelector.addGoal(2, new SuppressGoal());
        goalSelector.addGoal(4, new MeleeAttackGoal(this, 1D, true));
        goalSelector.addGoal(6, new HomeStrollGoal());
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    private static ECTownSentry.Config.Values config() {
        return ECTownSentry.Config.values();
    }

    public void applyConfiguredStats() {
        ECTownSentry.Config.Stats stats = config().stats();
        setBase(Attributes.MAX_HEALTH, stats.maxHealth());
        setBase(Attributes.ARMOR, stats.armor());
        setBase(Attributes.ARMOR_TOUGHNESS, stats.toughness());
        setBase(Attributes.KNOCKBACK_RESISTANCE, stats.knockbackResistance());
        setBase(Attributes.ATTACK_DAMAGE, config().attacks().sweepDamage());
        xpReward = stats.xp();
        setHealth(getMaxHealth());
    }

    private void setBase(Holder<Attribute> attribute, double value) {
        var instance = getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    @Override
    public BossDamageBudget.Limits bossLimits() {
        return BossDamageBudget.Limits.of(config().stats().perHitCap(), 0D);
    }

    @Override
    public BossRoster.Settings rosterSettings() {
        return BossRoster.Settings.guardian(ESCAPE_RANGE);
    }

    @Override
    public boolean beyondEscape(ServerPlayer player, Vec3 center, double range) {
        return !near(player.position(), center, range);
    }

    public static boolean near(Vec3 pos, Vec3 center, double range) {
        double dx = pos.x - center.x;
        double dz = pos.z - center.z;
        return dx * dx + dz * dz <= range * range && Math.abs(pos.y - center.y) <= VERTICAL_REACH;
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData spawnData) {
        applyConfiguredStats();
        return super.finalizeSpawn(level, difficulty, reason, spawnData);
    }

    // xpReward 不存盘，读档后只剩构造器写的默认值，所以打倒时再按配置算
    @Override
    protected int getBaseExperienceReward() {
        return config().stats().xp();
    }

    public void guardTown(TownGuardians.Town town) {
        this.town = town;
        this.home = blockPosition();
    }

    @Nullable
    public TownGuardians.Town town() {
        return town;
    }

    @Nullable
    public BlockPos home() {
        return home;
    }

    public boolean outsideLeash(double slack) {
        return home != null && !near(position(), Vec3.atBottomCenterOf(home), config().stats().leashRange() + slack);
    }

    private void markTown(TownGuardians.State state) {
        if (town != null && level() instanceof ServerLevel server) {
            TownGuardians.get(server.getServer()).set(town, state);
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        tickCombat();
    }

    public void tickCombat() {
        if (home == null) {
            home = blockPosition();
        }
        if (suppressCooldown > 0) {
            suppressCooldown--;
        }
        tickBells();
        tickTurrets();
        checkAlarm();
    }

    public boolean isCharging() {
        return entityData.get(DATA_CHARGING);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (anims.handle(id, tickCount)) {
            return;
        }
        super.handleEntityEvent(id);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        super.setTarget(target);
        if (target instanceof ServerPlayer player && !level().isClientSide) {
            bossRoster().add(player);
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        anims.play(this, ANIM_SWEEP);
        boolean hit = super.doHurtTarget(target);
        sweep(target);
        playSound(ECTownSentry.SOUND_SWEEP.get(), 1.2F, 0.9F + random.nextFloat() * 0.2F);
        if (level() instanceof ServerLevel server) {
            Vec3 at = position().add(target.position().subtract(position()).normalize().scale(1.5D));
            server.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, getY() + getBbHeight() * 0.45D, at.z, 1, 0D, 0D, 0D, 0D);
        }
        return hit;
    }

    public int sweep(Entity main) {
        double damage = config().attacks().sweepDamage();
        int hits = 0;
        if (damage <= 0D) {
            return 0;
        }
        for (ServerPlayer other : sweepTargets(main)) {
            if (other != main && other.hurt(damageSources().mobAttack(this), (float) damage)) {
                hits++;
            }
        }
        return hits;
    }

    public List<ServerPlayer> sweepTargets(Entity main) {
        ECTownSentry.Config.Attacks attacks = config().attacks();
        double reach = attacks.sweepRange() + getBbWidth() * 0.5D;
        double dirX = main.getX() - getX();
        double dirZ = main.getZ() - getZ();
        double length = Math.sqrt(dirX * dirX + dirZ * dirZ);
        if (length < 1.0E-4D) {
            Vec3 look = Vec3.directionFromRotation(0F, getYRot());
            dirX = look.x;
            dirZ = look.z;
            length = Math.sqrt(dirX * dirX + dirZ * dirZ);
        }
        double cosHalf = Math.cos(Math.toRadians(Mth.clamp(attacks.sweepAngle(), 0D, 360D) * 0.5D));
        AABB box = new AABB(getX() - reach, getY() - 1D, getZ() - reach, getX() + reach, getY() + 3D, getZ() + reach);
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer player : rosterTargets(box)) {
            double dx = player.getX() - getX();
            double dz = player.getZ() - getZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance > reach) {
                continue;
            }
            if (distance > 1.0E-4D && (dx * dirX + dz * dirZ) / (distance * length) < cosHalf - 1.0E-6D) {
                continue;
            }
            out.add(player);
        }
        return out;
    }

    public List<ServerPlayer> rosterTargets(AABB box) {
        List<ServerPlayer> out = new ArrayList<>();
        if (!(level() instanceof ServerLevel server)) {
            return out;
        }
        for (UUID id : List.copyOf(bossRoster().participants())) {
            ServerPlayer player = ECProtection.onlinePlayer(server.getServer(), id);
            if (player != null && isSkillTarget(player) && player.getBoundingBox().intersects(box)) {
                out.add(player);
            }
        }
        return out;
    }

    public void tickTurrets() {
        ECTownSentry.Config.Turrets cfg = config().turrets();
        if (cfg.count() <= 0) {
            if (turretsDeployed || standingTurrets() > 0) {
                recallTurrets();
            }
            return;
        }
        if (bossRoster().online().isEmpty()) {
            if (++idleTicks >= TURRET_RECALL_TICKS) {
                recallTurrets();
            }
            return;
        }
        idleTicks = 0;
        if (!turretsDeployed) {
            turretsDeployed = true;
            turretRespawnAt = -1;
            for (int i = standingTurrets(); i < cfg.count(); i++) {
                deployTurret();
            }
            return;
        }
        if (standingTurrets() >= cfg.count()) {
            turretRespawnAt = -1;
            return;
        }
        if (turretRespawnAt < 0) {
            turretRespawnAt = tickCount + cfg.respawnTicks();
        } else if (tickCount - turretRespawnAt >= 0) {
            turretRespawnAt = -1;
            deployTurret();
        }
    }

    public void recallTurrets() {
        for (Entity turret : skills().alive(SKILL_TURRET)) {
            turret.discard();
        }
        skills().count(SKILL_TURRET);
        turretsDeployed = false;
        turretRespawnAt = -1;
        idleTicks = 0;
    }

    public List<Entity> turrets() {
        return skills().alive(SKILL_TURRET).stream().filter(Entity::isAlive).toList();
    }

    private int standingTurrets() {
        return turrets().size();
    }

    public boolean turretsUp() {
        return standingTurrets() > 0;
    }

    public int turretRespawnAt() {
        return turretRespawnAt;
    }

    @Nullable
    public SentryTurretEntity deployTurret() {
        if (!(level() instanceof ServerLevel server) || standingTurrets() >= config().turrets().count()) {
            return null;
        }
        EntityType<SentryTurretEntity> type = ECTownSentry.SENTRY_TURRET.get();
        Vec3 spot = turretSpot(server, type);
        if (spot == null) {
            return null;
        }
        SentryTurretEntity turret = type.create(server);
        if (turret == null) {
            return null;
        }
        turret.moveTo(spot.x, spot.y, spot.z, yBodyRot, 0F);
        turret.setYHeadRot(yBodyRot);
        turret.setYBodyRot(yBodyRot);
        turret.bind(this);
        SpawnOrigin.set(turret, SpawnOrigin.Origin.SUMMONED);
        if (!server.addFreshEntity(turret)) {
            return null;
        }
        skills().track(SKILL_TURRET, turret);
        server.playSound(null, spot.x, spot.y, spot.z, ECTownSentry.SOUND_TURRET_DEPLOY.get(), SoundSource.HOSTILE, 1F, 1.2F);
        server.sendParticles(ParticleTypes.CLOUD, spot.x, spot.y + 0.3D, spot.z, 8, 0.3D, 0.1D, 0.3D, 0.01D);
        return turret;
    }

    @Nullable
    private Vec3 turretSpot(ServerLevel server, EntityType<?> type) {
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        double rightX = -Math.cos(yaw);
        double rightZ = -Math.sin(yaw);
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        List<Entity> existing = turrets();
        int rightSide = 0;
        for (Entity turret : existing) {
            if ((turret.getX() - getX()) * rightX + (turret.getZ() - getZ()) * rightZ > 0D) {
                rightSide++;
            }
        }
        double first = rightSide <= existing.size() - rightSide ? 1D : -1D;
        for (double side : new double[]{first, -first}) {
            for (double ahead : new double[]{0D, -1.5D, 1.5D}) {
                double x = getX() + rightX * TURRET_OFFSET * side + forwardX * ahead;
                double z = getZ() + rightZ * TURRET_OFFSET * side + forwardZ * ahead;
                BlockPos base = BlockPos.containing(x, getY(), z);
                for (int dy : new int[]{0, 1, -1, 2, -2}) {
                    BlockPos pos = base.above(dy);
                    if (!MRUGolemTrigger.standable(server, pos, type)) {
                        continue;
                    }
                    Vec3 at = Vec3.atBottomCenterOf(pos);
                    boolean crowded = false;
                    for (Entity turret : existing) {
                        if (turret.position().distanceToSqr(at) < 1.5D * 1.5D) {
                            crowded = true;
                            break;
                        }
                    }
                    if (!crowded) {
                        return at;
                    }
                }
            }
        }
        return null;
    }

    @Nullable
    public ServerPlayer turretTarget(SentryTurretEntity turret) {
        double range = config().turrets().range();
        AABB box = turret.getBoundingBox().inflate(range);
        ServerPlayer best = null;
        double bestDistance = range * range;
        for (ServerPlayer player : rosterTargets(box)) {
            double distance = player.distanceToSqr(turret);
            if (distance <= bestDistance && turret.hasLineOfSight(player)) {
                best = player;
                bestDistance = distance;
            }
        }
        return best;
    }

    public boolean guardsAgainst(DamageSource source) {
        double angle = config().turrets().guardAngle();
        if (angle <= 0D || !source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !turretsUp()) {
            return false;
        }
        Vec3 from = source.getSourcePosition();
        return from != null && inFront(from, angle);
    }

    public boolean inFront(Vec3 from, double angle) {
        if (angle >= 360D) {
            return true;
        }
        double dx = from.x - getX();
        double dz = from.z - getZ();
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 1.0E-4D) {
            return true;
        }
        Vec3 look = Vec3.directionFromRotation(0F, yBodyRot);
        double cos = (dx * look.x + dz * look.z) / length;
        return cos >= Math.cos(Math.toRadians(angle * 0.5D)) - 1.0E-6D;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && guardsAgainst(source)) {
            playSound(ECTownSentry.SOUND_DEFLECT.get(), 1F, 0.8F + random.nextFloat() * 0.2F);
            if (level() instanceof ServerLevel server) {
                Vec3 from = source.getSourcePosition();
                Vec3 at = from == null ? position() : position().add(from.subtract(position()).normalize().scale(getBbWidth() * 0.6D));
                server.sendParticles(ParticleTypes.CRIT, at.x, getY() + getBbHeight() * 0.55D, at.z, 6, 0.2D, 0.3D, 0.2D, 0.1D);
            }
            return false;
        }
        return super.hurt(source, amount);
    }

    public void checkAlarm() {
        if (alarmUsed || !isAlive()) {
            return;
        }
        ECTownSentry.Config.Alarm cfg = config().alarm();
        if (cfg.count() <= 0 || cfg.healthFraction() <= 0D || getHealth() > getMaxHealth() * cfg.healthFraction()) {
            return;
        }
        soundAlarm();
    }

    // 来源先记成召唤再走 Forge 的生成事件：被取消的不算
    public int soundAlarm() {
        if (alarmUsed || !(level() instanceof ServerLevel server)) {
            return 0;
        }
        alarmUsed = true;
        anims.play(this, ANIM_ALARM);
        bellsLeft = ALARM_BELLS;
        nextBell = tickCount;
        tickBells();
        for (ServerPlayer player : bossRoster().online()) {
            player.displayClientMessage(Component.translatable(MSG_ALARM).withStyle(ChatFormatting.GOLD), true);
        }
        int want = config().alarm().count();
        LivingEntity aim = getTarget();
        int spawned = 0;
        for (int i = 0; i < want; i++) {
            HoannaScavengerEntity scavenger = ECHoannaNativesA.HOANNA_SCAVENGER.get().create(server);
            if (scavenger == null) {
                break;
            }
            Vec3 at = scavengerSpot(scavenger);
            if (at == null) {
                continue;
            }
            scavenger.moveTo(at.x, at.y, at.z, random.nextFloat() * 360F, 0F);
            SpawnOrigin.set(scavenger, SpawnOrigin.Origin.SUMMONED);
            EventHooks.finalizeMobSpawn(scavenger, server, server.getCurrentDifficultyAt(scavenger.blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            if (scavenger.isSpawnCancelled()) {
                continue;
            }
            if (aim != null) {
                scavenger.setTarget(aim);
            }
            if (server.addFreshEntity(scavenger)) {
                spawned++;
                server.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.8D, at.z, 10, 0.3D, 0.5D, 0.3D, 0.01D);
            }
        }
        return spawned;
    }

    public boolean alarmUsed() {
        return alarmUsed;
    }

    private void tickBells() {
        if (bellsLeft <= 0 || tickCount - nextBell < 0) {
            return;
        }
        bellsLeft--;
        nextBell = tickCount + ALARM_BELL_GAP;
        playSound(ECTownSentry.SOUND_ALARM.get(), 3F, 0.5F);
    }

    @Nullable
    private Vec3 scavengerSpot(Entity scavenger) {
        for (int i = 0; i < 12; i++) {
            double angle = random.nextDouble() * Math.PI * 2D;
            double radius = SCAVENGER_MIN_RADIUS + random.nextDouble() * (SCAVENGER_MAX_RADIUS - SCAVENGER_MIN_RADIUS);
            BlockPos.MutableBlockPos pos = BlockPos.containing(getX() + Math.cos(angle) * radius, getY() + 1D, getZ() + Math.sin(angle) * radius).mutable();
            for (int dy = 0; dy < 4; dy++) {
                BlockPos below = pos.below();
                if (!level().isLoaded(below)) {
                    break;
                }
                if (!level().getBlockState(below).getCollisionShape(level(), below).isEmpty()) {
                    Vec3 at = new Vec3(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
                    AABB box = scavenger.getType().getDimensions().makeBoundingBox(at);
                    if (level().noCollision(scavenger, box) && !level().containsAnyLiquid(box)) {
                        return at;
                    }
                    break;
                }
                pos.move(0, -1, 0);
            }
        }
        return null;
    }

    public int suppressCooldown() {
        return suppressCooldown;
    }

    public void beginSuppress() {
        anims.play(this, ANIM_SUPPRESS);
        entityData.set(DATA_CHARGING, true);
        playSound(ECTownSentry.SOUND_SUPPRESS_CHARGE.get(), 1.5F, 0.6F);
        ECTownSentry.Config.Attacks attacks = config().attacks();
        BossWarnings.circle(this, this, position(), attacks.suppressRadius(), attacks.suppressWarningTicks(), BossWarnings.DANGER);
    }

    public int suppressImpact() {
        entityData.set(DATA_CHARGING, false);
        ECTownSentry.Config.Attacks attacks = config().attacks();
        suppressCooldown = attacks.suppressCooldownTicks();
        double radius = attacks.suppressRadius();
        AABB box = new AABB(getX() - radius, getY() - 1D, getZ() - radius, getX() + radius, getY() + 3D, getZ() + radius);
        int hits = 0;
        for (ServerPlayer target : rosterTargets(box)) {
            double dx = target.getX() - getX();
            double dz = target.getZ() - getZ();
            if (dx * dx + dz * dz > radius * radius) {
                continue;
            }
            float damage = (float) (attacks.suppressDamage() + target.getMaxHealth() * attacks.suppressHealthFraction());
            if (damage > 0F && target.hurt(ECDamageTypes.aberrantStrike(this), damage)) {
                hits++;
            }
        }
        BossWarnings.resolve(this, S2CBossWarningPacket.FX_SUPPRESS, position(), radius, SUPPRESS_COLOR);
        playSound(ECTownSentry.SOUND_SUPPRESS.get(), 2F, 0.8F);
        return hits;
    }

    @Override
    public void endBoss(BossEnd reason) {
        if (reason == BossEnd.PEACEFUL && town != null && level() instanceof ServerLevel server) {
            peacefulEnd = true;
            TownGuardians.get(server.getServer()).clear(town);
        }
        super.endBoss(reason);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (dead && !level().isClientSide) {
            markTown(TownGuardians.State.DEFEATED);
            recallTurrets();
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && !isRemoved() && town != null && !peacefulEnd && level() instanceof ServerLevel server) {
            TownGuardians guardians = TownGuardians.get(server.getServer());
            if (reason == RemovalReason.KILLED) {
                guardians.set(town, TownGuardians.State.DEFEATED);
            } else if (reason == RemovalReason.DISCARDED && guardians.state(town) != TownGuardians.State.DEFEATED) {
                guardians.set(town, TownGuardians.State.ABANDONED);
            }
        }
        super.remove(reason);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECTownSentry.SOUND_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECTownSentry.SOUND_DEATH.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(ECTownSentry.SOUND_STEP.get(), 0.9F, 1F);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (town != null) {
            tag.putString(TAG_TOWN_DIMENSION, town.dimension().location().toString());
            tag.putLong(TAG_TOWN_CHUNK, town.startChunk());
        }
        if (home != null) {
            tag.put(TAG_HOME, NbtUtils.writeBlockPos(home));
        }
        tag.putBoolean(TAG_ALARM, alarmUsed);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ResourceLocation dimension = tag.contains(TAG_TOWN_DIMENSION, Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString(TAG_TOWN_DIMENSION)) : null;
        town = dimension != null && tag.contains(TAG_TOWN_CHUNK, Tag.TAG_LONG)
                ? new TownGuardians.Town(ResourceKey.create(Registries.DIMENSION, dimension), tag.getLong(TAG_TOWN_CHUNK)) : null;
        home = LegacyPos.read(tag, TAG_HOME).orElse(null);
        alarmUsed = tag.getBoolean(TAG_ALARM);
        turretsDeployed = false;
        turretRespawnAt = -1;
    }

    @Nullable
    public ChunkPos townChunk() {
        return town == null ? null : town.chunk();
    }

    final class ReturnHomeGoal extends Goal {

        private int ticks;
        private int restUntil;

        ReturnHomeGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return tickCount >= restUntil && home != null && outsideLeash(0D);
        }

        @Override
        public boolean canContinueToUse() {
            return ticks < 400 && outsideLeash(-4D);
        }

        @Override
        public void start() {
            ticks = 0;
            moveHome();
        }

        @Override
        public void tick() {
            ticks++;
            if (ticks % 20 == 0 && getNavigation().isDone()) {
                moveHome();
            }
        }

        @Override
        public void stop() {
            if (ticks >= 400) {
                restUntil = tickCount + 100;
            }
            getNavigation().stop();
        }

        private void moveHome() {
            if (home != null) {
                getNavigation().moveTo(home.getX() + 0.5D, home.getY(), home.getZ() + 0.5D, 1.2D);
            }
        }
    }

    // 不用原版 restrictTo：它会让目标选择不理范围外的玩家
    final class HomeStrollGoal extends WaterAvoidingRandomStrollGoal {

        HomeStrollGoal() {
            super(TownSentryEntity.this, 0.6D);
        }

        @Nullable
        @Override
        protected Vec3 getPosition() {
            Vec3 pos = super.getPosition();
            if (pos == null || home == null) {
                return pos;
            }
            return near(pos, Vec3.atBottomCenterOf(home), Math.max(2D, config().stats().leashRange() - 4D)) ? pos : null;
        }
    }

    final class SuppressGoal extends Goal {

        private int windup;

        SuppressGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            if (suppressCooldown > 0 || target == null || !isSkillTarget(target)) {
                return false;
            }
            double reach = config().attacks().suppressRadius() + 0.5D;
            return distanceToSqr(target) <= reach * reach;
        }

        @Override
        public boolean canContinueToUse() {
            return windup > 0 && isAlive();
        }

        @Override
        public boolean isInterruptable() {
            return false;
        }

        @Override
        public void start() {
            windup = config().attacks().suppressWarningTicks();
            getNavigation().stop();
            beginSuppress();
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target != null) {
                getLookControl().setLookAt(target, 30F, 30F);
            }
            if (--windup <= 0) {
                suppressImpact();
            }
        }

        @Override
        public void stop() {
            if (windup > 0) {
                entityData.set(DATA_CHARGING, false);
                suppressCooldown = config().attacks().suppressCooldownTicks();
                BossWarnings.cancel(TownSentryEntity.this);
            }
            windup = 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }
    }
}
