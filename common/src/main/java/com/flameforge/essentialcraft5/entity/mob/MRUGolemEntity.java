package com.flameforge.essentialcraft5.entity.mob;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.MRUGolemClient;
import com.flameforge.essentialcraft5.data.LegacyPos;
import com.flameforge.essentialcraft5.entity.MRUPresenceEntity;
import com.flameforge.essentialcraft5.entity.anim.MobAnimStates;
import com.flameforge.essentialcraft5.entity.boss.BossDamageBudget;
import com.flameforge.essentialcraft5.entity.boss.BossRoster;
import com.flameforge.essentialcraft5.entity.boss.BossTier;
import com.flameforge.essentialcraft5.entity.boss.BossWarnings;
import com.flameforge.essentialcraft5.network.S2CBossWarningPacket;
import com.flameforge.essentialcraft5.entity.boss.ECBossMonster;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECMRUGolem;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.EventBusSubscriber;
import com.flameforge.essentialcraft5.event.damage.DamageStages;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

// 追索、护盾、脱战都量水平距离，上下另按往上找地面的高度 + 8：遗迹多半埋在地下，魔像站在正上方的地面上，直线距离一开始就超过 16 格。
// 魔像出来以后再挪聚集体不算放弃，只是护盾够不着；刷怪蛋、指令放的没有守着的聚集体，也就没有护盾。
// 和平难度散去前把那团改回「等着触发」、原位改成它现在的位置，难度调回来还会再出来。
// 属性注册时按默认值登记，生成时按当时的配置改基础值；读档由原版读回来，不会叠加。
public class MRUGolemEntity extends ECBossMonster {

    public static final int ANIM_HAMMER = 0;
    public static final int ANIM_SLAM = 1;
    public static final int ANIM_WHIP = 2;
    // 实体事件号不能和原版（≤ 63）、动画（100~123）的重
    public static final byte EVENT_SHIELD = 70;
    public static final byte EVENT_WHIP = 71;
    public static final double ESCAPE_RANGE = 32D;
    public static final int WHIP_WINDUP = 10;
    private static final int GUARD_REFRESH = 10;

