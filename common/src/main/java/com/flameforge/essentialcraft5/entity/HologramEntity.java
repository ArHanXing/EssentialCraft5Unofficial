package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.HologramClient;
import com.flameforge.essentialcraft5.data.LegacyPos;
import com.flameforge.essentialcraft5.entity.boss.BossDamageBudget;
import com.flameforge.essentialcraft5.entity.boss.BossHealthGuard;
import com.flameforge.essentialcraft5.entity.boss.BossRules;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECHologram;
import com.flameforge.essentialcraft5.teleport.ECTeleport;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import com.flameforge.essentialcraft5.util.ECLevels;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

// orbital_strike 一律拒绝：原作靠匿名伤害源恰好打不动，别人遥控器的谓词可能放行 Boss；要同世界、PULL_RANGE 格内才打得动，免得打一下就退开
// 单次封顶传给父类前夹一次，LivingDamageEvent（LOWEST）里再夹一次，别的模组再乘也掉不过；不覆盖 actuallyHurt，混合端把事件插在里面
// 拉回按被拉的人探测落点权限，拉不回就留在名单里，连着满 abandon_ticks 才脱战：投影台可能在封死的屋子里，不能困人，也不能借此免费脱战
// 休息期累计和轨道打击伤害拆成两个字段：原作共用一个，乘法攻击放完停在 1 024，接下来随便打一下就马上出招
public class HologramEntity extends Mob implements BossHealthGuard.Guarded {

    public static final int REST = -1;
    public static final int ADDITION = 0;
    public static final int SUBTRACTION = 1;
    public static final int MULTIPLICATION = 2;
    public static final int DIVISION = 3;
    public static final int ATTACK_TICKS = 100;
    public static final int CLONE_SPAWN_TICK = 20;
    public static final double CLONE_SPREAD = 6D;
    public static final int CLONE_SPOT_TRIES = 8;
    public static final int DESTROYER_INTERVAL = 5;
    public static final float DESTROYER_SPEED = 1.5F;
    public static final float DESTROYER_INACCURACY = 0.5F;
    public static final int ORBITAL_INTERVAL = 10;
    public static final int DIVIDER_INTERVAL = 20;
    public static final int DIVIDER_DELAY = 40;
    public static final double PULL_RANGE = 24D;
    public static final float PULL_DAMAGE = 5F;
    public static final int PULL_FLOOR_SEARCH = 8;
    public static final int ROSTER_INTERVAL = 10;
    public static final float EARLY_ATTACK_THRESHOLD = 40F;
    public static final float RANGED_DIVISOR = 4F;
    public static final double UNIQUE_RANGE = 64D;
    public static final int SUMMON_HEIGHT = 5;
    // 32 格内听得到，参战者都在 24 格内
    public static final float STOP_VOLUME = 2F;
    public static final int XP_REWARD = 50;

    private static final EntityDataAccessor<Byte> DATA_ATTACK = SynchedEntityData.defineId(HologramEntity.class, EntityDataSerializers.BYTE);

    private static final String TAG_BASE = "base";
    private static final String TAG_PARTICIPANTS = "participants";
    private static final String TAG_ABANDON = "abandon_ticks";
    private static final String TAG_SUMMONER = "summoner";
    private static final String TAG_HOLOPAD = "holopad";
    private static final String TAG_PREV_ATTACK = "prev_attack";
    private static final String TAG_STRANDED = "stranded";
    private static final String TAG_STRANDED_ID = "id";
    private static final String TAG_STRANDED_TICKS = "ticks";

    // 各个世界的投影进出世界时都改它，遍历先取 active
    private static final Set<HologramEntity> ACTIVE = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    // GameTest 的结构挨得很近，只把这个范围里的算进「64 格内已有一只」
    @Nullable
    private static AABB testScope;

    private final ServerBossEvent bossEvent = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
    private final Set<UUID> participants = new LinkedHashSet<>();
    private final Map<UUID, Integer> stranded = new LinkedHashMap<>();
    private final List<Entity> clones = new ArrayList<>();
    private final List<Entity> destroyers = new ArrayList<>();
    private final List<Entity> dividers = new ArrayList<>();
    private int attackTimer;
    private int restingTime;
    private int prevAttackId = REST;
    private float restDamage = 1F;
    private int orbitalCount;
    @Nullable
    private Vec3 base;
    private int abandonTicks;
    @Nullable
    private UUID summoner;
    @Nullable
    private BlockPos holopad;
    private boolean defeated;
    // 构造期间父类调 setHealth 时还是 null
    private final BossHealthGuard healthGuard = new BossHealthGuard();
    private final BossDamageBudget guardBudget = new BossDamageBudget();

