package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.entity.boss.seal.CalamitySeal;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import com.flameforge.essentialcraft5.network.S2CBossFxPacket;
import com.flameforge.essentialcraft5.network.S2CBossWarningPacket;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECCalamityHeart;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import com.flameforge.essentialcraft5.util.ECLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

// 灾柱不存盘，剩的血记在它身上，读档后重新立起来；破盾时打不到崩解线以下，柱子没倒完不许跳过
// 封印在打倒、散去、被删、卸载时当场解开，有人离开名单当场解开他那份；别的退出路径靠租约 2 秒内自动解开
// 崩解倒计时走完重立灾柱只有一次，之后没有任何回血来源，所以一定打得完
// 刷怪蛋、指令放出来的没有召唤契约，打倒了什么都不给
public class CalamityHeartEntity extends ECBossMonster {

    public static final ResourceLocation MAIN_ADVANCEMENT = EssentialCraft5.id("main/calamity_heart");
    public static final String KIND_PILLAR = "calamity_pillar";
    private static final double LEASH_SLACK = 8D;
    private static final int FX_CHECK_INTERVAL = 10;
    public static final float SKY_DIM_STRENGTH = 0.6F;
    public static final float COLLAPSE_STRENGTH = 0.5F;
    public static final int COLLAPSE_COLOR = 0xB0200A;
    // 下标也是合相技的编号：0 蚀日、1 坠夜、2 瘴影、3 熔裂
    private static final int[][] PAIRS = {{0, 1}, {2, 3}, {1, 2}, {3, 0}};

    public static int comboColor(int pair) {
        return Aspect.byId(PAIRS[Math.floorMod(pair, PAIRS.length)][0]).color();
    }

    // 客户端按 × 1.2° 换算成角度
    public static final float SHAKE_LIGHT = 0.3F;
    public static final float SHAKE_MEDIUM = 0.6F;
    public static final float SHAKE_HEAVY = 1F;
    public static final int SHAKE_TICKS = 12;
    public static final int SHAKE_LONG_TICKS = 20;
    private static final double INTRO_RING_END = 1D / 3D;
    private static final double[] INTRO_PILLAR_AT = {0.10D, 1D / 6D, 7D / 30D, 0.30D};
    private static final double INTRO_SKY_AT = 0.40D;
    private static final double INTRO_TITLE_AT = 0.50D;
    private static final double INTRO_SEAL_AT = 11D / 15D;
    private static final double INTRO_RISE_SPEED = 0.125D;
    private static final int BOUNDARY_INTERVAL = 40;
    private static final double INTRO_RING_SPACING = 1D;
    private static final double BOUNDARY_SPACING = 2.5D;
    // 从场地外沿看过去要比灾柱高出一大截，才认得出是开场
    private static final int PILLAR_BURST_HEIGHT = 22;

    // = 客户端那张表的下标，只能往后加
    public static final int BANNER_PILLAR = 0;
    public static final int BANNER_UNBALANCED = 4;
    public static final int BANNER_CONVERGE = 5;
    public static final int BANNER_COLLAPSE = 6;
    public static final int BANNER_RERAISE = 7;
    public static final int BANNER_UNRAVELING = 8;
    public static final int BANNER_DEFEATED = 9;
    public static final int BANNER_COMBO = 10;
    public static final int DEFEATED_COLOR = 0xFFE9A8;