    private static final EntityDataAccessor<Integer> DATA_CLUSTER = SynchedEntityData.defineId(MRUGolemEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_SHIELDED = SynchedEntityData.defineId(MRUGolemEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_WHIP_TARGET = SynchedEntityData.defineId(MRUGolemEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_CHARGING = SynchedEntityData.defineId(MRUGolemEntity.class, EntityDataSerializers.BOOLEAN);

    private static final String TAG_PRESENCE = "guard_presence";
    private static final String TAG_HOME = "guard_home";
    private static final String TAG_RETURN = "guard_return";

    public final MobAnimStates anims = new MobAnimStates(3).channel(ANIM_HAMMER, 1).channel(ANIM_SLAM, 1).channel(ANIM_WHIP, 1);

    @Nullable
    private UUID presenceId;
    @Nullable
    private BlockPos home;
    @Nullable
    private BlockPos returnPoint;
    private int slamCooldown;
    private int whipCooldown;
    private int guardClock;

    public MRUGolemEntity(EntityType<? extends MRUGolemEntity> type, Level level) {
        super(type, level, BossTier.MINI, BossEvent.BossBarColor.BLUE);
        this.xpReward = ECMRUGolem.Config.DEFAULTS.stats().xp();
    }

    public static AttributeSupplier.Builder createAttributes() {
        ECMRUGolem.Config.Stats stats = ECMRUGolem.Config.DEFAULTS.stats();
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, stats.maxHealth())
                .add(Attributes.ARMOR, stats.armor())
                .add(Attributes.ARMOR_TOUGHNESS, stats.toughness())
                .add(Attributes.KNOCKBACK_RESISTANCE, stats.knockbackResistance())
                .add(Attributes.ATTACK_DAMAGE, ECMRUGolem.Config.DEFAULTS.attacks().hammerDamage())
                .add(Attributes.ATTACK_KNOCKBACK, 1D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.FOLLOW_RANGE, 24D)
                .add(Attributes.STEP_HEIGHT, 1D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_CLUSTER, -1);
        builder.define(DATA_SHIELDED, false);
        builder.define(DATA_WHIP_TARGET, -1);
        builder.define(DATA_CHARGING, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new ReturnHomeGoal());
        goalSelector.addGoal(2, new SlamGoal());
        goalSelector.addGoal(3, new WhipGoal());
        goalSelector.addGoal(4, new MeleeAttackGoal(this, 1D, true));
        goalSelector.addGoal(6, new HomeStrollGoal());
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    private static ECMRUGolem.Config.Values config() {
        return ECMRUGolem.Config.values();
    }

    public void applyConfiguredStats() {
        ECMRUGolem.Config.Stats stats = config().stats();
        setBase(Attributes.MAX_HEALTH, stats.maxHealth());
        setBase(Attributes.ARMOR, stats.armor());
        setBase(Attributes.ARMOR_TOUGHNESS, stats.toughness());
        setBase(Attributes.KNOCKBACK_RESISTANCE, stats.knockbackResistance());
        setBase(Attributes.ATTACK_DAMAGE, config().attacks().hammerDamage());
        xpReward = stats.xp();
        setHealth(getMaxHealth());
    }

    private void setBase(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, double value) {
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

    // 魔像出在埋着的遗迹正上方的地面上，触发的人还站在下面的聚集体旁边，量直线距离一出来就可能超过 32 格
    @Override
    public boolean beyondEscape(ServerPlayer player, Vec3 center, double range) {
        return !near(player.position(), center, range);
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData spawnData) {
        applyConfiguredStats();
        return super.finalizeSpawn(level, difficulty, reason, spawnData);
    }

    // xpReward 是原版不存盘的字段，读档后只剩构造器写的默认值，所以经验按打倒时的配置给
    @Override
    protected int getBaseExperienceReward() {
        return config().stats().xp();
    }

    public void guard(MRUPresenceEntity presence) {
        presenceId = presence.getUUID();
        home = presence.blockPosition();
        returnPoint = blockPosition();
    }

    @Nullable
    public UUID guardedPresenceId() {
        return presenceId;
    }

    @Nullable
    public BlockPos home() {
        return home;
    }

    @Nullable
    public BlockPos returnPoint() {
        return returnPoint != null ? returnPoint : home;
    }

    @Nullable
    public MRUPresenceEntity guardedPresence() {
        if (presenceId == null || !(level() instanceof ServerLevel server)) {
            return null;
        }
        Entity entity = server.getEntity(presenceId);
        return entity instanceof MRUPresenceEntity presence && presence.isAlive() ? presence : null;
    }

    // 魔像可能站在埋着的聚集体正上方的地面上，所以是往上找地面的高度 + 8
    public static double verticalReach() {
        return config().trigger().searchHeight() + 8D;
    }

    public static boolean near(Vec3 pos, Vec3 center, double range) {
        double dx = pos.x - center.x;
        double dz = pos.z - center.z;
        return dx * dx + dz * dz <= range * range && Math.abs(pos.y - center.y) <= verticalReach();
    }

    public boolean outsideLeash(double slack) {
        if (home == null) {
            return false;
        }
        return !near(position(), Vec3.atBottomCenterOf(home), config().stats().leashRange() + slack);
    }

    @Nullable
    public MRUPresenceEntity shieldSource() {
        ECMRUGolem.Config.Shield shield = config().shield();
        if (shield.mruPerDamage() <= 0 || shield.range() <= 0) {
            return null;
        }
        MRUPresenceEntity presence = guardedPresence();
        if (presence == null || presence.level() != level() || presence.getMRU() < shield.minMru()
                || !near(position(), presence.position(), shield.range())) {
            return null;
        }
        return presence;
    }

    // 先按单次封顶夹一次，要和 BossDamageBudget.resolve 用同一个数
    public float absorbWithShield(float amount) {
        if (!(amount > 0F)) {
            return amount;
        }
        MRUPresenceEntity presence = shieldSource();
        if (presence == null) {
            return amount;
        }
        int perPoint = config().shield().mruPerDamage();
        float cap = effectiveLimits().perHit();
        float capped = cap > 0F ? Math.min(amount, cap) : amount;
        int mru = presence.getMRU();
        float points = Math.min(capped, (float) mru / perPoint);
        int cost = Math.min(mru, Mth.ceil(points * perPoint - 1.0E-3F));
        if (cost <= 0 || points <= 0F) {
            return amount;
        }
        presence.getStorage().extractMRU(cost, true);
        level().broadcastEntityEvent(this, EVENT_SHIELD);
        level().playSound(null, getX(), getY() + 1D, getZ(), ECMRUGolem.SOUND_SHIELD.get(), SoundSource.HOSTILE, 1F, 0.9F + random.nextFloat() * 0.2F);
        float left = capped - points;
        return left <= 1.0E-4F ? 0F : left;
    }

    public boolean isShielded() {
        return entityData.get(DATA_SHIELDED);
    }

    public boolean isCharging() {
        return entityData.get(DATA_CHARGING);
    }

    @Nullable
    public Entity syncedPresence() {
        int id = entityData.get(DATA_CLUSTER);
        return id < 0 ? null : level().getEntity(id);
    }

    @Nullable
    public Entity syncedWhipTarget() {
        int id = entityData.get(DATA_WHIP_TARGET);
        return id < 0 ? null : level().getEntity(id);
    }

    public void refreshGuard() {
        MRUPresenceEntity presence = guardedPresence();
        entityData.set(DATA_CLUSTER, presence == null ? -1 : presence.getId());
        entityData.set(DATA_SHIELDED, shieldSource() != null);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        tickCombat();
    }

    public void tickCombat() {
        if (home == null) {
            home = blockPosition();
            returnPoint = home;
        }
        if (slamCooldown > 0) {
            slamCooldown--;
        }
        if (whipCooldown > 0) {
            whipCooldown--;
        }
        if (++guardClock >= GUARD_REFRESH) {
            guardClock = 0;
            refreshGuard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide && isShielded() && random.nextInt(40) == 0 && FMLEnvironment.dist.isClient()) {
            MRUGolemClient.shieldArc(this, true);
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (anims.handle(id, tickCount)) {
            return;
        }
        if (id == EVENT_SHIELD) {
            if (FMLEnvironment.dist.isClient()) {
                MRUGolemClient.shieldArc(this, false);
            }
            return;
        }
        if (id == EVENT_WHIP) {
            if (FMLEnvironment.dist.isClient()) {
                MRUGolemClient.whipArc(this);
            }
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
        anims.play(this, ANIM_HAMMER);
        boolean hit = super.doHurtTarget(target);
        if (hit) {
            playSound(ECMRUGolem.SOUND_HAMMER.get(), 1F, 0.9F + random.nextFloat() * 0.2F);
        }
        return hit;
    }

    public int slamCooldown() {
        return slamCooldown;
    }

    public int whipCooldown() {
        return whipCooldown;
    }

    public void beginSlam() {
        anims.play(this, ANIM_SLAM);
        entityData.set(DATA_CHARGING, true);
        playSound(ECMRUGolem.SOUND_SLAM_CHARGE.get(), 1.5F, 0.8F);
        ECMRUGolem.Config.Attacks attacks = config().attacks();
        BossWarnings.circle(this, this, position(), attacks.slamRadius(), attacks.slamWarningTicks(), BossWarnings.MRU_BLUE);
    }

    public int slamImpact() {
        entityData.set(DATA_CHARGING, false);
        ECMRUGolem.Config.Attacks attacks = config().attacks();
        slamCooldown = attacks.slamCooldownTicks();
        double radius = attacks.slamRadius();
        AABB box = new AABB(getX() - radius, getY() - 1D, getZ() - radius, getX() + radius, getY() + 3D, getZ() + radius);
        int hits = 0;
        for (ServerPlayer target : rosterTargets(box)) {
            double dx = target.getX() - getX();
            double dz = target.getZ() - getZ();
            if (dx * dx + dz * dz > radius * radius) {
                continue;
            }
            float damage = (float) (attacks.slamDamage() + target.getMaxHealth() * attacks.slamHealthFraction());
            if (damage > 0F && target.hurt(ECDamageTypes.aberrantStrike(this), damage)) {
                hits++;
            }
        }
        BossWarnings.resolve(this, S2CBossWarningPacket.FX_GOLEM_SLAM, position(), radius, BossWarnings.MRU_BLUE);
        playSound(ECMRUGolem.SOUND_SLAM.get(), 2F, 0.9F);
        return hits;
    }

    // 从名单里按 UUID 取在线的人，不扫世界里的实体：名单最多十几个，比按方块盒查实体省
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

    public void beginWhip(LivingEntity target) {
        anims.play(this, ANIM_WHIP);
        entityData.set(DATA_WHIP_TARGET, target.getId());
    }

    public boolean whipStrike(LivingEntity target) {
        ECMRUGolem.Config.Attacks attacks = config().attacks();
        whipCooldown = attacks.whipCooldownTicks();
        double reach = attacks.whipMaxRange() + 1D;
        if (!isSkillTarget(target) || distanceToSqr(target) > reach * reach || !hasLineOfSight(target)) {
            return false;
        }
        entityData.set(DATA_WHIP_TARGET, target.getId());
        level().broadcastEntityEvent(this, EVENT_WHIP);
        playSound(ECMRUGolem.SOUND_WHIP.get(), 1.5F, 1F + random.nextFloat() * 0.2F);
        return attacks.whipDamage() > 0D && target.hurt(ECDamageTypes.mruDischarge(this), (float) attacks.whipDamage());
    }

    // 原位一并改成聚集体现在那一格：拽远了的这团要是还按遗迹原位量，下一次漂移检查就记成放弃了；散去的那只不掉东西，换原位没有复制的路。
    // 聚集体所在的区块没加载时改不回来，不为此同步加载区块。
    @Override
    public void endBoss(BossEnd reason) {
        if (reason == BossEnd.PEACEFUL) {
            MRUPresenceEntity presence = guardedPresence();
            if (presence != null && presence.getGuardian().state() == MRUGolemGuardian.State.SPAWNED) {
                presence.setGuardian(MRUGolemGuardian.pending(presence.blockPosition()));
            }
        }
        super.endBoss(reason);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECMRUGolem.SOUND_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECMRUGolem.SOUND_DEATH.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(ECMRUGolem.SOUND_STEP.get(), 0.8F, 1F);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (presenceId != null) {
            tag.putUUID(TAG_PRESENCE, presenceId);
        }
        if (home != null) {
            tag.put(TAG_HOME, NbtUtils.writeBlockPos(home));
        }
        if (returnPoint != null) {
            tag.put(TAG_RETURN, NbtUtils.writeBlockPos(returnPoint));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        presenceId = tag.hasUUID(TAG_PRESENCE) ? tag.getUUID(TAG_PRESENCE) : null;
        home = LegacyPos.read(tag, TAG_HOME).orElse(null);
        returnPoint = LegacyPos.read(tag, TAG_RETURN).orElse(null);
    }

    final class ReturnHomeGoal extends Goal {

        private int ticks;
        private int restUntil;

        ReturnHomeGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return tickCount >= restUntil && returnPoint() != null && outsideLeash(0D);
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
            BlockPos to = returnPoint();
            if (to != null) {
                getNavigation().moveTo(to.getX() + 0.5D, to.getY(), to.getZ() + 0.5D, 1.2D);
            }
        }
    }

    // 不用原版的 restrictTo：它会让 TargetGoal.canAttack 不理范围外的玩家，站远处放箭的人魔像连看都不看
    final class HomeStrollGoal extends WaterAvoidingRandomStrollGoal {

        HomeStrollGoal() {
            super(MRUGolemEntity.this, 0.6D);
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

    final class SlamGoal extends Goal {

        private int windup;

        SlamGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            if (slamCooldown > 0 || target == null || !isSkillTarget(target)) {
                return false;
            }
            double reach = config().attacks().slamRadius() + 0.5D;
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
            windup = config().attacks().slamWarningTicks();
            getNavigation().stop();
            beginSlam();
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target != null) {
                getLookControl().setLookAt(target, 30F, 30F);
            }
            if (--windup <= 0) {
                slamImpact();
            }
        }

        @Override
        public void stop() {
            if (windup > 0) {
                entityData.set(DATA_CHARGING, false);
                slamCooldown = config().attacks().slamCooldownTicks();
                BossWarnings.cancel(MRUGolemEntity.this);
            }
            windup = 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }
    }

    final class WhipGoal extends Goal {

        private int windup;
        @Nullable
        private LivingEntity aimed;

        WhipGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            if (whipCooldown > 0 || target == null || !isSkillTarget(target) || !hasLineOfSight(target)) {
                return false;
            }
            ECMRUGolem.Config.Attacks attacks = config().attacks();
            double distance = distanceTo(target);
            return distance >= attacks.whipMinRange() && distance <= attacks.whipMaxRange();
        }

        @Override
        public boolean canContinueToUse() {
            return windup > 0 && aimed != null && aimed.isAlive();
        }

        @Override
        public void start() {
            aimed = getTarget();
            windup = WHIP_WINDUP;
            getNavigation().stop();
            if (aimed != null) {
                beginWhip(aimed);
            }
        }

        @Override
        public void tick() {
            if (aimed == null) {
                return;
            }
            getLookControl().setLookAt(aimed, 30F, 30F);
            if (--windup <= 0) {
                whipStrike(aimed);
            }
        }

        @Override
        public void stop() {
            if (windup > 0) {
                whipCooldown = config().attacks().whipCooldownTicks() / 2;
            }
            windup = 0;
            aimed = null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }
    }

    // 处理器名带 mruGolem 前缀：同一个包里撞名的事件监听器只有一个会被调用
    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class MRUGolemEvents {

        private MRUGolemEvents() {
        }

        // LOW：比单次封顶和伤害记账（都在 LOWEST）早一步，抵掉的部分不算打实、不记进名单和占比
        @SubscribeEvent(priority = EventPriority.LOW)
        public static void mruGolemShield(LivingDamageEvent.Pre event) {
            if (!(event.getEntity() instanceof MRUGolemEntity golem) || golem.level().isClientSide
                    || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                return;
            }
            float loss = DamageStages.afterAbsorption(event);
            float left = golem.absorbWithShield(loss);
            if (left < loss) {
                DamageStages.setAfterAbsorption(event, left);
            }
        }
    }
}
