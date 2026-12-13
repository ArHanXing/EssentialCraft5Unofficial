package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.block.AnimalSeparatorBlock;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.AnimalSeparatorMenu;
import com.flameforge.essentialcraft5.registry.ECSeparators;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// 和原作不同：只传动物，不传疣猪兽；落点放不下不传；红石上升沿 + 20 刻，每次最多 16 只，头顶挤满不再传。
// 一次脉冲要探的格子会超过每刻 16 格的探测预算，探不出来的留在窗口里下一刻续做
public class AnimalSeparatorBlockEntity extends MRUBlockEntity implements RedstonePulseReceiver {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.IntValue mruUsage;
        public static ModConfigSpec.DoubleValue radius;
        public static ModConfigSpec.DoubleValue ignoreRadius;
        public static ModConfigSpec.IntValue maxPerPulse;
        public static ModConfigSpec.IntValue pulseInterval;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("animal_separator");
            maxMRU = builder.defineInRange("max_mru", ECConfig.DEVICE_MAX_MRU, 1, Integer.MAX_VALUE);
            mruUsage = builder.comment("MRU used for each animal moved (capped at max_mru).",
                            "每传送一只动物消耗的 MRU（超过 max_mru 时按 max_mru 算）")
                    .defineInRange("mru_usage", 100, 0, Integer.MAX_VALUE);
            radius = builder.comment("Animals within this many blocks (a cube around the separator) are moved on top of it. Capped at 32 so one pulse stays a cheap entity search.",
                            "把这么多格以内（以机器为中心的立方体）的动物传到它头顶。上限 32：一次脉冲只做一次实体查询，范围太大会卡服")
                    .defineInRange("radius", 24D, 1D, 32D);
            ignoreRadius = builder.comment("Animals within this many blocks of the separator are left alone (never more than radius).",
                            "离机器这么多格以内的动物不动（大于 radius 时按 radius 算）")
                    .defineInRange("ignore_radius", 5D, 0D, 32D);
            maxPerPulse = builder.comment("At most this many animals are moved per redstone pulse.",
                            "每次红石脉冲最多传送几只")
                    .defineInRange("max_per_pulse", 16, 1, 64);
            // 下限 10：一次脉冲要查 49³（半径 32 时 65³）的实体，17³ 以上的查询至少隔 10 刻
            pulseInterval = builder.comment("Minimum ticks between two pulses; a pulse arriving earlier waits until then. At least 10: each pulse searches a large area for animals.",
                            "两次脉冲之间至少隔几刻；更早来的脉冲等到那时再执行。至少 10：每次脉冲都要在一大片范围里找动物")
                    .defineInRange("pulse_interval", 20, 10, 1200);
            builder.pop();
        }
    }

    public static final int SLOT_GEM = 0;
    // 名单本身不截断，窗口丢掉一只就往后补：按距离截断的话，近处一群都不能传时远处能传的永远轮不到
    public static final int MAX_CANDIDATES = 256;

    private final PulseGate gate = new PulseGate(() -> ECConfig.get(Config.pulseInterval));

    // 一次脉冲的进度不存盘：区块卸载就算这次做完了，同 PulseGate 的续做
    private final List<Animal> candidates = new ArrayList<>();
    private int nextCandidate;
    private final List<Animal> pending = new ArrayList<>();
    private boolean destinationUnknown;
    private int movedThisPulse;

    @Nullable
    private AABB testSearchClip;
    private int testMRUUsage = -1;
    private double testIgnoreRadius = -1D;
    private int testCandidateWindow = -1;

    public AnimalSeparatorBlockEntity(BlockPos pos, BlockState state) {
        super(ECSeparators.ANIMAL_SEPARATOR_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), 1);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return defaultSlotRule(slot, stack);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    // 渲染用不到物品栏，只走菜单同步
    @Override
    protected boolean syncInventoryToClient() {
        return false;
    }

    @Override
    public PulseGate pulseGate() {
        return gate;
    }

    public boolean separatesChildren() {
        return getBlockState().getBlock() instanceof AnimalSeparatorBlock block && block.separatesChildren();
    }

    // 不超过 MRU 上限，否则永远攒不够
    public int mruUsage() {
        int usage = testMRUUsage >= 0 ? testMRUUsage : ECConfig.get(Config.mruUsage);
        return Math.max(0, Math.min(usage, mru.getMaxMRU()));
    }

    public double radius() {
        return ECConfig.get(Config.radius);
    }

    public double ignoreRadius() {
        double ignore = testIgnoreRadius >= 0D ? testIgnoreRadius : ECConfig.get(Config.ignoreRadius);
        return Math.min(ignore, radius());
    }

    public int maxPerPulse() {
        return ECConfig.get(Config.maxPerPulse);
    }

    private int candidateWindow() {
        return testCandidateWindow > 0 ? testCandidateWindow : MAX_CANDIDATES;
    }

    public Vec3 destination() {
        return new Vec3(worldPosition.getX() + 0.5D, worldPosition.getY() + 1.0D, worldPosition.getZ() + 0.5D);
    }

    public AABB searchBox() {
        AABB box = new AABB(worldPosition).inflate(radius());
        return testSearchClip != null ? box.intersect(testSearchClip) : box;
    }

    // 至少包住机器正上方一格：ignore_radius 为 0 时框顶和顶上动物的碰撞箱底都在 y+1，intersects 是严格不等号，
    // 判成不相交，站在顶上的动物每次脉冲被原地重传、照扣 MRU
    public AABB ignoreBox() {
        return new AABB(worldPosition).inflate(ignoreRadius()).minmax(new AABB(worldPosition.above()));
    }

    public boolean ownerReady() {
        return switch (ECProtection.ownerState(this)) {
            case ONLINE -> true;
            case OFFLINE -> !ECProtection.Config.requireOwnerOnline();
            case NONE -> false;
        };
    }

    // 菜单同步的是序号 + 1，0 表示还没同步到
    public ECProtection.OwnerState displayedOwnerState() {
        ECProtection.OwnerState state = ECProtection.ownerState(this);
        if (state == ECProtection.OwnerState.OFFLINE && !ECProtection.Config.requireOwnerOnline()) {
            return ECProtection.OwnerState.ONLINE;
        }
        return state;
    }

    @Override
    public boolean onRedstonePulse(ServerLevel level, BlockState state) {
        clearPulse();
        if (!ownerReady()) {
            return false;
        }
        int usage = mruUsage();
        if (mru.getMRU() < usage) {
            return false;
        }
        boolean children = separatesChildren();
        AABB ignore = ignoreBox();
        UUID owner = ECProtection.actingOwner(this);
        List<Animal> found = level.getEntitiesOfClass(Animal.class, searchBox(), animal -> isCandidate(animal, children, ignore, owner));
        FitCache fits = new FitCache(level, destination());
        found.removeIf(animal -> !fits.test(animal));
        if (found.isEmpty()) {
            return false;
        }
        Vec3 center = Vec3.atCenterOf(worldPosition);
        found.sort(Comparator.comparingDouble(animal -> animal.distanceToSqr(center)));
        candidates.addAll(found);
        destinationUnknown = true;
        return work(level, fits);
    }

    @Override
    public boolean continuePulse(ServerLevel level, BlockState state) {
        if (!hasPulseWork()) {
            clearPulse();
            return false;
        }
        if (!ownerReady()) {
            clearPulse();
            return false;
        }
        return work(level, new FitCache(level, destination()));
    }

    private boolean hasPulseWork() {
        return !pending.isEmpty() || nextCandidate < candidates.size();
    }

    // fits 每刻新建：落点那一格下一刻可能就被放了方块
    private boolean work(ServerLevel level, FitCache fits) {
        int usage = mruUsage();
        int limit = maxPerPulse();
        int window = candidateWindow();
        Vec3 dest = destination();
        AABB search = searchBox();
        AABB ignore = ignoreBox();
        boolean children = separatesChildren();
        UUID owner = ECProtection.actingOwner(this);
        int crowdLimit = crowdLimit(level);
        int crowd = crowdLimit > 0 ? crowdAtDestination(level) : 0;
        int i = 0;
        while (true) {
            if (movedThisPulse >= limit || mru.getMRU() < usage || (crowdLimit > 0 && crowd >= crowdLimit)) {
                clearPulse();
                return false;
            }
            if (i >= pending.size()) {
                if (nextCandidate >= candidates.size() || pending.size() >= window) {
                    break;
                }
                pending.add(candidates.get(nextCandidate++));
            }
            Animal animal = pending.get(i);
            // 续做时它可能已经死了、跑出范围、被人拴上、换了维度，落点也可能被堵上了：每次重新过一遍条件
            if (animal.level() != level || !search.intersects(animal.getBoundingBox()) || !isCandidate(animal, children, ignore, owner)
                    || !fits.test(animal)) {
                pending.remove(i);
                continue;
            }
            if (destinationUnknown) {
                // 目的格等到有一只放得下才探：顶上压着方块、谁都放不下时，不以主人的名义对那块方块白发破坏事件
                ECProtection.Verdict top = ECProtection.checkAsOwner(this, worldPosition.above());
                if (top == ECProtection.Verdict.DENY) {
                    clearPulse();
                    return false;
                }
                if (top == ECProtection.Verdict.UNKNOWN) {
                    return true;
                }
                destinationUnknown = false;
            }
            ECProtection.Verdict verdict = ECProtection.checkAsOwner(this, animal.blockPosition());
            if (verdict == ECProtection.Verdict.UNKNOWN) {
                i++;
                continue;
            }
            pending.remove(i);
            if (verdict == ECProtection.Verdict.DENY) {
                continue;
            }
            if (usage > 0) {
                mru.extractMRU(usage, true);
            }
            animal.teleportTo(dest.x, dest.y, dest.z);
            animal.getNavigation().stop();
            animal.setDeltaMovement(Vec3.ZERO);
            animal.resetFallDistance();
            movedThisPulse++;
            crowd++;
        }
        if (!hasPulseWork()) {
            clearPulse();
            return false;
        }
        return true;
    }

    public static boolean isCandidate(Animal animal, boolean children, AABB ignore, @Nullable UUID owner) {
        return animal.isAlive()
                && !(animal instanceof Enemy)
                && animal.isBaby() == children
                && !animal.isPassenger()
                && !animal.isVehicle()
                && !ignore.intersects(animal.getBoundingBox())
                && !ECEntityRules.belongsToOther(animal, owner);
    }

    // 原版身边挤着多于 maxEntityCramming - 1 只别的生物才掉血，即一共 maxEntityCramming + 1 只；停在 - 1 留两只余量。
    // 挤压伤害的游戏规则关了时返回 0，不限
    private static int crowdLimit(Level level) {
        int cramming = level.getGameRules().getInt(GameRules.RULE_MAX_ENTITY_CRAMMING);
        return cramming > 0 ? Math.max(1, cramming - 1) : 0;
    }

    private int crowdAtDestination(Level level) {
        AABB box = new AABB(worldPosition.above()).expandTowards(0D, 1D, 0D);
        return level.getEntitiesOfClass(LivingEntity.class, box,
                entity -> entity.isAlive() && entity.isPushable() && !entity.isPassenger()).size();
    }

    // 按碰撞箱宽高缓存：落点固定，放不放得下只看宽高。只在同一刻里用，落点那一格下一刻可能就被放了方块。
    // 脚手架、细雪这类看实体状态的方块按这种体型第一只算
    private static final class FitCache {
        private final Level level;
        private final Vec3 dest;
        private final Map<Long, Boolean> results = new HashMap<>();

        FitCache(Level level, Vec3 dest) {
            this.level = level;
            this.dest = dest;
        }

        boolean test(Animal animal) {
            float width = animal.getBbWidth();
            float height = animal.getBbHeight();
            long key = ((long) Float.floatToIntBits(width) << 32) | (Float.floatToIntBits(height) & 0xFFFFFFFFL);
            return results.computeIfAbsent(key, k -> level.noCollision(animal, EntityDimensions.scalable(width, height).makeBoundingBox(dest)));
        }
    }

    private void clearPulse() {
        candidates.clear();
        nextCandidate = 0;
        pending.clear();
        destinationUnknown = false;
        movedThisPulse = 0;
    }

    @Override
    protected void serverTick() {
        // 续做被框架停掉（到了间隔结束）以后，别一直攥着那些实体
        if (hasPulseWork() && !gate.isContinuing()) {
            clearPulse();
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        clearPulse();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        gate.save(tag, "pulse");
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        gate.load(tag, "pulse");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new AnimalSeparatorMenu(id, inventory, this);
    }

    // GameTest 里别用 ConfigValue.set 改真配置，用下面这几个按台的覆盖值

    // 默认 24 格的范围会伸进旁边并行的测试里，把别人的动物传过来
    public void limitSearchForTest(@Nullable AABB clip) {
        this.testSearchClip = clip;
    }

    public void setMRUUsageForTest(int usage) {
        this.testMRUUsage = usage;
    }

    public void setIgnoreRadiusForTest(double radius) {
        this.testIgnoreRadius = radius;
    }

    public void setCandidateWindowForTest(int size) {
        this.testCandidateWindow = size;
    }
}