    private static final EntityDataAccessor<Byte> DATA_PHASE = SynchedEntityData.defineId(CalamityHeartEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_FLAGS = SynchedEntityData.defineId(CalamityHeartEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_MAIN = SynchedEntityData.defineId(CalamityHeartEntity.class, EntityDataSerializers.BYTE);
    private static final byte FLAG_BLACKOUT = 1;
    private static final byte FLAG_DISSIPATING = 2;
    private static final byte FLAG_WINDOW = 4;

    private static final String TAG_BOUND = "bound";
    private static final String TAG_SUMMONER = "summoner";
    private static final String TAG_FLOOR = "floor";
    private static final String TAG_MAIN = "main_calamity";
    private static final String TAG_PILLARS = "pillars";
    private static final String TAG_PHASE = "phase";
    private static final String TAG_WINDOW = "shield_window";
    private static final String TAG_STAGE = "collapse_stage";
    private static final String TAG_COLLAPSE = "collapse_ticks";
    private static final String TAG_DISSIPATE = "dissipate";
    private static final String TAG_FIGHT = "fight_ticks";
    private static final String TAG_COLLAPSE_CLOCK = "collapse_clock";
    private static final String TAG_INTRO_TOTAL = "intro_total";
    private static final String TAG_INTRO = "intro_elapsed";
    private static final String TAG_SEAL = "seal_held";
    private static final String TAG_SEAL_DROPPED = "seal_dropped";

    // 有的插件按类型、数量限生物，灾柱会被加入事件拦下
    public static final int PILLAR_RETRY_TICKS = 100;
    public static final int PILLAR_MAX_REJECTS = 3;

    public enum Phase {
        SHIELD, UNBALANCED, COLLAPSE;

        public static Phase byId(int id) {
            Phase[] values = values();
            return values[Math.max(0, Math.min(values.length - 1, id))];
        }
    }

    public enum Aspect {
        SUN_ARRAY(HoannaEvent.SUN_ARRAY, 0xFFD27A, 0, -1),
        FUMES(HoannaEvent.FUMES, 0xA8C83A, 1, 0),
        DARKNESS(HoannaEvent.DARKNESS, 0x4A1E7A, 0, 1),
        EARTHQUAKE(HoannaEvent.EARTHQUAKE, 0x8A3E22, -1, 0);

        private final HoannaEvent event;
        private final int color;
        private final int dx;
        private final int dz;

        Aspect(HoannaEvent event, int color, int dx, int dz) {
            this.event = event;
            this.color = color;
            this.dx = dx;
            this.dz = dz;
        }

        public HoannaEvent event() {
            return event;
        }

        public int color() {
            return color;
        }

        public int dx() {
            return dx;
        }

        public int dz() {
            return dz;
        }

        public String key() {
            return event.key();
        }

        public static Aspect byId(int id) {
            Aspect[] values = values();
            return values[Math.floorMod(id, values.length)];
        }

        @Nullable
        public static Aspect of(@Nullable HoannaEvent event) {
            for (Aspect aspect : values()) {
                if (aspect.event == event) {
                    return aspect;
                }
            }
            return null;
        }
    }

    private final CalamityHeartSkills heartSkills = new CalamityHeartSkills(this);
    private boolean bound;
    @Nullable
    private UUID summoner;
    @Nullable
    private BlockPos floor;
    private final BlockPos[] pillarPos = new BlockPos[4];
    private final float[] pillarHealth = new float[4];
    private final CalamityPillarEntity[] pillars = new CalamityPillarEntity[4];
    private int shieldWindow;
    // 0 没崩解过，1 第一次倒计时，2 重立过，3 第二次倒计时，4 一直脉冲；存盘的值
    private int collapseStage;
    private int collapseTicks;
    // 和 fightTicks 分开计，免得同一刻加两次
    private int collapseClock;
    private int dissipate = -1;
    private int fightTicks;
    private final int[] pillarRetryAt = new int[4];
    private final int[] pillarRejects = new int[4];
    private int aspectClock;
    private int aspectPair;
    private final Set<UUID> fxSeen = new HashSet<>();
    private int dissipateSeen = -1;
    private int introTotal;
    private int introElapsed;
    private int sealHeld;
    private boolean sealDropped;
    private final boolean[] freshPillar = new boolean[4];
    private int comboIn = -1;

    public CalamityHeartEntity(EntityType<? extends CalamityHeartEntity> type, Level level) {
        super(type, level, BossTier.BOSS, BossEvent.BossBarColor.RED);
        this.xpReward = ECCalamityHeart.Config.values().fight().experience();
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        ECCalamityHeart.Config.Fight f = ECCalamityHeart.Config.DEFAULTS.fight();
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, f.maxHealth())
                .add(Attributes.ARMOR, f.armor())
                .add(Attributes.ARMOR_TOUGHNESS, f.toughness())
                .add(Attributes.ATTACK_DAMAGE, 12.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.2D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.FOLLOW_RANGE, 64.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_PHASE, (byte) 0);
        entityData.define(DATA_FLAGS, (byte) 0);
        entityData.define(DATA_MAIN, (byte) 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 32F));
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

    public void prepareSummon(ServerPlayer player, BlockPos floorPos, Aspect main, BlockPos[] pillarFeet) {
        summoner = player.getUUID();
        bound = true;
        setup(floorPos, main, pillarFeet);
    }

    public void setupArena(BlockPos floorPos, Aspect main, @Nullable BlockPos[] pillarFeet) {
        setup(floorPos, main, pillarFeet);
    }

    private void setup(BlockPos floorPos, Aspect main, @Nullable BlockPos[] pillarFeet) {
        floor = floorPos.immutable();
        entityData.set(DATA_MAIN, (byte) main.ordinal());
        ECCalamityHeart.Config.Fight f = ECCalamityHeart.Config.values().fight();
        for (int i = 0; i < 4; i++) {
            pillarPos[i] = pillarFeet == null || pillarFeet[i] == null ? null : pillarFeet[i].immutable();
            pillarHealth[i] = (float) (i == main.ordinal() ? f.mainPillarHealth() : f.pillarHealth());
            freshPillar[i] = true;
        }
        introTotal = Math.max(0, ECCalamityHeart.Config.values().fury().introTicks());
        introElapsed = 0;
        sealHeld = 0;
        sealDropped = false;
        applyStats();
    }

    public void applyStats() {
        ECCalamityHeart.Config.Fight f = ECCalamityHeart.Config.values().fight();
        setBase(Attributes.MAX_HEALTH, f.maxHealth());
        setBase(Attributes.ARMOR, f.armor());
        setBase(Attributes.ARMOR_TOUGHNESS, f.toughness());
        setHealth(getMaxHealth());
        xpReward = f.experience();
    }

    private void setBase(Attribute attribute, double value) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData spawnData, @Nullable CompoundTag dataTag) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData, dataTag);
        if (!bound && floor == null) {
            setup(blockPosition().below(), Aspect.byId(getRandom().nextInt(4)), null);
        }
        return data;
    }

    public boolean bound() {
        return bound;
    }

    @Nullable
    public UUID summoner() {
        return summoner;
    }

    public Phase phase() {
        return Phase.byId(entityData.get(DATA_PHASE));
    }

    public Aspect mainAspect() {
        return Aspect.byId(entityData.get(DATA_MAIN));
    }

    public boolean blackout() {
        return (entityData.get(DATA_FLAGS) & FLAG_BLACKOUT) != 0;
    }

    public boolean dissipating() {
        return (entityData.get(DATA_FLAGS) & FLAG_DISSIPATING) != 0;
    }

    public boolean shieldOpen() {
        return (entityData.get(DATA_FLAGS) & FLAG_WINDOW) != 0;
    }

    public int shieldWindowTicks() {
        return shieldWindow;
    }

    public int collapseStage() {
        return collapseStage;
    }

    public int collapseTicks() {
        return collapseTicks;
    }

    public int dissipateTicks() {
        return dissipate;
    }

    public CalamityHeartSkills heartSkills() {
        return heartSkills;
    }

    public float pillarHealth(int index) {
        return pillarHealth[index];
    }

    public int pillarsStanding() {
        int count = 0;
        for (float health : pillarHealth) {
            if (health > 0F) {
                count++;
            }
        }
        return count;
    }

    @Nullable
    public CalamityPillarEntity pillar(int index) {
        CalamityPillarEntity pillar = pillars[index];
        return pillar == null || pillar.isRemoved() ? null : pillar;
    }

    @Nullable
    public BlockPos pillarFeet(int index) {
        return pillarPos[index];
    }

    public boolean introActive() {
        return introElapsed < introTotal;
    }

    public int introElapsed() {
        return introElapsed;
    }

    public int introTotal() {
        return introTotal;
    }

    public void skipIntroForTest() {
        introElapsed = introTotal;
    }

    public boolean sealDropped() {
        return sealDropped;
    }

    public int sealMask() {
        return sealDropped ? sealHeld & standingMask() : 0;
    }

    private int standingMask() {
        int mask = 0;
        for (int i = 0; i < 4; i++) {
            if (pillarHealth[i] > 0F) {
                mask |= CalamitySeal.part(i);
            }
        }
        return mask;
    }

    public int comboIn() {
        return comboIn;
    }

    private int introAt(double fraction) {
        return (int) Math.round(introTotal * fraction);
    }

    public int dissipateStartTick() {
        return dissipateSeen >= 0 ? dissipateSeen : tickCount;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_FLAGS.equals(key)) {
            if (dissipating()) {
                if (dissipateSeen < 0) {
                    dissipateSeen = tickCount;
                }
            } else {
                dissipateSeen = -1;
            }
        }
    }

    public Vec3 arenaCenter() {
        return floor != null ? Vec3.atBottomCenterOf(floor.above()) : position();
    }

    public double floorTop() {
        return floor != null ? floor.getY() + 1D : getY();
    }

    public List<Aspect> activeAspects() {
        List<Aspect> out = new ArrayList<>(4);
        if (dissipating()) {
            return out;
        }
        switch (phase()) {
            case SHIELD -> {
                for (int i = 0; i < 4; i++) {
                    if (pillarHealth[i] > 0F) {
                        out.add(Aspect.byId(i));
                    }
                }
            }
            case UNBALANCED -> {
                int[] pair = PAIRS[Math.floorMod(aspectPair, PAIRS.length)];
                out.add(Aspect.byId(pair[0]));
                out.add(Aspect.byId(pair[1]));
            }
            default -> {
            }
        }
        return out;
    }

    public double cooldownMultiplier() {
        return phase() == Phase.UNBALANCED ? ECCalamityHeart.Config.values().fight().unbalancedCooldown() : 1D;
    }

    private void setFlag(byte flag, boolean on) {
        byte flags = entityData.get(DATA_FLAGS);
        byte next = (byte) (on ? flags | flag : flags & ~flag);
        if (next != flags) {
            entityData.set(DATA_FLAGS, next);
        }
    }

    void setBlackout(boolean on) {
        setFlag(FLAG_BLACKOUT, on);
    }

    private void setPhase(Phase phase) {
        entityData.set(DATA_PHASE, (byte) phase.ordinal());
    }

    @SuppressWarnings("deprecation")
    public static boolean isLightSource(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.is(ECCalamityHeart.LIGHT_SOURCES)) {
            return true;
        }
        return stack.getItem() instanceof BlockItem block && block.getBlock().defaultBlockState().getLightEmission() > 0;
    }

    public static boolean holdsLight(Player player) {
        return isLightSource(player.getMainHandItem()) || isLightSource(player.getOffhandItem());
    }

    @Override
    public BossDamageBudget.Limits bossLimits() {
        ECCalamityHeart.Config.Fight f = ECCalamityHeart.Config.values().fight();
        return BossDamageBudget.Limits.of(f.perHit(), f.perSecond());
    }

    @Override
    public BossRoster.Settings rosterSettings() {
        ECCalamityHeart.Config.Fight f = ECCalamityHeart.Config.values().fight();
        BossRoster.Settings arena = BossRoster.Settings.arena(f.pullRange(), f.escapeRange());
        if (dissipating()) {
            return new BossRoster.Settings(arena.engageRange(), 0D, arena.escapeRange(), false, false);
        }
        return arena;
    }

    @Override
    public @Nullable BlockPos arenaFloor() {
        return floor;
    }

    @Override
    public void endBoss(BossEnd reason) {
        if (level() instanceof ServerLevel server) {
            CalamityHeartContracts.fail(server, getUUID(), reason == BossEnd.PEACEFUL
                    ? CalamityHeartContracts.Failure.PEACEFUL : CalamityHeartContracts.Failure.ABANDONED);
        }
        beginDissipate();
    }

    @Override
    public void onBossDefeated(List<ServerPlayer> winners) {
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        CalamityHeartContracts.defeated(server, getUUID());
        for (ServerPlayer player : winners) {
            BossHandOver.run(server, player, () -> BossLoot.award(player, MAIN_ADVANCEMENT));
        }
        Set<ServerPlayer> told = new LinkedHashSet<>(winners);
        told.addAll(bossRoster().online());
        for (ServerPlayer player : told) {
            player.displayClientMessage(Component.translatable("message.essentialcraft5.calamity_heart.defeated"), false);
        }
        S2CBossFxPacket.send(told, S2CBossFxPacket.of(S2CBossFxPacket.BANNER, this, BANNER_DEFEATED, DEFEATED_COLOR));
        S2CBossFxPacket.send(told, S2CBossFxPacket.of(S2CBossFxPacket.SHAKE, this, SHAKE_HEAVY, SHAKE_LONG_TICKS));
    }

    // 首杀在这之后才由 BossLoot.recordVictory 记上，这里先看还没记过的人；原版只在 doMobLoot 开着时调这里
    @Override
    protected void dropFromLootTable(DamageSource source, boolean byPlayer) {
        List<ServerPlayer> winners = BossLoot.winners(this);
        List<ServerPlayer> first = new ArrayList<>();
        String typeId = EntityType.getKey(getType()).toString();
        for (ServerPlayer player : winners) {
            IPlayerData data = PlayerDataEvents.get(player);
            if (data != null && !data.getBossFirstKills().contains(typeId)) {
                first.add(player);
            }
        }
        super.dropFromLootTable(source, byPlayer);
        int bonus = ECCalamityHeart.Config.values().summon().firstKillBonus();
        if (byPlayer && bonus > 0) {
            for (ServerPlayer player : first) {
                BossHandOver.run(level(), player, () -> ECItemEntities.giveOrDrop(player, new ItemStack(ECCalamityHeart.CALAMITY_REMNANT.get(), bonus)));
            }
        }
    }

    @Override
    protected boolean rewardsAllowed() {
        return bound && !dissipating() && level() instanceof ServerLevel server && CalamityHeartContracts.isOpen(server, getUUID());
    }

    @Override
    public void serverBossStep() {
        super.serverBossStep();
        if (!(level() instanceof ServerLevel server) || isRemoved() || isDeadOrDying()) {
            return;
        }
        if (dissipate >= 0) {
            tickDissipate(server);
            return;
        }
        if (bound && !CalamityHeartContracts.isOpen(server, getUUID())) {
            // 卸载期间已经按失败退过了：只散去，不再退
            beginDissipate();
            return;
        }
        if (floor == null) {
            floor = blockPosition().below();
        }
        fightTicks++;
        if (introActive()) {
            tickIntro(server);
        } else if (tickCount % BOUNDARY_INTERVAL == 0) {
            boundaryArc(server, 0D, 1D, 0.9F, BOUNDARY_SPACING);
        }
        syncPillars(server);
        if (!sealDropped && introElapsed >= introAt(INTRO_SEAL_AT)) {
            dropSeal(server);
        }
        holdSeal(server);
        if (tickCount % FX_CHECK_INTERVAL == 0) {
            sendSkyToNewcomers();
        }
        if (collapsing()) {
            tickCollapse(server);
        } else {
            tickPhases(server);
            if (!introActive()) {
                heartSkills.tick(server);
            }
        }
        hover(server);
        if (tickCount % 4 == 0) {
            float[] rgb = rgb(mainAspect().color());
            server.sendParticles(new DustParticleOptions(new Vector3f(rgb[0], rgb[1], rgb[2]), 1.4F),
                    getX(), getY() + getBbHeight() * 0.5D, getZ(), 2, 0.6D, 0.8D, 0.6D, 0D);
        }
    }

    public boolean collapsing() {
        return collapseStage == 1 || collapseStage == 3 || collapseStage == 4;
    }

    public void tickPhases(ServerLevel server) {
        ECCalamityHeart.Config.Fight f = ECCalamityHeart.Config.values().fight();
        if (shieldWindow > 0 && --shieldWindow == 0) {
            setFlag(FLAG_WINDOW, false);
            tell("message.essentialcraft5.calamity_heart.shield_up");
        }
        boolean standing = pillarsStanding() > 0;
        if (standing && phase() != Phase.SHIELD) {
            setPhase(Phase.SHIELD);
        } else if (!standing && phase() == Phase.SHIELD) {
            setPhase(Phase.UNBALANCED);
            shieldWindow = 0;
            setFlag(FLAG_WINDOW, false);
            aspectClock = 0;
            aspectPair = getRandom().nextInt(PAIRS.length);
            heartSkills.cancelCast();
            ECCalamityHeart.Config.Fury u = ECCalamityHeart.Config.values().fury();
            boolean converged = heartSkills.converge(server);
            banner(converged ? BANNER_CONVERGE : BANNER_UNBALANCED, mainAspect().color());
            comboIn = u.comboDelayTicks() > 0 ? u.comboDelayTicks() + (converged ? Math.max(1, u.convergeWarnTicks()) : 0) : -1;
        }
        if (phase() == Phase.UNBALANCED) {
            if (++aspectClock >= Math.max(20, f.aspectSwapTicks())) {
                aspectClock = 0;
                aspectPair = (aspectPair + 1) % PAIRS.length;
                int delay = ECCalamityHeart.Config.values().fury().comboDelayTicks();
                comboIn = delay > 0 ? delay : -1;
            }
            if (comboIn > 0 && --comboIn == 0) {
                comboIn = -1;
                int pair = Math.floorMod(aspectPair, PAIRS.length);
                heartSkills.combo(server, pair);
                banner(BANNER_COMBO + pair, comboColor(pair));
            }
            if (getHealth() < getMaxHealth() * f.collapseThreshold() && (collapseStage == 0 || collapseStage == 2)) {
                startCollapse(server);
            }
        }
    }

    public void startCollapse(ServerLevel server) {
        ECCalamityHeart.Config.Fight f = ECCalamityHeart.Config.values().fight();
        collapseStage = collapseStage == 0 ? 1 : 3;
        collapseTicks = Math.max(1, f.collapseTicks());
        collapseClock = 0;
        setPhase(Phase.COLLAPSE);
        heartSkills.cancelAll(server);
        setDeltaMovement(Vec3.ZERO);
        server.playSound(null, getX(), getY(), getZ(), ECCalamityHeart.SOUND_COLLAPSE.get(), SoundSource.HOSTILE, 3F, 0.7F);
        S2CBossFxPacket.send(bossRoster().online(), S2CBossFxPacket.of(S2CBossFxPacket.COLLAPSE, this, COLLAPSE_STRENGTH, (float) COLLAPSE_COLOR));
        banner(BANNER_COLLAPSE, COLLAPSE_COLOR);
        shake(SHAKE_MEDIUM, SHAKE_TICKS);
        updateBarName();
    }

    public void tickCollapse(ServerLevel server) {
        ECCalamityHeart.Config.Fight f = ECCalamityHeart.Config.values().fight();
        int interval = Math.max(1, f.pulseInterval());
        int echo = ECCalamityHeart.Config.values().fury().collapseEchoInterval();
        if (collapseTicks > 0) {
            collapseTicks--;
        }
        heartSkills.tickEffects(server);
        if (dissipating()) {
            return;
        }
        if (++collapseClock % interval == 0) {
            pulse(server);
            if (dissipating()) {
                // 这一下打死了召唤者：契约已按失败退还、开始散去，不再往下重立灾柱
                return;
            }
        }
        if (echo > 0 && collapseClock % echo == 0) {
            heartSkills.deathThroe(server, collapseClock / echo - 1);
        }
        if (tickCount % 20 == 0) {
            updateBarName();
        }
        if (collapseTicks > 0 || collapseStage == 4) {
            return;
        }
        if (collapseStage == 1) {
            reraise(server);
        } else if (collapseStage == 3) {
            collapseStage = 4;
            banner(BANNER_UNRAVELING, COLLAPSE_COLOR);
            updateBarName();
        }
    }

    public int pulse(ServerLevel server) {
        ECCalamityHeart.Config.Fight f = ECCalamityHeart.Config.values().fight();
        server.playSound(null, getX(), getY(), getZ(), ECCalamityHeart.SOUND_PULSE.get(), SoundSource.HOSTILE, 2F, 0.6F);
        BossWarnings.resolve(this, S2CBossWarningPacket.FX_PULSE, new Vec3(getX(), floorTop(), getZ()), Math.min(f.pulseRange(), 12D), COLLAPSE_COLOR);
        int hit = 0;
        for (ServerPlayer player : heartSkills.targets(f.pulseRange())) {
            if (CalamityHeartSkills.hit(player, ECDamageTypes.calamity(this), f.pulseDamage(), f.pulsePercent())) {
                hit++;
            }
        }
        return hit;
    }

    public void reraise(ServerLevel server) {
        ECCalamityHeart.Config.Fight f = ECCalamityHeart.Config.values().fight();
        collapseStage = 2;
        collapseTicks = 0;
        List<Integer> order = new ArrayList<>(List.of(0, 1, 2, 3));
        Collections.shuffle(order, new Random(getRandom().nextLong()));
        int raise = Math.max(0, Math.min(4, f.reraisePillars()));
        boolean reseal = sealDropped && ECCalamityHeart.Config.values().fury().seal() && ECCalamityHeart.Config.values().fury().resealOnReraise();
        for (int i = 0; i < raise; i++) {
            int index = order.get(i);
            pillarHealth[index] = (float) (index == mainAspect().ordinal() ? f.mainPillarHealth() : f.pillarHealth());
            freshPillar[index] = true;
            if (reseal) {
                sealHeld |= CalamitySeal.part(index);
            }
        }
        setHealthUnguarded((float) Math.max(1D, getMaxHealth() * f.reraiseHealth()));
        setPhase(raise > 0 ? Phase.SHIELD : Phase.UNBALANCED);
        shieldWindow = 0;
        setFlag(FLAG_WINDOW, false);
        syncPillars(server);
        S2CBossFxPacket.send(bossRoster().online(), S2CBossFxPacket.of(S2CBossFxPacket.COLLAPSE, this, 0F, (float) COLLAPSE_COLOR));
        server.playSound(null, getX(), getY(), getZ(), ECCalamityHeart.SOUND_ECHO.get(), SoundSource.HOSTILE, 3F, 0.8F);
        banner(BANNER_RERAISE, mainAspect().color());
        shake(SHAKE_HEAVY, SHAKE_LONG_TICKS);
        updateBarName();
    }

    private void updateBarName() {
        Component name;
        if (collapseStage == 1 || collapseStage == 3) {
            name = Component.translatable("boss.essentialcraft5.calamity_heart.collapse", getDisplayName(), Math.max(0, (collapseTicks + 19) / 20));
        } else if (collapseStage == 4) {
            name = Component.translatable("boss.essentialcraft5.calamity_heart.unraveling", getDisplayName());
        } else {
            name = getDisplayName();
        }
        bossRoster().bar().setName(name);
    }

    public void syncPillars(ServerLevel server) {
        ECCalamityHeart.Config.Fight f = ECCalamityHeart.Config.values().fight();
        for (int i = 0; i < 4; i++) {
            CalamityPillarEntity pillar = pillars[i];
            if (pillarHealth[i] <= 0F) {
                if (pillar != null && !pillar.isRemoved()) {
                    pillar.discard();
                }
                pillars[i] = null;
                continue;
            }
            if (pillar != null && !pillar.isRemoved() && pillar.isAlive()) {
                pillarHealth[i] = Math.max(0.01F, pillar.getHealth());
                continue;
            }
            BlockPos feet = pillarPos[i];
            if (feet == null) {
                feet = groundFor(server, i);
                if (feet == null) {
                    continue;
                }
                pillarPos[i] = feet;
            }
            if (!ECLevels.isFullyLoaded(server, feet) || fightTicks < pillarRetryAt[i]) {
                continue;
            }
            CalamityPillarEntity spawned = ECCalamityHeart.CALAMITY_PILLAR.get().create(server);
            if (spawned == null) {
                continue;
            }
            Aspect aspect = Aspect.byId(i);
            boolean main = aspect == mainAspect();
            spawned.moveTo(feet.getX() + 0.5D, feet.getY(), feet.getZ() + 0.5D, 0F, 0F);
            spawned.bind(this, i, aspect, main, main ? f.mainPillarHealth() : f.pillarHealth(), pillarHealth[i]);
            boolean fresh = freshPillar[i];
            // 开场时也当场立：召唤要确认四根都立得起来，先埋在地下，到时刻再破土
            int delay = fresh && introActive() ? Math.max(0, introAt(INTRO_PILLAR_AT[i]) - introElapsed) : 0;
            if (fresh) {
                spawned.markRising(server.getGameTime() + delay);
            }
            if (server.addFreshEntity(spawned) && !spawned.isRemoved()) {
                pillars[i] = skills().track(KIND_PILLAR, spawned);
                pillarRejects[i] = 0;
                pillarRetryAt[i] = 0;
                if (fresh) {
                    freshPillar[i] = false;
                    if (delay == 0) {
                        pillarBurst(server, spawned);
                    }
                }
            } else if (pillarRejected(server, i)) {
                return;
            }
        }
    }

    // 隔几刻再试，免得每刻都给插件发一次生成事件；连着立不起来就不等了，免得卡在「柱子有血、却没有实体可打」的永久护盾里
    // 返回 true = 已经开始散去，调用方别再往下立
    private boolean pillarRejected(ServerLevel server, int i) {
        pillarRetryAt[i] = fightTicks + PILLAR_RETRY_TICKS;
        if (++pillarRejects[i] < PILLAR_MAX_REJECTS) {
            return false;
        }
        pillarRejects[i] = 0;
        pillarRetryAt[i] = 0;
        if (bound) {
            if (!CalamityHeartContracts.fail(server, getUUID(), CalamityHeartContracts.Failure.PILLAR_BLOCKED)) {
                beginDissipate();
            }
            return true;
        }
        pillarHealth[i] = 0F;
        return false;
    }

    public int fightTicks() {
        return fightTicks;
    }

    public void advanceFightTicksForTest(int ticks) {
        fightTicks += Math.max(0, ticks);
    }

    public int pillarsSpawned() {
        int count = 0;
        for (CalamityPillarEntity pillar : pillars) {
            if (pillar != null && !pillar.isRemoved() && pillar.isAlive()) {
                count++;
            }
        }
        return count;
    }

    @Nullable
    private BlockPos groundFor(ServerLevel server, int index) {
        if (floor == null) {
            return null;
        }
        Aspect aspect = Aspect.byId(index);
        int offset = ECCalamityHeart.Config.values().summon().pillarOffset();
        BlockPos column = floor.offset(aspect.dx() * offset, 0, aspect.dz() * offset);
        if (!ECLevels.isFullyLoaded(server, column)) {
            return null;
        }
        int y = server.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
        return new BlockPos(column.getX(), y, column.getZ());
    }

    void onPillarFell(CalamityPillarEntity pillar, int index) {
        if (index < 0 || index > 3 || pillarHealth[index] <= 0F || !(level() instanceof ServerLevel server)) {
            return;
        }
        pillarHealth[index] = 0F;
        pillars[index] = null;
        sealHeld &= ~CalamitySeal.part(index);
        Aspect aspect = Aspect.byId(index);
        server.playSound(null, pillar.getX(), pillar.getY(), pillar.getZ(), ECCalamityHeart.SOUND_PILLAR_BREAK.get(), SoundSource.HOSTILE, 3F, 0.8F);
        if (dissipate >= 0 || collapsing()) {
            return;
        }
        if (pillarsStanding() > 0) {
            // 最后一根倒下时由失衡 / 四灾归心那条横幅接上
            banner(BANNER_PILLAR + index, aspect.color());
        }
        shake(SHAKE_LIGHT, SHAKE_TICKS);
        int window = ECCalamityHeart.Config.values().fight().shieldWindowTicks();
        if (pillarsStanding() > 0 && window > 0) {
            shieldWindow = window;
            setFlag(FLAG_WINDOW, true);
            tell("message.essentialcraft5.calamity_heart.shield_down");
        }
        heartSkills.echo(server, aspect);
    }

    void onPillarHalf(CalamityPillarEntity pillar, int index) {
        if (index < 0 || index > 3 || dissipate >= 0 || collapsing() || introActive() || !(level() instanceof ServerLevel server)) {
            return;
        }
        heartSkills.backlash(server, pillar.position());
    }

    private void hover(ServerLevel server) {
        ECCalamityHeart.Config.Fight f = ECCalamityHeart.Config.values().fight();
        Vec3 center = arenaCenter();
        boolean high = phase() == Phase.SHIELD && !shieldOpen();
        double targetY = floorTop() + (high ? f.shieldHover() : f.lowHover());
        double tx = getX();
        double tz = getZ();
        double speed = 0.2D;
        if (phase() == Phase.SHIELD) {
            tx = center.x;
            tz = center.z;
        } else if (phase() == Phase.UNBALANCED && !heartSkills.converging()) {
            List<ServerPlayer> online = bossRoster().online();
            if (!online.isEmpty()) {
                double sx = 0D;
                double sz = 0D;
                for (ServerPlayer player : online) {
                    sx += player.getX();
                    sz += player.getZ();
                }
                tx = sx / online.size();
                tz = sz / online.size();
            }
            speed = f.followSpeed();
        }
        double radius = f.arenaRadius();
        double ox = tx - center.x;
        double oz = tz - center.z;
        double dist = Math.hypot(ox, oz);
        if (dist > radius && dist > 1.0E-3D) {
            tx = center.x + ox / dist * radius;
            tz = center.z + oz / dist * radius;
        }
        Vec3 delta = new Vec3(tx - getX(), 0D, tz - getZ());
        double h = delta.horizontalDistance();
        if (h > speed && h > 1.0E-6D) {
            delta = delta.scale(speed / h);
        }
        double rise = introActive() ? INTRO_RISE_SPEED : 0.2D;
        double dy = Mth.clamp(targetY - getY(), -rise, rise);
        setDeltaMovement(delta.x, dy, delta.z);
        if (position().distanceTo(center) > radius + LEASH_SLACK + f.shieldHover()) {
            Vec3 old = position();
            moveTo(center.x, targetY, center.z, getYRot(), getXRot());
            if (!server.noCollision(this)) {
                moveTo(old.x, old.y, old.z, getYRot(), getXRot());
            }
        }
    }

    public void beginDissipate() {
        if (dissipate >= 0 || !(level() instanceof ServerLevel server)) {
            return;
        }
        dissipate = Math.max(1, ECCalamityHeart.Config.values().summon().dissipateTicks());
        setFlag(FLAG_DISSIPATING, true);
        setFlag(FLAG_WINDOW, false);
        heartSkills.cancelAll(server);
        skills().discardAll();
        for (int i = 0; i < 4; i++) {
            pillars[i] = null;
        }
        setTarget(null);
        CalamitySeal.releaseBoss(getUUID());
        tell("message.essentialcraft5.calamity_heart.fading");
        clearFx();
    }

    private void tickDissipate(ServerLevel server) {
        setTarget(null);
        setDeltaMovement(Vec3.ZERO);
        if (tickCount % 3 == 0) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + getBbHeight() * 0.5D, getZ(), 6, 0.6D, 1D, 0.6D, 0.02D);
        }
        if (--dissipate <= 0) {
            dissipate();
        }
    }

    private void tickIntro(ServerLevel server) {
        int t = introElapsed++;
        int ringEnd = Math.max(1, introAt(INTRO_RING_END));
        if (t < ringEnd) {
            boundaryArc(server, t / (double) ringEnd, (t + 1) / (double) ringEnd, 1.8F, INTRO_RING_SPACING);
        }
        if (t == 0) {
            server.playSound(null, getX(), getY(), getZ(), ECCalamityHeart.SOUND_QUAKE.get(), SoundSource.HOSTILE, 3F, 0.4F);
        }
        for (int i = 0; i < 4; i++) {
            CalamityPillarEntity pillar = pillar(i);
            if (pillar != null && t + 1 == introAt(INTRO_PILLAR_AT[i])) {
                pillarBurst(server, pillar);
            }
        }
        if (t == introAt(INTRO_SKY_AT)) {
            sendSkyToNewcomers();
            shake(SHAKE_HEAVY, SHAKE_LONG_TICKS);
            server.playSound(null, getX(), getY(), getZ(), ECCalamityHeart.SOUND_ECHO.get(), SoundSource.HOSTILE, 3F, 0.5F);
        }
        int titleAt = introAt(INTRO_TITLE_AT);
        if (t == titleAt) {
            S2CBossFxPacket.send(bossRoster().online(),
                    S2CBossFxPacket.of(S2CBossFxPacket.INTRO, this, mainAspect().ordinal(), Math.max(20, introTotal - titleAt)));
        }
    }

    private void boundaryArc(ServerLevel server, double from, double to, float size, double spacing) {
        List<ServerPlayer> viewers = bossRoster().online();
        if (viewers.isEmpty()) {
            return;
        }
        double radius = ECCalamityHeart.Config.values().fight().pullRange();
        Vec3 center = arenaCenter();
        int total = Math.max(8, (int) Math.ceil(Math.PI * 2D * radius / spacing));
        float[] rgb = rgb(mainAspect().color());
        DustParticleOptions dust = new DustParticleOptions(new Vector3f(rgb[0], rgb[1], rgb[2]), size);
        for (int i = (int) Math.floor(from * total); i < Math.min(total, (int) Math.ceil(to * total)); i++) {
            double angle = Math.PI * 2D * i / total;
            double x = center.x + Math.sin(angle) * radius;
            double z = center.z - Math.cos(angle) * radius;
            for (ServerPlayer viewer : viewers) {
                server.sendParticles(viewer, dust, true, x, center.y + 0.5D, z, 1, 0D, 0.3D, 0D, 0D);
            }
        }
    }

    private void pillarBurst(ServerLevel server, CalamityPillarEntity pillar) {
        BossWarnings.resolve(this, S2CBossWarningPacket.FX_PILLAR_RISE, pillar.position(), PILLAR_BURST_HEIGHT, pillar.aspect().color());
        server.playSound(null, pillar.getX(), pillar.getY(), pillar.getZ(), ECCalamityHeart.SOUND_QUAKE.get(), SoundSource.HOSTILE, 2.5F, 0.8F);
        shake(SHAKE_LIGHT, SHAKE_TICKS);
    }

    private void dropSeal(ServerLevel server) {
        sealDropped = true;
        if (!ECCalamityHeart.Config.values().fury().seal() || !CalamitySeal.available()) {
            sealHeld = 0;
            return;
        }
        sealHeld = standingMask();
        if (sealHeld == 0) {
            return;
        }
        Component line = Component.translatable("message.essentialcraft5.calamity_heart.sealed");
        for (ServerPlayer player : bossRoster().online()) {
            // 附魔台字符粒子 count 填 0 时，速度就是起点的偏移，粒子飞向这一点
            for (int i = 0; i < 24; i++) {
                double angle = Math.PI * 2D * i / 24D;
                server.sendParticles(player, ParticleTypes.ENCHANT, true, player.getX(), player.getY() + 1.2D, player.getZ(), 0,
                        Math.cos(angle) * 3D, 0.5D + (i % 3) * 0.5D, Math.sin(angle) * 3D, 1D);
            }
            player.displayClientMessage(line, true);
        }
        server.playSound(null, getX(), getY(), getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.HOSTILE, 3F, 0.5F);
        holdSeal(server);
    }

    // 全解了也续：客户端照样要显示四处已解
    private void holdSeal(ServerLevel server) {
        if (!sealDropped || !ECCalamityHeart.Config.values().fury().seal()) {
            return;
        }
        int mask = sealMask();
        long now = CalamitySeal.now(server.getServer());
        for (ServerPlayer player : bossRoster().online()) {
            CalamitySeal.hold(player, getUUID(), mask, now);
        }
    }

    void banner(int id, int color) {
        S2CBossFxPacket.send(bossRoster().online(), S2CBossFxPacket.of(S2CBossFxPacket.BANNER, this, id, color));
    }

    public void shake(float strength, int ticks) {
        S2CBossFxPacket.send(bossRoster().online(), S2CBossFxPacket.of(S2CBossFxPacket.SHAKE, this, strength, Math.min(20, ticks)));
    }

    private void sendSkyToNewcomers() {
        if (introActive() && introElapsed <= introAt(INTRO_SKY_AT)) {
            return;
        }
        List<ServerPlayer> fresh = new ArrayList<>();
        for (ServerPlayer player : bossRoster().online()) {
            if (fxSeen.add(player.getUUID())) {
                fresh.add(player);
            }
        }
        if (fresh.isEmpty()) {
            return;
        }
        S2CBossFxPacket.send(fresh, S2CBossFxPacket.of(S2CBossFxPacket.SKY_DIM, this, SKY_DIM_STRENGTH, (float) mainAspect().color()));
        if (collapsing()) {
            S2CBossFxPacket.send(fresh, S2CBossFxPacket.of(S2CBossFxPacket.COLLAPSE, this, COLLAPSE_STRENGTH, (float) COLLAPSE_COLOR));
        }
    }

    public int skyRecipients() {
        return fxSeen.size();
    }

    private void clearFx() {
        List<ServerPlayer> online = bossRoster().online();
        S2CBossFxPacket.send(online, S2CBossFxPacket.of(S2CBossFxPacket.SKY_DIM, this, 0F, (float) mainAspect().color()));
        S2CBossFxPacket.send(online, S2CBossFxPacket.of(S2CBossFxPacket.BLACKOUT, this, 0F, (float) CalamityHeartSkills.BLACKOUT_COLOR));
        S2CBossFxPacket.send(online, S2CBossFxPacket.of(S2CBossFxPacket.COLLAPSE, this, 0F, (float) COLLAPSE_COLOR));
        fxSeen.clear();
    }

    @Override
    public void onFighterLeft(UUID player, @Nullable ServerPlayer online) {
        fxSeen.remove(player);
        CalamitySeal.release(getUUID(), player);
        if (online != null && !online.hasDisconnected()) {
            S2CBossFxPacket.send(online, S2CBossFxPacket.of(S2CBossFxPacket.SKY_DIM, this, 0F, (float) mainAspect().color()));
            S2CBossFxPacket.send(online, S2CBossFxPacket.of(S2CBossFxPacket.BLACKOUT, this, 0F, (float) CalamityHeartSkills.BLACKOUT_COLOR));
            S2CBossFxPacket.send(online, S2CBossFxPacket.of(S2CBossFxPacket.COLLAPSE, this, 0F, (float) COLLAPSE_COLOR));
        }
    }

    void tell(String key) {
        Component line = Component.translatable(key);
        for (ServerPlayer player : bossRoster().online()) {
            player.displayClientMessage(line, true);
        }
    }

    static float[] rgb(int color) {
        return new float[]{((color >> 16) & 0xFF) / 255F, ((color >> 8) & 0xFF) / 255F, (color & 0xFF) / 255F};
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (!BossRules.unblockable(this, source) && (introActive() || dissipating() || phase() == Phase.SHIELD && !shieldOpen())) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public float guardFloor() {
        if (introActive() || dissipating() || phase() == Phase.SHIELD && !shieldOpen()) {
            return Float.POSITIVE_INFINITY;
        }
        if (phase() == Phase.SHIELD) {
            return (float) (getMaxHealth() * ECCalamityHeart.Config.values().fight().collapseThreshold());
        }
        return 0F;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && !BossRules.unblockable(this, source)) {
            ECCalamityHeart.Config.Fight f = ECCalamityHeart.Config.values().fight();
            if (phase() == Phase.COLLAPSE) {
                amount *= (float) f.collapseDamageTaken();
            } else if (phase() == Phase.SHIELD) {
                float floorHealth = (float) (getMaxHealth() * f.collapseThreshold());
                amount = Math.min(amount, getHealth() - floorHealth);
                if (!(amount > 0F)) {
                    return false;
                }
            }
        }
        return super.hurt(source, amount);
    }

    @Override
    public void handleDamageEvent(DamageSource source) {
        super.handleDamageEvent(source);
        if (level().isClientSide) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.flameforge.essentialcraft5.client.vfx.resolve.BodyHitFx.onHurt(this, source,
                    mainAspect().color()));
        }
    }

    @Override
    public void die(DamageSource source) {
        boolean wasDead = dead;
        super.die(source);
        if (wasDead || !dead || !(level() instanceof ServerLevel server)) {
            return;
        }
        heartSkills.cancelAll(server);
        CalamitySeal.releaseBoss(getUUID());
        clearFx();
        if (!defeatedByPlayers()) {
            // 不是参战的人打倒的（/kill、掉出世界，刚有人打过也一样）：照没打倒退还；契约已经结掉的什么都不做
            CalamityHeartContracts.fail(server, getUUID(), CalamityHeartContracts.Failure.NO_PLAYER_KILL);
        }
    }

    // 被别的东西直接删掉也按没打倒退还，卸载不算
    @Override
    public void onRemovedFromWorld() {
        super.onRemovedFromWorld();
        if (level() instanceof ServerLevel server) {
            heartSkills.cancelAll(server);
            CalamitySeal.releaseBoss(getUUID());
            RemovalReason reason = getRemovalReason();
            if (bound && reason != null && reason.shouldDestroy()) {
                CalamityHeartContracts.fail(server, getUUID(), CalamityHeartContracts.Failure.VANISHED);
            }
        }
        for (int i = 0; i < 4; i++) {
            pillars[i] = null;
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ECCalamityHeart.SOUND_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECCalamityHeart.SOUND_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECCalamityHeart.SOUND_DEATH.get();
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.HOSTILE;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean(TAG_BOUND, bound);
        if (summoner != null) {
            tag.putUUID(TAG_SUMMONER, summoner);
        }
        if (floor != null) {
            tag.put(TAG_FLOOR, NbtUtils.writeBlockPos(floor));
        }
        tag.putString(TAG_MAIN, mainAspect().key());
        ListTag list = new ListTag();
        for (int i = 0; i < 4; i++) {
            CompoundTag row = new CompoundTag();
            row.putFloat("health", pillarHealth[i]);
            if (pillarPos[i] != null) {
                row.put("pos", NbtUtils.writeBlockPos(pillarPos[i]));
            }
            list.add(row);
        }
        tag.put(TAG_PILLARS, list);
        tag.putByte(TAG_PHASE, (byte) phase().ordinal());
        tag.putInt(TAG_WINDOW, shieldWindow);
        tag.putInt(TAG_STAGE, collapseStage);
        tag.putInt(TAG_COLLAPSE, collapseTicks);
        tag.putInt(TAG_DISSIPATE, dissipate);
        tag.putInt(TAG_FIGHT, fightTicks);
        tag.putInt(TAG_COLLAPSE_CLOCK, collapseClock);
        tag.putInt(TAG_INTRO_TOTAL, introTotal);
        tag.putInt(TAG_INTRO, introElapsed);
        tag.putInt(TAG_SEAL, sealHeld);
        tag.putBoolean(TAG_SEAL_DROPPED, sealDropped);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        bound = tag.getBoolean(TAG_BOUND);
        summoner = tag.hasUUID(TAG_SUMMONER) ? tag.getUUID(TAG_SUMMONER) : null;
        floor = tag.contains(TAG_FLOOR, Tag.TAG_COMPOUND) ? NbtUtils.readBlockPos(tag.getCompound(TAG_FLOOR)) : null;
        Aspect main = Aspect.of(HoannaEvent.byName(tag.getString(TAG_MAIN).toLowerCase(Locale.ROOT)));
        entityData.set(DATA_MAIN, (byte) (main == null ? 0 : main.ordinal()));
        ListTag list = tag.getList(TAG_PILLARS, Tag.TAG_COMPOUND);
        for (int i = 0; i < 4; i++) {
            CompoundTag row = i < list.size() ? list.getCompound(i) : new CompoundTag();
            float health = row.getFloat("health");
            pillarHealth[i] = Float.isFinite(health) && health > 0F ? health : 0F;
            pillarPos[i] = row.contains("pos", Tag.TAG_COMPOUND) ? NbtUtils.readBlockPos(row.getCompound("pos")) : null;
            pillars[i] = null;
        }
        setPhase(Phase.byId(tag.getByte(TAG_PHASE)));
        shieldWindow = Math.max(0, tag.getInt(TAG_WINDOW));
        collapseStage = Mth.clamp(tag.getInt(TAG_STAGE), 0, 4);
        collapseTicks = Math.max(0, tag.getInt(TAG_COLLAPSE));
        dissipate = tag.contains(TAG_DISSIPATE, Tag.TAG_ANY_NUMERIC) ? Math.max(-1, tag.getInt(TAG_DISSIPATE)) : -1;
        fightTicks = Math.max(0, tag.getInt(TAG_FIGHT));
        collapseClock = Math.max(0, tag.getInt(TAG_COLLAPSE_CLOCK));
        // 旧档没有这几项：当没有演出，封印第一刻按还立着的灾柱落下
        introTotal = Math.max(0, tag.getInt(TAG_INTRO_TOTAL));
        introElapsed = Mth.clamp(tag.getInt(TAG_INTRO), 0, introTotal);
        sealHeld = tag.getInt(TAG_SEAL) & CalamitySeal.ALL;
        sealDropped = tag.getBoolean(TAG_SEAL_DROPPED);
        comboIn = -1;
        setFlag(FLAG_WINDOW, shieldWindow > 0);
        setFlag(FLAG_DISSIPATING, dissipate >= 0);
        setFlag(FLAG_BLACKOUT, false);
        fxSeen.clear();
    }
}
