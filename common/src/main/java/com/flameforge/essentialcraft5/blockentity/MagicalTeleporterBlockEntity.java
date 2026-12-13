package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.advancement.StructureFormedTrigger;
import com.flameforge.essentialcraft5.ambience.AmbienceParticles;
import com.flameforge.essentialcraft5.block.RedstonePulse;
import com.flameforge.essentialcraft5.client.render.SpellFx;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.item.BoundGemItem;
import com.flameforge.essentialcraft5.matrix.MatrixRank;
import com.flameforge.essentialcraft5.menu.MagicalTeleporterMenu;
import com.flameforge.essentialcraft5.mru.ECCorruption;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECHoannaPortal;
import com.flameforge.essentialcraft5.registry.ECVoidMachines;
import com.flameforge.essentialcraft5.structure.StructureCache;
import com.flameforge.essentialcraft5.teleport.ECTeleport;
import com.flameforge.essentialcraft5.util.ECLevels;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;

/**
 * 魔力传送器。对应原作 TileMagicalTeleporter。
 * <p>
 * 玩家视角：搭好结构（{@link ECVoidMachines#TELEPORTER_STRUCTURE}），0 号格放一颗连着 MRU 源的绑定宝石供能，1 号格放一颗绑在目的地方块上的绑定宝石；
 * 站到机器上面约 12.5 秒（{@code ticks_required} 刻），被传到那个方块的顶上。跨维度要存满 MRU。
 *
 * <h2>每刻（只在服务端）</h2>
 * <ol>
 *   <li>谁算站上去：脚所在格 = 机器正上方那格的真玩家（不是假玩家、不是旁观、活着）；每刻只查一次 1×2×1 的实体。记住 UUID，<b>换人进度清零</b>。</li>
 *   <li>要先离开再站上来：传送成功后落在另一台传送器上、或这次失败了，这名玩家得走下来一次才重新算（挂机站着不能当区块加载器，两台互为落点不来回送）。
 *       「落在另一台上」按落地后脚下那格认（另一台顶上铺了地毯、台阶也算）；落点是另一台上方的活板门、梯子这类人会穿过去掉下来的东西时，
 *       靠到达记录兜底：被送走后 {@value #ARRIVAL_GRACE} 刻内踩上<b>别的</b>传送器，也要先走下来一次（{@link #RECENT_ARRIVALS}）。</li>
 *   <li>骑着东西或身上有乘客：不蓄能，提示「下来才能传送」。</li>
 *   <li>有红石：进度冻结（原作有红石时整段不跑，进度留着）。</li>
 *   <li>1 号格宝石有目标、结构成形、跨维度时允许跨维度且目标维度存在、海纳尔开关（目的地是海纳尔、出发点不在海纳尔、开关关着就拒绝）——任一不满足进度清零。</li>
 *   <li>开始蓄能前（进度为 0 时）：站上去的人要能动<b>传送器自己那格</b>（{@link ECProtection#check} 三态，UNKNOWN 下一刻再试）——
 *       野外人人能用，放在领地里的只有有权限的人能用，免得谁都能站上去花机器主人的 MRU。</li>
 *   <li>MRU 不够费用：进度冻结（照原作，不清零）。</li>
 *   <li>进度 +1；目的地区块没完全加载就加一张 {@code PORTAL} 区域票（半径 1、300 刻自动过期、不存盘）；这次蓄能加过票以后，
 *       每 {@value #TICKET_REFRESH} 刻续一次（同一张票再加一次会刷新它的起算时刻），蓄能或等待一停就不再续，最多 300 刻后自动过期；
 *       目的地一直被别人加载着、这次又没加过票时不加。半径 1 时票等级 32，目的地那一区块完整加载，落点检查用到的格子都在里面；
 *       落点在世界边界外不加（免得为传不过去的地方加载甚至生成区块）。</li>
 *   <li>到点：先立即复查一次结构（每趟多扫 41 格；平时的缓存每 20 刻才复查，到点前不到 1 秒拆掉一块也能传），不成形就清零、不要求先走下来；
 *       再 {@link ECTeleport#check}（落点安全 + 落脚格、脚下格的三态权限）。区块还没加载 / 权限暂时给不出结论就最多再等 {@value #MAX_WAIT} 刻，
 *       超时算失败；不合格就不传、不扣；合格就 {@link ECTeleport#teleport}，传成以后清摔落距离、扣 MRU、进度清零、按配置漏腐化。</li>
 * </ol>
 * 费用（{@link #cost}）：跨维度 = 容量（要存满）；同维度 = {@code (int)(mru_usage × (|dx|+|dy|+|dz|) / 3)}，封顶容量，距离按传送器到宝石坐标（原作 L151~166）。
 *
 * <h2>和原作不同</h2>
 * <ul>
 *   <li>原作宝石有 NBT 没有 pos（铁砧改过名）时 {@code tpCoords[0]} 越界，方块实体 tick 崩；这里 {@link BoundGemItem#getTarget} 缺键返回 null，状态「1 号格没有绑好的宝石」。</li>
 *   <li>原作落点不查权限、不查安全（卡进方块窒息、掉进虚空或岩浆）、谁站上去都花主人的 MRU；这里见上面的规则（改玩法）。</li>
 *   <li>原作跨维度在主线程同步初始化维度、加载生成区块（按 1.12 行为推断）；这里临时票 + 等待，超时失败，绝不同步加载。</li>
 *   <li>原作进度不认人（A 站 200 刻离开、B 再站 50 刻就被传走）、两台互为落点时站着不动 12.5 秒会被送回去、骑乘 / 旁观 / 假玩家都能传（改玩法）。</li>
 *   <li>原作关掉跨维度时照样把人传到本维度的同坐标；这里直接拒绝。服主关了海纳尔之门也能传过去 → 照开关拒绝（改玩法）。</li>
 *   <li>原作两端都跑传送逻辑、每刻 40 格结构判定 × 2 端、满进度每刻约 300 个粒子、同一刻放 40 次烟花声、每刻新起一个矿车声；
 *       这里只在服务端、结构走 {@link StructureCache}、粒子每刻 ≤ {@value #MAX_PARTICLES} 个且离镜头 32 格以外不放、出发点到达点各一声、矿车声每 10 刻一次。</li>
 *   <li>原作漏斗能往 1 号格塞任何东西；这里两格都只收绑定宝石，漏斗只能抽 1 号格（原作的输出格）。</li>
 * </ul>
 * 混合端：同维度和跨维度两条路径上混合端发的 {@code PlayerTeleportEvent} 原因都是 UNKNOWN，按原因拦截的插件看不到（见 {@link ECTeleport} 类注释）。
 * <p>
 * 客户端：只在开始 / 停止蓄能、结构成形与否翻转时收一次方块更新（更新包里只有蓄能开始的时刻和成形标记，<b>不带物品栏</b>——1 号格宝石的坐标不发给附近的人），
 * 进度自己按时间算，粒子见 {@link #clientTick}。
 */