    public HologramEntity(EntityType<? extends HologramEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        // 同凋灵，原作是 0；只在玩家打过它时掉，召一次要吃掉一个投影台，刷不起来
        this.xpReward = XP_REWARD;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, ECHologram.Config.DEFAULTS.maxHealth())
                .add(Attributes.MOVEMENT_SPEED, 0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ATTACK, (byte) REST);
    }

    public void prepareSummon(ServerPlayer summoner, BlockPos holopadPos) {
        applyConfiguredHealth();
        this.summoner = summoner.getUUID();
        this.holopad = holopadPos.immutable();
        this.base = position();
        participants.add(summoner.getUUID());
    }

    public void applyConfiguredHealth() {
        AttributeInstance health = getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(configuredMaxHealth());
        }
        setHealth(getMaxHealth());
    }

    protected double configuredMaxHealth() {
        return ECHologram.Config.values().maxHealth();
    }

    public static boolean dimensionAllowed(Level level) {
        return ECHoanna.isHoanna(level) || ECHologram.Config.values().otherDimensions();
    }

    public boolean allowedIn(Level level) {
        return dimensionAllowed(level);
    }

    public static boolean anyNearby(ServerLevel level, Vec3 center) {
        AABB box = new AABB(center, center).inflate(UNIQUE_RANGE);
        AABB scope = testScope;
        if (scope != null) {
            if (!box.intersects(scope)) {
                return false;
            }
            box = box.intersect(scope);
        }
        return !level.getEntitiesOfClass(HologramEntity.class, box, LivingEntity::isAlive).isEmpty();
    }

    // 同一段同步代码里设、测、置回
    public static void setTestScope(@Nullable AABB scope) {
        testScope = scope;
    }

    @Override
    public void tick() {
        if (!level().isClientSide) {
            healthGuard.observe(this, this);
            if (base == null) {
                base = position();
            }
            lockInPlace();
        }
        super.tick();
        if (level().isClientSide) {
            if (FMLEnvironment.dist.isClient()) {
                HologramClient.musicTick(this);
            }
        } else {
            lockInPlace();
        }
    }

    private void lockInPlace() {
        Vec3 at = base;
        if (at != null && (getX() != at.x || getY() != at.y || getZ() != at.z)) {
            setPos(at.x, at.y, at.z);
        }
        setDeltaMovement(Vec3.ZERO);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        serverStep();
    }

    public void serverStep() {
        if (!(level() instanceof ServerLevel server) || isDeadOrDying() || isRemoved()) {
            return;
        }
        if (server.getDifficulty() == Difficulty.PEACEFUL) {
            shutDown();
            return;
        }
        if (tickCount % ROSTER_INTERVAL == 0) {
            tickRoster();
        }
        if (participants.isEmpty()) {
            if (++abandonTicks >= ECHologram.Config.values().abandonTicks()) {
                shutDown();
                return;
            }
        } else {
            abandonTicks = 0;
        }
        tickCombat();
        bossEvent.setProgress(healthFraction());
    }

    public void tickCombat() {
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        float h = healthFraction();
        int attack = attackId();
        if (restingTime == 0 && attack == REST) {
            attack = chooseAttack();
            setAttackId(attack);
            attackTimer = ATTACK_TICKS;
            restDamage = 1F;
            orbitalCount = 0;
            playStop(server, 2F);
            onAttackStart(server, attack);
        }
        if (attackTimer > 0 && attack != REST) {
            --attackTimer;
            switch (attack) {
                case ADDITION -> {
                    if (attackTimer == CLONE_SPAWN_TICK) {
                        spawnClones(server, cloneCount(h));
                    }
                }
                case SUBTRACTION -> {
                    if (attackTimer % DESTROYER_INTERVAL == 0) {
                        shootDestroyers(server);
                    }
                }
                case MULTIPLICATION -> {
                    if (attackTimer % ORBITAL_INTERVAL == 0) {
                        callOrbitalStrike(server, h);
                    }
                }
                case DIVISION -> {
                    if (attackTimer % DIVIDER_INTERVAL == 0) {
                        placeDividers(server, dividerCount(h));
                    }
                }
                default -> {
                }
            }
            echoStep(server, attackTimer, h);
        }
        if (attackTimer == 0 && attack != REST) {
            prevAttackId = attack;
            setAttackId(REST);
            restingTime = restTicks(h);
            playStop(server, 0.5F);
            onAttackEnd(server, attack);
        }
        if (restingTime > 0) {
            --restingTime;
        }
    }

    protected int chooseAttack() {
        return random.nextInt(4);
    }

    protected void onAttackStart(ServerLevel server, int attack) {
    }

    // timer 是这一刻减过以后的剩余刻数
    protected void echoStep(ServerLevel server, int timer, float h) {
    }

    protected void onAttackEnd(ServerLevel server, int attack) {
    }

    private void playStop(ServerLevel server, float pitch) {
        server.playSound(null, getX(), getY(), getZ(), ECHologram.SOUND_STOP.get(), SoundSource.HOSTILE, STOP_VOLUME, pitch);
    }

    protected void spawnClones(ServerLevel server, int count) {
        prune(clones);
        int cap = ECHologram.Config.values().maxClones();
        for (ServerPlayer player : onlineParticipants(server)) {
            for (int i = 0; i < count && clones.size() < cap; i++) {
                Vec3 spot = findCloneSpot(server, player);
                if (spot == null) {
                    continue;
                }
                PlayerCloneEntity clone = PlayerCloneEntity.spawn(server, this, player, spot);
                if (clone != null) {
                    clones.add(clone);
                }
            }
        }
    }

    @Nullable
    private Vec3 findCloneSpot(ServerLevel server, ServerPlayer player) {
        EntityType<PlayerCloneEntity> type = ECHologram.PLAYER_CLONE.get();
        for (int attempt = 0; attempt < CLONE_SPOT_TRIES; attempt++) {
            double x = player.getX() + (random.nextDouble() * 2D - 1D) * CLONE_SPREAD;
            double z = player.getZ() + (random.nextDouble() * 2D - 1D) * CLONE_SPREAD;
            int baseY = Mth.floor(player.getY());
            for (int dy : new int[]{0, 1, -1, 2, -2}) {
                BlockPos feet = BlockPos.containing(x, baseY + dy, z);
                if (!ECLevels.isFullyLoaded(server, feet)) {
                    break;
                }
                BlockPos below = feet.below();
                VoxelShape floor = server.getBlockState(below).getCollisionShape(server, below, CollisionContext.empty());
                if (floor.isEmpty()) {
                    continue;
                }
                double top = below.getY() + floor.max(Direction.Axis.Y);
                Vec3 at = new Vec3(x, top, z);
                AABB box = type.getDimensions().makeBoundingBox(at);
                if (server.noCollision(box) && !server.containsAnyLiquid(box)) {
                    return at;
                }
            }
        }
        return null;
    }

    protected void shootDestroyers(ServerLevel server) {
        prune(destroyers);
        int cap = ECHologram.Config.values().maxArmorDestroyers();
        for (ServerPlayer player : onlineParticipants(server)) {
            if (destroyers.size() >= cap) {
                return;
            }
            ArmorDestroyerEntity destroyer = ArmorDestroyerEntity.shoot(server, this, player, DESTROYER_SPEED, DESTROYER_INACCURACY);
            if (destroyer != null) {
                destroyers.add(destroyer);
            }
        }
    }

    private void callOrbitalStrike(ServerLevel server, float h) {
        if (participants.isEmpty()) {
            return;
        }
        int index = orbitalCount++;
        strikeRandomFighter(server, strikeDamage(index, ECHologram.Config.values().orbitalMaxDamage()), orbitalDelay(h));
    }

    @Nullable
    protected OrbitalStrikeEntity strikeRandomFighter(ServerLevel server, float damage, int delay) {
        List<ServerPlayer> targets = onlineParticipants(server);
        if (targets.isEmpty()) {
            return null;
        }
        ServerPlayer target = targets.get(random.nextInt(targets.size()));
        return OrbitalStrikeEntity.spawn(server, target.position(), damage, 1F, delay, this, this::isSkillTarget);
    }

    protected void placeDividers(ServerLevel server, int count) {
        prune(dividers);
        int cap = ECHologram.Config.values().maxDividers();
        List<ServerPlayer> targets = onlineParticipants(server);
        for (int i = 0; i < count && !targets.isEmpty() && dividers.size() < cap; i++) {
            ServerPlayer target = targets.get(random.nextInt(targets.size()));
            DividerFieldEntity field = DividerFieldEntity.spawn(server, target.position(), DIVIDER_DELAY, this, this::isSkillTarget, false);
            if (field != null) {
                dividers.add(field);
            }
        }
    }

    private static void prune(List<Entity> spawned) {
        spawned.removeIf(Entity::isRemoved);
    }

    // 村民、宠物、动物都不碰：参战者站到邻居的村民旁边也借不了 Boss 的手
    public boolean isSkillTarget(LivingEntity entity) {
        if (entity instanceof Player player) {
            return participants.contains(player.getUUID()) && fightingMode(player);
        }
        if (!(entity instanceof Enemy) || entity instanceof HologramEntity) {
            return false;
        }
        return !entity.getType().is(Tags.EntityTypes.BOSSES) && !ECEntityRules.isSpared(entity);
    }

    public static int restTicks(float h) {
        return 100 - Mth.floor(80F - h * 80F);
    }

    public static int cloneCount(float h) {
        return 1 + (3 - Mth.floor(h * 3F));
    }

    public static int orbitalDelay(float h) {
        return Math.round(20F * (1F + 2F * h));
    }

    public static int dividerCount(float h) {
        return 1 + 5 - Mth.floor(h * 5F);
    }

    // 原作 1 → 512 翻倍不封顶
    public static float strikeDamage(int index, double cap) {
        return (float) Math.min(Math.pow(2D, Math.max(0, index)), cap);
    }

    private float healthFraction() {
        float max = getMaxHealth();
        return max > 0F ? Mth.clamp(getHealth() / max, 0F, 1F) : 0F;
    }

    public void tickRoster() {
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        int escape = ECHologram.Config.values().escapeRange();
        for (UUID id : List.copyOf(participants)) {
            ServerPlayer player = ECProtection.onlinePlayer(server.getServer(), id);
            if (player == null || !player.isAlive() || player.isRemoved() || player.level() != server || !fightingMode(player)) {
                dropFighter(id);
                continue;
            }
            double distance = player.distanceTo(this);
            if (distance > escape) {
                dropFighter(id);
                continue;
            }
            if (distance > PULL_RANGE) {
                if (pullBack(server, player)) {
                    stranded.remove(id);
                } else if (stranded.merge(id, ROSTER_INTERVAL, Integer::sum) >= ECHologram.Config.values().abandonTicks()) {
                    dropFighter(id);
                    player.displayClientMessage(Component.translatable("message.essentialcraft5.boss.left_fight_stranded"), true);
                    continue;
                }
            } else {
                stranded.remove(id);
            }
            if (player.getAbilities().flying) {
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }
    }

    private void dropFighter(UUID id) {
        participants.remove(id);
        stranded.remove(id);
    }

    public int strandedTicks(UUID player) {
        return stranded.getOrDefault(player, 0);
    }

    // 探测不出结论（PENDING）这一轮也不拉
    private boolean pullBack(ServerLevel server, ServerPlayer player) {
        BlockPos floor = pullFloor(server);
        if (floor == null) {
            return false;
        }
        ECTeleport.Check check = ECTeleport.check(player, server, floor, this);
        Vec3 landing = check.landing();
        if (!check.ok() || landing == null) {
            return false;
        }
        if (!ECTeleport.teleport(player, server, landing, player.getYRot(), player.getXRot())) {
            return false;
        }
        player.resetFallDistance();
        player.hurt(damageSources().mobAttack(this), PULL_DAMAGE);
        server.playSound(null, landing.x, landing.y, landing.z, SoundEvents.ANVIL_BREAK, SoundSource.HOSTILE, 1F, 0.5F);
        return true;
    }

    // 投影台召唤后原位是空气，落点取它下面一格
    @Nullable
    public BlockPos pullFloor(ServerLevel server) {
        if (holopad != null) {
            return holopad.below();
        }
        Vec3 at = base != null ? base : position();
        BlockPos start = BlockPos.containing(at);
        for (int i = 0; i <= PULL_FLOOR_SEARCH; i++) {
            BlockPos pos = start.below(i);
            if (!ECLevels.isFullyLoaded(server, pos)) {
                return null;
            }
            if (!server.getBlockState(pos).getCollisionShape(server, pos, CollisionContext.empty()).isEmpty()) {
                return pos;
            }
        }
        return null;
    }

    private List<ServerPlayer> onlineParticipants(ServerLevel server) {
        List<ServerPlayer> online = new ArrayList<>(participants.size());
        for (UUID id : participants) {
            ServerPlayer player = ECProtection.onlinePlayer(server.getServer(), id);
            if (player != null && player.isAlive() && player.level() == server && fightingMode(player)) {
                online.add(player);
            }
        }
        return online;
    }

    private static boolean fightingMode(Player player) {
        return !player.isCreative() && !player.isSpectator();
    }

    public boolean isParticipant(UUID player) {
        return participants.contains(player);
    }

    public Set<UUID> participants() {
        return Collections.unmodifiableSet(participants);
    }

    public void addParticipant(ServerPlayer player) {
        if (ECProtection.isRealPlayer(player) && fightingMode(player)) {
            participants.add(player.getUUID());
            abandonTicks = 0;
        }
    }

    // 开了立即重生时，10 刻一次的名单检查看到的往往已经是重生出来的新对象，靠这里当场移出
    public static void forgetFighter(UUID player) {
        if (ACTIVE.isEmpty()) {
            return;
        }
        for (HologramEntity hologram : active()) {
            hologram.dropFighter(player);
        }
    }

    private static List<HologramEntity> active() {
        synchronized (ACTIVE) {
            return List.copyOf(ACTIVE);
        }
    }

    public static boolean isEngaged(ServerPlayer player) {
        if (ACTIVE.isEmpty()) {
            return false;
        }
        UUID id = player.getUUID();
        for (HologramEntity hologram : active()) {
            if (hologram.isAlive() && hologram.level() == player.level() && hologram.participants.contains(id)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (BossRules.unblockable(this, source)) {
            return super.hurt(source, amount);
        }
        if (level().isClientSide || isDeadOrDying() || source.is(ECDamageTypes.ORBITAL_STRIKE)) {
            return false;
        }
        Entity attacker = source.getEntity();
        if (!(attacker instanceof ServerPlayer player) || !ECProtection.isRealPlayer(player) || player.isSpectator()) {
            return false;
        }
        if (!player.isCreative() && attackId() != REST) {
            return false;
        }
        // 在父类之前返回，混合端不留副作用
        if (!player.isCreative() && (player.level() != level() || player.distanceTo(this) > PULL_RANGE)) {
            return false;
        }
        float cap = damageCap();
        float counted = cap > 0F ? Math.min(amount, cap) : amount;
        boolean melee = ECDamageKinds.isMelee(source);
        float dealt = melee ? amount : amount / RANGED_DIVISOR;
        if (cap > 0F) {
            dealt = Math.min(dealt, cap);
        }
        float before = getHealth();
        boolean result = super.hurt(source, dealt);
        if (getHealth() < before) {
            restDamage += counted;
            if (counted > EARLY_ATTACK_THRESHOLD || restDamage > EARLY_ATTACK_THRESHOLD) {
                restingTime = 1;
            }
            addParticipant(player);
            SoundEvent sound = melee ? ECHologram.SOUND_DAMAGE_MELEE.get() : ECHologram.SOUND_DAMAGE_PROJECTILE.get();
            level().playSound(null, getX(), getY(), getZ(), sound, SoundSource.HOSTILE, melee ? 0.3F : 5F, random.nextFloat() * 2F);
        }
        return result;
    }

    @Override
    public void die(DamageSource source) {
        if (healthGuard != null && !level().isClientSide) {
            // 生命没真扣到 0 就调 die() 的直接处决写法不算死
            healthGuard.observe(this, this);
            if (healthGuard.refusesDeath(this)) {
                return;
            }
        }
        boolean wasDead = dead;
        // 打出最后一下的玩家这时还没进名单（hurt 在父类返回以后才加），先加上
        if (!wasDead && source.getEntity() instanceof ServerPlayer killer) {
            addParticipant(killer);
        }
        super.die(source);
        if (!wasDead && dead && !defeated && level() instanceof ServerLevel server) {
            defeated = true;
            awardFighters(server);
        }
    }

    private void awardFighters(ServerLevel server) {
        for (UUID id : List.copyOf(participants)) {
            ServerPlayer player = ECProtection.onlinePlayer(server.getServer(), id);
            if (player == null || player.level() != server) {
                continue;
            }
            awardVictory(player);
        }
    }

    protected void awardVictory(ServerPlayer player) {
        AdvancementHolder hologram = player.server.getAdvancements().get(ECHologram.ADVANCEMENT_HOLOGRAM);
        AdvancementHolder big = player.server.getAdvancements().get(ECHologram.ADVANCEMENT_HOLOGRAM_BIG);
        if (hologram != null) {
            player.getAdvancements().award(hologram, ECHologram.ADVANCEMENT_CRITERION);
        }
        if (big != null && noArmor(player)) {
            player.getAdvancements().award(big, ECHologram.ADVANCEMENT_CRITERION);
        }
    }

    private static boolean noArmor(Player player) {
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!player.getItemBySlot(slot).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        if (prevAttackId < ADDITION || prevAttackId > DIVISION) {
            prevAttackId = random.nextInt(4);
        }
        return ResourceKey.create(Registries.LOOT_TABLE, lootTableFor(prevAttackId));
    }

    public static ResourceLocation lootTableFor(int attack) {
        String name = switch (attack) {
            case ADDITION -> "addition";
            case SUBTRACTION -> "subtraction";
            case MULTIPLICATION -> "multiplication";
            default -> "division";
        };
        return EssentialCraft5.id("entities/hologram_" + name);
    }

    public void shutDown() {
        if (isRemoved()) {
            return;
        }
        if (holopad != null && !defeated && !isDeadOrDying() && level() instanceof ServerLevel server) {
            ItemEntity drop = new ItemEntity(server, holopad.getX() + 0.5D, holopad.getY() + 0.25D, holopad.getZ() + 0.5D,
                    returnedSummoningItem());
            drop.setDefaultPickUpDelay();
            // 掉回的台子不会消失：用料里有永恒物质和虚空核心
            drop.setUnlimitedLifetime();
            server.addFreshEntity(drop);
        }
        level().playSound(null, getX(), getY(), getZ(), ECHologram.SOUND_SHUTDOWN.get(), SoundSource.HOSTILE, 1F, 1F);
        discard();
    }

    protected ItemStack returnedSummoningItem() {
        return new ItemStack(ECHologram.HOLOPAD.get());
    }

    @Override
    public BossHealthGuard healthGuard() {
        return healthGuard;
    }

    @Override
    public BossDamageBudget guardBudget() {
        return guardBudget;
    }

    @Override
    public BossDamageBudget.Limits guardLimits() {
        return BossDamageBudget.Limits.of(ECHologram.Config.values().maxDamagePerHit(), 0D)
                .scaled(healthGuard == null ? 1F : healthGuard.limitScale(this));
    }

    public float damageCap() {
        return guardLimits().perHit();
    }

    @Override
    public float guardFloor() {
        return attackId() == REST ? 0F : Float.POSITIVE_INFINITY;
    }

    @Override
    public void setHealth(float health) {
        if (healthGuard == null || level().isClientSide) {
            super.setHealth(health);
            return;
        }
        healthGuard.set(this, this, health);
    }

    // 反射拿数据键直接 set 血量的也当场结算
    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (healthGuard != null && BossHealthGuard.isHealth(key) && !level().isClientSide) {
            healthGuard.observe(this, this);
        }
    }

    public int attackId() {
        return entityData.get(DATA_ATTACK);
    }

    private void setAttackId(int attack) {
        entityData.set(DATA_ATTACK, (byte) attack);
    }

    public int prevAttackId() {
        return prevAttackId;
    }

    public int restingTime() {
        return restingTime;
    }

    public int attackTimer() {
        return attackTimer;
    }

    public float restDamage() {
        return restDamage;
    }

    public int abandonTicks() {
        return abandonTicks;
    }

    @Nullable
    public UUID summoner() {
        return summoner;
    }

    @Nullable
    public BlockPos holopadPos() {
        return holopad;
    }

    public int liveClones() {
        prune(clones);
        return clones.size();
    }

    public int liveDestroyers() {
        prune(destroyers);
        return destroyers.size();
    }

    public int liveDividers() {
        prune(dividers);
        return dividers.size();
    }

    // 展示厅冻结招式时给 Boss 设 NoAI，攻击循环就停在这里
    public void setTestState(int attack, int timer, int resting, @Nullable Integer prev) {
        setAttackId(attack < ADDITION || attack > DIVISION ? REST : attack);
        attackTimer = Math.max(0, timer);
        restingTime = Math.max(0, resting);
        if (prev != null) {
            prevAttackId = prev;
        }
        if (attack == MULTIPLICATION) {
            orbitalCount = 0;
        }
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!level().isClientSide) {
            ACTIVE.add(this);
        }
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        ACTIVE.remove(this);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        bossEvent.setName(getDisplayName());
    }

    protected final void setBossBarColor(BossEvent.BossBarColor color) {
        bossEvent.setColor(color);
    }

    public BossEvent bossBar() {
        return bossEvent;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    public boolean isPushedByFluid(FluidType type) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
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
    public boolean removeWhenFarAway(double distanceSquared) {
        return false;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return null;
    }

    // 受击音效在 hurt 里按近战 / 远程自己放，只在生命真掉了时
    @Override
    protected @Nullable SoundEvent getHurtSound(DamageSource source) {
        return null;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECHologram.SOUND_SHUTDOWN.get();
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.HOSTILE;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (base != null) {
            ListTag at = new ListTag();
            at.add(DoubleTag.valueOf(base.x));
            at.add(DoubleTag.valueOf(base.y));
            at.add(DoubleTag.valueOf(base.z));
            tag.put(TAG_BASE, at);
        }
        ListTag list = new ListTag();
        for (UUID id : participants) {
            list.add(NbtUtils.createUUID(id));
        }
        tag.put(TAG_PARTICIPANTS, list);
        tag.putInt(TAG_ABANDON, abandonTicks);
        if (summoner != null) {
            tag.putUUID(TAG_SUMMONER, summoner);
        }
        if (holopad != null) {
            tag.put(TAG_HOLOPAD, NbtUtils.writeBlockPos(holopad));
        }
        tag.putInt(TAG_PREV_ATTACK, prevAttackId);
        ListTag strandedList = new ListTag();
        for (Map.Entry<UUID, Integer> entry : stranded.entrySet()) {
            CompoundTag row = new CompoundTag();
            row.putUUID(TAG_STRANDED_ID, entry.getKey());
            row.putInt(TAG_STRANDED_TICKS, entry.getValue());
            strandedList.add(row);
        }
        tag.put(TAG_STRANDED, strandedList);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        healthGuard.reset();
        ListTag at = tag.getList(TAG_BASE, Tag.TAG_DOUBLE);
        base = at.size() == 3 ? new Vec3(at.getDouble(0), at.getDouble(1), at.getDouble(2)) : null;
        participants.clear();
        for (Tag entry : tag.getList(TAG_PARTICIPANTS, Tag.TAG_INT_ARRAY)) {
            try {
                participants.add(NbtUtils.loadUUID(entry));
            } catch (IllegalArgumentException ignored) {
            }
        }
        abandonTicks = Math.max(0, tag.getInt(TAG_ABANDON));
        stranded.clear();
        for (Tag entry : tag.getList(TAG_STRANDED, Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            int ticks = row.getInt(TAG_STRANDED_TICKS);
            if (row.hasUUID(TAG_STRANDED_ID) && ticks > 0 && participants.contains(row.getUUID(TAG_STRANDED_ID))) {
                stranded.put(row.getUUID(TAG_STRANDED_ID), ticks);
            }
        }
        summoner = tag.hasUUID(TAG_SUMMONER) ? tag.getUUID(TAG_SUMMONER) : null;
        holopad = LegacyPos.read(tag, TAG_HOLOPAD).orElse(null);
        prevAttackId = tag.contains(TAG_PREV_ATTACK, Tag.TAG_INT) ? tag.getInt(TAG_PREV_ATTACK) : REST;
        // 读档回到休息：技能实体不存盘，读回来的半截攻击没有意义
        setAttackId(REST);
        attackTimer = 0;
        restingTime = restTicks(healthFraction());
        restDamage = 1F;
        orbitalCount = 0;
    }
}