public class MagicalTeleporterBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.IntValue mruUsage;
        public static ModConfigSpec.IntValue ticksRequired;
        public static ModConfigSpec.BooleanValue allowDimensional;
        public static ModConfigSpec.BooleanValue generateCorruption;
        public static ModConfigSpec.IntValue maxCorruptionGen;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("magical_teleporter");
            maxMRU = builder.comment("MRU capacity; a teleport to another dimension costs a full tank.", "MRU 容量；跨维度传送一次要存满")
                    .defineInRange("max_mru", ECConfig.DEVICE_MAX_MRU * 10, 1, Integer.MAX_VALUE);
            mruUsage = builder.comment("Same-dimension cost: this × (|dx| + |dy| + |dz|) / 3, capped at max_mru.",
                            "同维度一次的费用：这个数 × 三轴距离之和 / 3，封顶 max_mru")
                    .defineInRange("mru_usage", 500, 0, Integer.MAX_VALUE);
            ticksRequired = builder.comment("Ticks a player has to stand on the teleporter.", "要在传送器上站多少刻")
                    .defineInRange("ticks_required", 250, 1, 72_000);
            allowDimensional = builder.comment("Allow teleporting to another dimension.", "允许跨维度传送")
                    .define("allow_dimensional", true);
            generateCorruption = builder.comment("Leak MRU corruption around the teleporter on each teleport.", "每传一次在传送器周围漏一点 MRU 腐化")
                    .define("generate_corruption", false);
            maxCorruptionGen = builder.comment("Upper bound of the corruption leaked per teleport (the original comment said per tick, but it ran once per teleport).",
                            "每传一次最多漏多少腐化（原作注释写「每刻」，实际每传一次算一次）")
                    .defineInRange("max_corruption_gen", 5, 0, 10_000);
            builder.pop();
        }
    }

    // 按序号同步，只往后加
    public enum Status {
        READY(0xFFFFFF),
        NO_DESTINATION(0xFF0000),
        INCOMPLETE(0xFF0000),
        POWERED(0xFFFF00),
        DIMENSION_DISABLED(0xFF0000),
        NO_DIMENSION(0xFF0000),
        HOANNA_CLOSED(0xFF0000),
        NO_MRU(0xFFFF00),
        RIDING(0xFFFF00),
        STEP_OFF(0xFFFF00),
        NO_ACCESS(0xFF0000),
        CHARGING(0x00FF00),
        WAITING(0xFFFF00),
        BLOCKED(0xFF0000),
        NO_FLOOR(0xFF0000),
        HAZARD(0xFF0000),
        DENIED(0xFF0000),
        OUT_OF_WORLD(0xFF0000),
        TIMED_OUT(0xFF0000),
        CANCELLED(0xFF0000),
        RANK_TOO_LOW(0xFF0000);

        private static final Status[] VALUES = values();

        public final int color;

        Status(int color) {
            this.color = color;
        }

        public MutableComponent label() {
            return Component.translatable("gui.essentialcraft5.magical_teleporter." + name().toLowerCase(Locale.ROOT));
        }

        public static Status byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : READY;
        }

        @Nullable
        public static Status of(ECTeleport.Result result) {
            return switch (result) {
                case BLOCKED -> BLOCKED;
                case NO_FLOOR -> NO_FLOOR;
                case HAZARD -> HAZARD;
                case DENIED -> DENIED;
                case OUT_OF_WORLD -> OUT_OF_WORLD;
                default -> null;
            };
        }
    }

    public static final int SLOT_SOURCE = 0;
    public static final int SLOT_DESTINATION = 1;
    public static final int SLOTS = 2;

    // 落点固定在一格，半径 1 就够
    public static final int TICKET_RADIUS = 1;
    public static final int TICKET_REFRESH = 200;
    public static final int MAX_WAIT = 100;
    public static final int ARRIVAL_GRACE = 100;
    private static final int ARRIVAL_TABLE_LIMIT = 256;
    public static final int PREVIEW_INTERVAL = 20;
    public static final int SOUND_INTERVAL = 10;
    public static final int MAX_PARTICLES = 12;
    public static final double PARTICLE_RANGE = 32D;

    private static final String TAG_FORMED = "formed";
    private static final String TAG_CHARGE_START = "charge_start";
    private static final DustParticleOptions MAGENTA_DUST = new DustParticleOptions(new Vector3f(1F, 0F, 1F), 1F);

    private final StructureCache structure = new StructureCache(ECVoidMachines.TELEPORTER_STRUCTURE);

    // 都不存盘：区块卸载、重进世界时站着的人本来就没了
    private int progress;
    @Nullable
    private UUID occupant;
    private final Set<UUID> mustLeave = new HashSet<>();
    @Nullable
    private Status lastFailure;
    @Nullable
    private Status hinted;
    private long lastTicket = Long.MIN_VALUE;
    private boolean ticketThisCharge;
    private int waited;
    private Status status = Status.NO_DESTINATION;
    // 状态不存盘：区块刚读进来、这台还没走过一刻时 status 是初始值，status() 按没人站着的情形现算
    private boolean ticked;
    private int preview;
    private long nextPreview;
    private int cost;

    private ItemStack cachedGem = ItemStack.EMPTY;
    @Nullable
    private Object cachedGemTag;
    @Nullable
    private GlobalPos cachedTarget;

    private boolean formed;
    private long chargeStart = -1L;

    @Nullable
    private Integer testMaxMRU;
    @Nullable
    private Integer testMruUsage;
    @Nullable
    private Integer testTicks;
    @Nullable
    private Boolean testAllowDimensional;
    private boolean testNoPreload;

    public MagicalTeleporterBlockEntity(BlockPos pos, BlockState state) {
        this(pos, state, new Capacity());
    }

    private MagicalTeleporterBlockEntity(BlockPos pos, BlockState state, Capacity capacity) {
        super(ECVoidMachines.MAGICAL_TELEPORTER_BE.get(), pos, state, capacity, SLOTS);
        capacity.owner = this;
    }

    // 调父类构造器时还不能引用 this，先建好再把自己挂上去，测试覆盖才能按台生效
    private static final class Capacity implements IntSupplier {
        @Nullable
        private MagicalTeleporterBlockEntity owner;

        @Override
        public int getAsInt() {
            return owner != null ? owner.maxMRU() : ECConfig.get(Config.maxMRU);
        }
    }

    public int maxMRU() {
        return testMaxMRU != null ? testMaxMRU : ECConfig.get(Config.maxMRU);
    }

    public int mruUsage() {
        return testMruUsage != null ? testMruUsage : ECConfig.get(Config.mruUsage);
    }

    public int ticksRequired() {
        return testTicks != null ? testTicks : ECConfig.get(Config.ticksRequired);
    }

    public boolean allowDimensional() {
        return testAllowDimensional != null ? testAllowDimensional : ECConfig.get(Config.allowDimensional);
    }

    // 只改这一台、不碰配置文件：服务端配置自动存盘，文件监视器会冲掉测试里设的值
    public void setTestOverrides(@Nullable Integer maxMRU, @Nullable Integer mruUsage, @Nullable Integer ticks,
                                 @Nullable Boolean allowDimensional, boolean noPreload) {
        testMaxMRU = maxMRU;
        testMruUsage = mruUsage;
        testTicks = ticks;
        testAllowDimensional = allowDimensional;
        testNoPreload = noPreload;
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return stack.getItem() instanceof BoundGemItem;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    @Override
    protected boolean isOutputSlot(int slot) {
        return slot == SLOT_DESTINATION;
    }

    // 1 号格宝石记着目的地坐标，不发给附近的人
    @Override
    protected boolean syncInventoryToClient() {
        return false;
    }

    @Override
    protected boolean syncBalanceToClient() {
        return false;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new MagicalTeleporterMenu(id, inventory, this);
    }

    // 同原作 getTPCost
    public static int cost(BlockPos from, BlockPos to, boolean crossDimension, int usage, int max) {
        if (crossDimension) {
            return max;
        }
        long sum = Math.abs((long) from.getX() - to.getX()) + Math.abs((long) from.getY() - to.getY()) + Math.abs((long) from.getZ() - to.getZ());
        double value = usage * (sum / 3D);
        return value >= max ? max : (int) value;
    }

    public int cost() {
        GlobalPos target = target();
        if (target == null || level == null) {
            return 0;
        }
        return cost(worldPosition, target.pos(), target.dimension() != level.dimension(), mruUsage(), maxMRU());
    }

    // 碰别的维度、传送玩家的刻整个挪到服务端刻末；检查、传送、扣 MRU、记到达一起挪，不会传了没扣或扣了没传
    @Override
    protected boolean deferTick() {
        GlobalPos target = target();
        if (target == null || level == null) {
            return false;
        }
        return target.dimension() != level.dimension() || progress >= ticksRequired() - 1;
    }

    @Override
    protected void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        long now = server.getGameTime();
        ticked = true;
        updateStructure(server);
        GlobalPos target = target();
        ServerLevel dest = target == null ? null : server.getServer().getLevel(target.dimension());
        cost = target == null ? 0 : cost(worldPosition, target.pos(), target.dimension() != server.dimension(), mruUsage(), maxMRU());
        if (now >= nextPreview) {
            nextPreview = now + PREVIEW_INTERVAL;
            preview = target == null || dest == null ? 0 : ECTeleport.check(null, dest, target.pos(), null).result().ordinal() + 1;
        }

        List<ServerPlayer> present = playersOnTop(server);
        mustLeave.removeIf(id -> present.stream().noneMatch(p -> p.getUUID().equals(id)));
        ServerPlayer player = pickOccupant(present);
        if (player == null) {
            occupant = null;
            lastFailure = null;
            hinted = null;
            resetProgress();
            status = idleStatus(server, target, dest, cost);
            return;
        }
        if (!player.getUUID().equals(occupant)) {
            occupant = player.getUUID();
            lastFailure = null;
            hinted = null;
            resetProgress();
        }
        if (justSentHere(server, occupant, now)) {
            mustLeave.add(occupant);
        }
        if (mustLeave.contains(occupant)) {
            resetProgress();
            status = lastFailure != null ? lastFailure : Status.STEP_OFF;
            return;
        }
        if (player.isPassenger() || player.isVehicle()) {
            resetProgress();
            setStatus(player, Status.RIDING);
            return;
        }
        if (RedstonePulse.isPowered(server, worldPosition)) {
            pauseCharge();
            setStatus(player, Status.POWERED);
            return;
        }
        Status problem = readiness(player, server, target, dest);
        if (problem != null) {
            resetProgress();
            setStatus(player, problem);
            return;
        }
        if (progress == 0) {
            ECProtection.Verdict access = ECProtection.check(player, server, worldPosition, this);
            if (access == ECProtection.Verdict.DENY) {
                setStatus(player, Status.NO_ACCESS);
                return;
            }
            if (access == ECProtection.Verdict.UNKNOWN) {
                setStatus(player, Status.WAITING);
                return;
            }
        }
        if (mru.getMRU() < cost) {
            pauseCharge();
            setStatus(player, Status.NO_MRU);
            return;
        }
        // readiness 已保证 target、dest 都不是 null
        BlockPos floor = target.pos();
        int ticks = ticksRequired();
        if (progress < ticks) {
            progress++;
            if (chargeStart < 0L) {
                chargeStart = now - progress;
                markClientDirty();
            }
            status = Status.CHARGING;
            hinted = null;
            preload(dest, floor, now);
            if (progress == 1 || progress % SOUND_INTERVAL == 0) {
                server.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.MINECART_RIDING, SoundSource.BLOCKS,
                        0.1F, 0.8F + (float) progress / ticks);
            }
            if (progress < ticks) {
                return;
            }
        }
        arrive(server, player, dest, floor, now);
    }

    private void arrive(ServerLevel server, ServerPlayer player, ServerLevel dest, BlockPos floor, long now) {
        if (waited == 0) {
            // 第一次到点时不管节流立即复查（checkNow 给不出结论时 formed() 沿用上次的结论）；不成形和平时一样清零，不要求先走下来
            structure.checkNow(server, worldPosition, Direction.NORTH);
            if (!structure.formed()) {
                resetProgress();
                setStatus(player, Status.INCOMPLETE);
                return;
            }
        }
        preload(dest, floor, now);
        ECTeleport.Check check = ECTeleport.check(player, dest, floor, this);
        if (check.result() == ECTeleport.Result.UNLOADED || check.result() == ECTeleport.Result.PENDING) {
            if (++waited > MAX_WAIT) {
                fail(player, Status.TIMED_OUT);
            } else {
                status = Status.WAITING;
            }
            return;
        }
        Status failure = Status.of(check.result());
        if (failure != null || check.landing() == null) {
            fail(player, failure != null ? failure : Status.CANCELLED);
            return;
        }
        Vec3 landing = check.landing();
        Vec3 departure = player.position();
        UUID id = player.getUUID();
        if (!ECTeleport.teleport(player, dest, landing, player.getYRot(), player.getXRot())) {
            fail(player, Status.CANCELLED);
            return;
        }
        player.resetFallDistance();
        mru.extractMRU(cost, true);
        if (ECConfig.get(Config.generateCorruption)) {
            ECCorruption.randomIncreaseAt(server, worldPosition, server.random, ECConfig.get(Config.maxCorruptionGen));
        }
        RandomSource random = server.random;
        server.playSound(null, departure.x, departure.y, departure.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR, SoundSource.BLOCKS,
                1F, 0.5F + random.nextFloat() * 0.5F);
        dest.playSound(null, landing.x, landing.y, landing.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.BLOCKS,
                1F, 0.5F + random.nextFloat() * 0.5F);
        // 人还留在这台上（落点就是它自己、或者别的模组把人留下了）也要先走下来，免得站着不动一直传
        mustLeave.add(id);
        // 按落地后脚下那格找另一台：落点方块就是它、或者它顶上铺了地毯 / 台阶（结构在它正上方那格不管放什么）
        BlockPos stand = BlockPos.containing(landing).below();
        if (ECLevels.loadedBlockEntity(dest, stand) instanceof MagicalTeleporterBlockEntity other && other != this) {
            other.requireStepOff(id);
        }
        rememberArrival(id, GlobalPos.of(server.dimension(), worldPosition), now);
        lastFailure = null;
        resetProgress();
        status = Status.READY;
    }

    private Status idleStatus(ServerLevel server, @Nullable GlobalPos target, @Nullable ServerLevel dest, int cost) {
        Status problem = readiness(null, server, target, dest);
        return problem != null ? problem
                : RedstonePulse.isPowered(server, worldPosition) ? Status.POWERED
                : mru.getMRU() < cost ? Status.NO_MRU : Status.READY;
    }

    private void fail(ServerPlayer player, Status failure) {
        mustLeave.add(player.getUUID());
        lastFailure = failure;
        resetProgress();
        setStatus(player, failure);
    }

    @Nullable
    private Status readiness(@Nullable ServerPlayer player, ServerLevel server, @Nullable GlobalPos target, @Nullable ServerLevel dest) {
        if (target == null) {
            return Status.NO_DESTINATION;
        }
        if (!structure.formed()) {
            return Status.INCOMPLETE;
        }
        boolean cross = target.dimension() != server.dimension();
        if (cross && !allowDimensional()) {
            return Status.DIMENSION_DISABLED;
        }
        if (dest == null) {
            return Status.NO_DIMENSION;
        }
        if (cross && player != null && !player.canChangeDimensions(server, dest)) {
            return Status.CANCELLED;
        }
        // 开关只挡从外面进海纳尔，从海纳尔往外传照常，同海纳尔之门
        if (ECHoanna.isHoanna(dest) && !ECHoanna.isHoanna(server) && !ECHoannaPortal.Config.portalEnabled()) {
            return Status.HOANNA_CLOSED;
        }
        // 矩阵阶的门同样只挡从外面进海纳尔，只看站着的那个人（没人站时不判）
        if (player != null && ECHoanna.isHoanna(dest) && !ECHoanna.isHoanna(server) && !MatrixRank.mayEnterHoanna(player)) {
            return Status.RANK_TOO_LOW;
        }
        return null;
    }

    // 给测试在同一段同步代码里检查全局开关用
    public Status checkTarget(@Nullable ServerPlayer player) {
        if (!(level instanceof ServerLevel server)) {
            return Status.READY;
        }
        GlobalPos target = target();
        Status problem = readiness(player, server, target, target == null ? null : server.getServer().getLevel(target.dimension()));
        return problem != null ? problem : Status.READY;
    }

    private void updateStructure(ServerLevel server) {
        boolean was = structure.formed();
        structure.check(server, worldPosition, Direction.NORTH);
        boolean now = structure.formed();
        if (!was && now) {
            StructureFormedTrigger.triggerNearby(server, worldPosition, ECVoidMachines.TELEPORTER_STRUCTURE_ID, 0);
        }
        if (formed != now) {
            formed = now;
            markClientDirty();
        }
    }

    private List<ServerPlayer> playersOnTop(ServerLevel server) {
        BlockPos above = worldPosition.above();
        List<ServerPlayer> candidates;
        ServerPlayer seated = TEST_OCCUPANTS.isEmpty() ? null : TEST_OCCUPANTS.get(GlobalPos.of(server.dimension(), worldPosition));
        if (seated != null) {
            candidates = List.of(seated);
        } else {
            candidates = server.getEntitiesOfClass(ServerPlayer.class, new AABB(above).expandTowards(0D, 1D, 0D));
        }
        List<ServerPlayer> result = new ArrayList<>(candidates.size());
        for (ServerPlayer player : candidates) {
            if (ECProtection.isRealPlayer(player) && player.level() == server && player.isAlive() && !player.isSpectator()
                    && player.blockPosition().equals(above)) {
                result.add(player);
            }
        }
        return result;
    }

    @Nullable
    private ServerPlayer pickOccupant(List<ServerPlayer> present) {
        if (present.isEmpty()) {
            return null;
        }
        for (ServerPlayer player : present) {
            if (player.getUUID().equals(occupant)) {
                return player;
            }
        }
        return present.get(0);
    }

    // 票 300 刻过期，不续的话蓄能久了会卸载、下一刻再加载，来回存盘读盘
    private void preload(ServerLevel dest, BlockPos floor, long now) {
        if (testNoPreload || !dest.isInWorldBounds(floor) || !dest.getWorldBorder().isWithinBounds(floor)) {
            return;
        }
        if (ECLevels.isFullyLoaded(dest, floor) && !ticketThisCharge) {
            return;
        }
        if (lastTicket != Long.MIN_VALUE && now - lastTicket >= 0 && now - lastTicket < TICKET_REFRESH) {
            return;
        }
        // 同一张票（类型、等级、坐标都一样）再加一次只刷新起算时刻，就是续期
        dest.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(floor), TICKET_RADIUS, floor);
        lastTicket = now;
        ticketThisCharge = true;
    }

    private void resetProgress() {
        progress = 0;
        waited = 0;
        ticketThisCharge = false;
        pauseCharge();
    }

    private void pauseCharge() {
        if (chargeStart >= 0L) {
            chargeStart = -1L;
            markClientDirty();
        }
    }

    // 要先走下来不提示：刚被另一台送过来的人一落地就看到这句太吵，界面上看得到
    private void setStatus(ServerPlayer player, Status next) {
        status = next;
        if (next != Status.CHARGING && next != Status.READY && next != Status.STEP_OFF && next != Status.WAITING && hinted != next) {
            hinted = next;
            player.displayClientMessage(next == Status.RANK_TOO_LOW ? MatrixRank.gateMessage(player, MatrixRank.Gate.HOANNA_PORTAL)
                    : next.label().withStyle(style -> style.withColor(next.color)), true);
        }
    }

    @Nullable
    private GlobalPos target() {
        ItemStack gem = inventory.getStackInSlot(SLOT_DESTINATION);
        if (!(gem.getItem() instanceof BoundGemItem)) {
            cachedGem = ItemStack.EMPTY;
            cachedGemTag = null;
            cachedTarget = null;
            return null;
        }
        if (gem != cachedGem || StackData.identity(gem) != cachedGemTag) {
            cachedGem = gem;
            cachedGemTag = StackData.identity(gem);
            cachedTarget = BoundGemItem.getTarget(gem);
        }
        return cachedTarget;
    }

    public void requireStepOff(UUID player) {
        mustLeave.add(player);
    }

    private record Arrival(long time, GlobalPos from) {
    }

    // 落点是另一台上方的活板门、梯子或者水里时，人落地那一刻已经不在落点上，按脚下那格找不到那一台；
    // 那一台每刻又会把不在顶上的人从「要先走下来」里清掉，没法提前标记，所以在这里记下来。
    // 送他走的那一台不算。用慢降装置故意拖过时限仍然绕得过，但每趟都要扣 MRU、等满蓄能，不再加码。
    private static final Map<UUID, Arrival> RECENT_ARRIVALS = new ConcurrentHashMap<>();

    private static void rememberArrival(UUID player, GlobalPos from, long now) {
        if (RECENT_ARRIVALS.size() >= ARRIVAL_TABLE_LIMIT) {
            RECENT_ARRIVALS.values().removeIf(arrival -> now - arrival.time() > ARRIVAL_GRACE || now < arrival.time());
        }
        RECENT_ARRIVALS.put(player, new Arrival(now, from));
    }

    private boolean justSentHere(ServerLevel server, UUID player, long now) {
        if (RECENT_ARRIVALS.isEmpty()) {
            return false;
        }
        Arrival arrival = RECENT_ARRIVALS.get(player);
        if (arrival == null) {
            return false;
        }
        long age = now - arrival.time();
        if (age < 0 || age > ARRIVAL_GRACE) {
            RECENT_ARRIVALS.remove(player);
            return false;
        }
        if (arrival.from().equals(GlobalPos.of(server.dimension(), worldPosition))) {
            return false;
        }
        RECENT_ARRIVALS.remove(player);
        return true;
    }

    public static void forgetArrival(UUID player) {
        RECENT_ARRIVALS.remove(player);
    }

    // 原作 REDSTONE 粒子参数 (0, 0, 1)：1.12 把红色 0 改成 1，实际是品红
    @Override
    protected void clientTick() {
        if (level == null) {
            return;
        }
        double cx = worldPosition.getX() + 0.5D;
        double cy = worldPosition.getY();
        double cz = worldPosition.getZ() + 0.5D;
        int showroom = SHOWROOM_CHARGE.isEmpty() ? -1 : SHOWROOM_CHARGE.getOrDefault(worldPosition, -1);
        boolean charging = showroom >= 0 || chargeStart >= 0L;
        if ((!formed && !charging) || !SpellFx.nearCamera(cx, cy + 1D, cz, PARTICLE_RANGE)) {
            return;
        }
        RandomSource random = level.random;
        if (formed && innerRotation % 4 == 0) {
            SpellFx.spawn(level, cx + (random.nextFloat() - random.nextFloat()) * 3F, cy + 1D,
                    cz + (random.nextFloat() - random.nextFloat()) * 3F, 0D, 2D, 0D);
        }
        if (!charging) {
            return;
        }
        int ticks = Math.max(1, ticksRequired());
        long shown = showroom >= 0 ? showroom : level.getGameTime() - chargeStart;
        int count = chargeParticles((int) Math.max(0L, Math.min(ticks, shown)), ticks);
        for (int i = 0; i < count; i++) {
            if ((i & 1) == 0) {
                AmbienceParticles.add(level, MAGENTA_DUST, cx + (random.nextFloat() - 0.5F) * 0.5F, cy + 1D + random.nextFloat() * 2D,
                        cz + (random.nextFloat() - 0.5F) * 0.5F, 0D, 0D, 0D);
            } else {
                double side = random.nextBoolean() ? 2D : -2D;
                double along = (random.nextFloat() - 0.5F) * 2D;
                boolean xAxis = random.nextBoolean();
                AmbienceParticles.add(level, MAGENTA_DUST, cx + (xAxis ? side : along), cy + 2D + random.nextFloat(),
                        cz + (xAxis ? along : side), 0D, 0D, 0D);
            }
        }
    }

    public static int chargeParticles(int progress, int ticks) {
        if (ticks <= 0) {
            return MAX_PARTICLES;
        }
        int clamped = Math.max(0, Math.min(ticks, progress));
        return Math.max(1, (int) Math.ceil((double) MAX_PARTICLES * clamped / ticks));
    }

    public StructureCache structure() {
        return structure;
    }

    public boolean isFormed() {
        return formed;
    }

    public int progress() {
        return progress;
    }

    public Status status() {
        if (!ticked && level instanceof ServerLevel server) {
            GlobalPos target = target();
            return idleStatus(server, target, target == null ? null : server.getServer().getLevel(target.dimension()), cost());
        }
        return status;
    }

    @Nullable
    public ECTeleport.Result preview() {
        return preview == 0 ? null : ECTeleport.Result.byId(preview - 1);
    }

    public int previewId() {
        return preview;
    }

    public int currentCost() {
        return cost;
    }

    public boolean targetsOtherDimension() {
        GlobalPos target = target();
        return target != null && level != null && target.dimension() != level.dimension();
    }

    public boolean mustStepOff(UUID player) {
        return mustLeave.contains(player);
    }

    public long chargeStart() {
        return chargeStart;
    }

    /** 柱顶往中间打的电弧伸到两格外、三格高，渲染范围包住整个结构 */
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(2.5D, 0D, 2.5D).expandTowards(0D, 3D, 0D);
    }

    public float clientChargeProgress() {
        if (level == null) {
            return -1F;
        }
        int showroom = SHOWROOM_CHARGE.isEmpty() ? -1 : SHOWROOM_CHARGE.getOrDefault(worldPosition, -1);
        if (showroom < 0 && chargeStart < 0L) {
            return -1F;
        }
        long shown = showroom >= 0 ? showroom : level.getGameTime() - chargeStart;
        return Math.max(0F, Math.min(1F, shown / (float) Math.max(1, ticksRequired())));
    }

    @Nullable
    public BlockPos mismatchOffset() {
        return structure.mismatch() == null ? null : structure.mismatch().offset();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        structure.save(tag);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        structure.load(tag);
        // 下面两个只在更新包里（客户端）；存档里没有
        if (tag.contains(TAG_FORMED, Tag.TAG_BYTE)) {
            formed = tag.getBoolean(TAG_FORMED);
        }
        if (tag.contains(TAG_CHARGE_START, Tag.TAG_LONG)) {
            chargeStart = tag.getLong(TAG_CHARGE_START);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putBoolean(TAG_FORMED, formed);
        tag.putLong(TAG_CHARGE_START, chargeStart);
        return tag;
    }

    // GameTest 的测试玩家不在世界实体表里，实体查询找不到它
    private static final Map<GlobalPos, ServerPlayer> TEST_OCCUPANTS = new HashMap<>();

    // 用完一定要摘；脚所在格、旁观这些规则照查，玩家要先挪到机器顶上
    public static void setTestOccupant(ServerLevel level, BlockPos pos, @Nullable ServerPlayer player) {
        GlobalPos key = GlobalPos.of(level.dimension(), pos.immutable());
        if (player == null) {
            TEST_OCCUPANTS.remove(key);
        } else {
            TEST_OCCUPANTS.put(key, player);
        }
    }

    private static final Map<BlockPos, Integer> SHOWROOM_CHARGE = new HashMap<>();

    public static void setShowroomCharging(BlockPos pos, int progress) {
        SHOWROOM_CHARGE.put(pos.immutable(), Math.max(0, progress));
    }

    public static void clearShowroomCharging() {
        SHOWROOM_CHARGE.clear();
    }
}
