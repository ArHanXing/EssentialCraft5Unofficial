package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.ambience.MachineAmbience;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.MagicalCultivatorMenu;
import com.flameforge.essentialcraft5.mru.ECCorruption;
import com.flameforge.essentialcraft5.recipe.CultivatorRecipe;
import com.flameforge.essentialcraft5.registry.ECCultivator;
import com.flameforge.essentialcraft5.registry.ECMachineSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

// 种子格是样本、不消耗；种子换了物品或少于锁定株数就作废本轮，不退 MRU。
// 到点按最坏情况再看一次放不放得下（中途可能有人往输出格塞东西），放不下停在最后一刻，不攒待放、不往地上吐。
// 查水只读 5 格的流体状态，邻格区块没加载当没有，不改方块、不碰实体。
public class MagicalCultivatorBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.BooleanValue enabled;
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.DoubleValue timeMultiplier;
        public static ModConfigSpec.DoubleValue mruMultiplier;
        public static ModConfigSpec.DoubleValue bonemealTimeFactor;
        public static ModConfigSpec.BooleanValue genericCrops;
        public static ModConfigSpec.IntValue genericTicks;
        public static ModConfigSpec.IntValue genericMruPerPlant;
        public static ModConfigSpec.IntValue genericMaxPlants;
        public static ModConfigSpec.IntValue genericMaxItemsPerPlant;
        public static ModConfigSpec.BooleanValue generatesCorruption;
        public static ModConfigSpec.IntValue maxCorruptionGen;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("magical_cultivator");
            enabled = builder.comment("Whether magical cultivators work at all.", "魔力栽培器是否工作")
                    .define("enabled", true);
            maxMRU = builder.comment("MRU capacity.", "MRU 容量")
                    .defineInRange("max_mru", 10_000, 1, 100_000_000);
            timeMultiplier = builder.comment("Every recipe's round time is multiplied by this.", "所有配方的一轮时长乘以这个数")
                    .defineInRange("time_multiplier", 1.0D, 0.1D, 10.0D);
            mruMultiplier = builder.comment("Every recipe's MRU cost is multiplied by this.", "所有配方的 MRU 花费乘以这个数")
                    .defineInRange("mru_multiplier", 1.0D, 0.0D, 100.0D);
            bonemealTimeFactor = builder.comment("A round that used one bone meal takes this fraction of the normal time.",
                            "用了一份骨粉的那一轮，时长乘以这个数")
                    .defineInRange("bonemeal_time_factor", 0.5D, 0.1D, 1.0D);
            genericCrops = builder.comment("Crops from other mods (CropBlock subclasses that grow on plain farmland) without a recipe are grown from their own mature drops.",
                            "没有配方的别的模组作物（种得在普通耕地上的 CropBlock 子类）按它自己成熟时的掉落来种")
                    .define("generic_crops", true);
            genericTicks = builder.comment("Round time of the generic crop path, in ticks (20 ticks = 1 second).", "通用作物路线一轮多少 tick（20 tick = 1 秒）")
                    .defineInRange("generic_ticks", 2400, 20, 72_000);
            genericMruPerPlant = builder.comment("MRU per plant per round on the generic crop path.", "通用作物路线每株每轮多少 MRU")
                    .defineInRange("generic_mru_per_plant", 800, 0, 1_000_000);
            genericMaxPlants = builder.comment("Max plants on the generic crop path.", "通用作物路线最多几株")
                    .defineInRange("generic_max_plants", 16, 1, 64);
            genericMaxItemsPerPlant = builder.comment("Max items one plant yields on the generic crop path (extra drops are discarded).",
                            "通用作物路线每株最多出几件（多的丢掉）")
                    .defineInRange("generic_max_items_per_plant", 8, 1, 64);
            generatesCorruption = builder.comment("Whether the cultivator leaks MRU into nearby MRUCUs while working.", "工作时是否向周围泄漏 MRU")
                    .define("generate_corruption", true);
            maxCorruptionGen = builder.comment("Max MRU leaked per 20 working ticks (a random amount from 0 to this).",
                            "每工作 20 tick 最多泄漏多少 MRU（在 0 到这个值之间随机）")
                    .defineInRange("max_corruption_gen", 1, 0, 10_000);
            builder.pop();
        }
    }

    public enum Status {
        WORKING(0x00FF00),
        NO_SEED(0xFFFFFF),
        UNSUPPORTED(0xFF5555),
        NO_WATER(0xFFFF00),
        NO_MRU(0xFFFF00),
        OUTPUT_FULL(0xFFFF00),
        PAUSED(0xFF0000),
        DISABLED(0xFF0000);

        private static final Status[] VALUES = values();

        public final int color;

        Status(int color) {
            this.color = color;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public MutableComponent label() {
            return Component.translatable("gui.essentialcraft5.magical_cultivator.status." + key());
        }

        public MutableComponent hint() {
            return Component.translatable("gui.essentialcraft5.magical_cultivator.status." + key() + ".hint");
        }

        public static Status byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : NO_SEED;
        }
    }

    public static final int SLOT_GEM = 0;
    public static final int SLOT_SEED = 1;
    public static final int SLOT_WATER = 2;
    public static final int SLOT_BONEMEAL = 3;
    public static final int FIRST_OUTPUT = 4;
    public static final int OUTPUTS = CultivatorRecipe.OUTPUT_SLOTS;
    public static final int SLOTS = FIRST_OUTPUT + OUTPUTS;

    public static final int WATER_RECHECK = 100;
    private static final int LEAK_INTERVAL = 20;
    // 作物最大年龄 7，8 档正好一档一龄；跨档才发更新包，不每刻发
    public static final int RENDER_STAGES = 8;
    // 掉落的堆叠上限比按 64 估的小时会真塞不下，隔一阵再掷，不每刻掷 16 遍掉落表
    private static final int GENERIC_RETRY = 20;

    // 上方是日光玻璃顶，不算
    private static final Direction[] WATER_SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.DOWN};

    private static final String TAG_PROGRESS = "progress";
    private static final String TAG_ROUND_TICKS = "round_ticks";
    private static final String TAG_PLANTS = "plants";
    private static final String TAG_ROUND_COST = "round_cost";
    private static final String TAG_LOCKED = "locked_item";
    private static final String TAG_STAGE = "render_stage";
    private static final String TAG_RENDER_SEED = "render_seed";

    private static final DustParticleOptions GREEN_DUST = new DustParticleOptions(new Vector3f(0.45F, 0.95F, 0.4F), 0.7F);

    public static final MachineAmbience.Profile AMBIENCE = MachineAmbience.Profile.builder()
            .loop(ECMachineSounds.ARCANE_SHIMMER, 0.2F)
            .spark(2.5F, 1.0D, (level, x, y, z, random) -> level.addParticle(GREEN_DUST,
                    x + (random.nextDouble() - 0.5D) * 0.6D, y, z + (random.nextDouble() - 0.5D) * 0.6D, 0.0D, 0.02D, 0.0D))
            .build();

    // 掷表出过错的以后都当种不了，免得每轮白扣 MRU、日志刷屏
    private static final Set<Item> UNSUPPORTED_GENERIC = ConcurrentHashMap.newKeySet();

    private final CultivatorRecipe.Cache recipeCache = new CultivatorRecipe.Cache();

    @Nullable
    private Item lockedItem;
    private int lockedPlants;
    private int roundTicks;
    private long roundCost;
    private int progress;

    private Status status = Status.NO_SEED;
    private int displayPlants;
    private int displayTicks;

    private boolean waterDirty = true;
    private boolean waterCached;
    private long waterCheckedAt = Long.MIN_VALUE;

    private int leakCounter;
    private int renderStage = -1;
    private Item renderSeed = Items.AIR;
    private long genericRetryAt = Long.MIN_VALUE;

    @Nullable
    private Item eligibleItem;
    @Nullable
    private CropBlock eligibleCrop;
    @Nullable
    private CultivatorRecipe genericRecipe;
    @Nullable
    private Item genericRecipeItem;

    private boolean testGenericOnly;
    @Nullable
    private Predicate<ItemStack> testBlacklist;

    public MagicalCultivatorBlockEntity(BlockPos pos, BlockState state) {
        super(ECCultivator.MAGICAL_CULTIVATOR_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), SLOTS);
    }

    // 客户端菜单不知道配方表，种子格玩家这边不在这里判，漏斗那边更严
    public static boolean slotRule(int slot, ItemStack stack) {
        return switch (slot) {
            case SLOT_GEM -> defaultSlotRule(slot, stack);
            case SLOT_SEED -> true;
            case SLOT_WATER -> stack.is(Items.WATER_BUCKET);
            case SLOT_BONEMEAL -> stack.is(Items.BONE_MEAL);
            default -> false;
        };
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    @Override
    protected boolean canAutomationInsert(int slot, ItemStack stack) {
        if (slot == SLOT_SEED) {
            ItemStack present = inventory.getStackInSlot(SLOT_SEED);
            if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, stack)) {
                return false;
            }
            return level != null && plantable(stack);
        }
        return (slot == SLOT_WATER || slot == SLOT_BONEMEAL) && slotRule(slot, stack);
    }

    @Override
    protected boolean isOutputSlot(int slot) {
        return slot >= FIRST_OUTPUT && slot < SLOTS;
    }

    // 漏斗每抽一下输出格都会触发一次，物品栏不发；渲染只要样本种类，更新包里单带一个物品 id
    @Override
    protected boolean syncInventoryToClient() {
        return false;
    }

    @Override
    protected boolean syncBalanceToClient() {
        return false;
    }

    // 不查缓存：漏斗一会儿一种东西，用机器自己的缓存会来回刷
    public boolean plantable(ItemStack stack) {
        if (stack.isEmpty() || level == null) {
            return false;
        }
        if (!testGenericOnly && CultivatorRecipe.find(level.getRecipeManager(), stack) != null) {
            return true;
        }
        return genericAllowed(stack) && CultivatorRecipe.genericCropOf(stack) != null;
    }

    @Nullable
    public CultivatorRecipe recipeFor(ItemStack stack) {
        if (stack.isEmpty() || level == null) {
            return null;
        }
        if (!testGenericOnly) {
            CultivatorRecipe explicit = recipeCache.get(level, stack);
            if (explicit != null) {
                return explicit;
            }
        }
        CropBlock crop = genericCrop(stack);
        return crop == null ? null : genericRecipe(crop, stack.getItem());
    }

    private CultivatorRecipe genericRecipe(CropBlock crop, Item item) {
        int ticks = ECConfig.get(Config.genericTicks);
        int mruPerPlant = ECConfig.get(Config.genericMruPerPlant);
        int maxPlants = ECConfig.get(Config.genericMaxPlants);
        int maxItems = ECConfig.get(Config.genericMaxItemsPerPlant);
        CultivatorRecipe cached = genericRecipe;
        if (cached == null || genericRecipeItem != item || cached.genericCrop() != crop || cached.ticks() != ticks
                || cached.mruPerPlant() != mruPerPlant || cached.maxPlants() != maxPlants || cached.maxItemsPerPlant() != maxItems) {
            cached = CultivatorRecipe.generic(crop, item, ticks, mruPerPlant, maxPlants, maxItems);
            genericRecipe = cached;
            genericRecipeItem = item;
        }
        return cached;
    }

    @Nullable
    private CropBlock genericCrop(ItemStack stack) {
        if (!genericAllowed(stack)) {
            return null;
        }
        Item item = stack.getItem();
        if (item != eligibleItem) {
            eligibleItem = item;
            eligibleCrop = CultivatorRecipe.genericCropOf(stack);
        }
        return eligibleCrop;
    }

    private boolean genericAllowed(ItemStack stack) {
        if (!ECConfig.get(Config.genericCrops) || UNSUPPORTED_GENERIC.contains(stack.getItem())) {
            return false;
        }
        return testBlacklist != null ? !testBlacklist.test(stack) : !stack.is(ECCultivator.BLACKLIST);
    }

    public static long stepCost(long total, int ticks, int p) {
        if (total <= 0 || ticks <= 0) {
            return 0L;
        }
        return total * (p + 1) / ticks - total * p / ticks;
    }

    public static long roundCost(int mruPerPlant, int plants, double multiplier) {
        return Math.max(0L, Math.round((double) mruPerPlant * plants * multiplier));
    }

    public static int roundTicks(int recipeTicks, double timeMultiplier, boolean bonemeal, double bonemealFactor) {
        double ticks = Math.max(1L, Math.round(recipeTicks * timeMultiplier));
        if (bonemeal) {
            ticks = Math.round(ticks * bonemealFactor);
        }
        return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, (long) ticks));
    }

    public static boolean waterSourceAround(Level level, BlockPos pos) {
        for (Direction side : WATER_SIDES) {
            BlockPos at = pos.relative(side);
            if (!level.hasChunkAt(at)) {
                continue;
            }
            FluidState fluid = level.getFluidState(at);
            if (fluid.isSource() && fluid.is(FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }

    public void markWaterDirty() {
        waterDirty = true;
    }

    private boolean hasWater() {
        if (inventory.getStackInSlot(SLOT_WATER).is(Items.WATER_BUCKET)) {
            return true;
        }
        long now = level.getGameTime();
        if (waterDirty || now < waterCheckedAt || now - waterCheckedAt >= WATER_RECHECK) {
            waterCached = waterSourceAround(level, worldPosition);
            waterDirty = false;
            waterCheckedAt = now;
        }
        return waterCached;
    }

    @Override
    protected void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        tickRound(server);
        updateRenderStage();
        updateRenderSeed();
    }

    private void tickRound(ServerLevel server) {
        ItemStack seed = inventory.getStackInSlot(SLOT_SEED);
        if (lockedItem != null && (seed.isEmpty() || seed.getItem() != lockedItem || seed.getCount() < lockedPlants)) {
            resetRound();
        }
        CultivatorRecipe recipe = recipeFor(seed);
        updateDisplay(seed, recipe);
        if (neighborPowered()) {
            status = Status.PAUSED;
            return;
        }
        if (!ECConfig.get(Config.enabled)) {
            status = Status.DISABLED;
            return;
        }
        if (seed.isEmpty()) {
            status = Status.NO_SEED;
            return;
        }
        if (recipe == null) {
            // 数据包删了配方、黑名单加了它：手上这一轮也作废
            resetRound();
            status = Status.UNSUPPORTED;
            return;
        }
        if (recipe.needsWater() && !hasWater()) {
            status = Status.NO_WATER;
            return;
        }
        if (lockedItem == null && !startRound(seed, recipe)) {
            return;
        }
        if (progress < roundTicks) {
            long step = stepCost(roundCost, roundTicks, progress);
            if (step > mru.getMRU()) {
                status = Status.NO_MRU;
                return;
            }
            if (step > 0) {
                mru.extractMRU((int) step, true);
            }
            progress++;
            status = Status.WORKING;
            // 耗能为 0 时 MRU 不变，基类不会标记存盘，这里自己标
            level.blockEntityChanged(worldPosition);
            if (++leakCounter >= LEAK_INTERVAL) {
                leakCounter = 0;
                if (ECConfig.get(Config.generatesCorruption)) {
                    ECCorruption.randomIncreaseAt(server, worldPosition, server.random, ECConfig.get(Config.maxCorruptionGen));
                }
            }
        }
        if (progress >= roundTicks) {
            deliver(server, recipe);
        }
    }

    private boolean startRound(ItemStack seed, CultivatorRecipe recipe) {
        int plants = Math.min(seed.getCount(), recipe.maxPlants());
        if (plants < 1) {
            status = Status.NO_SEED;
            return false;
        }
        if (!worstCaseFits(recipe, plants)) {
            status = Status.OUTPUT_FULL;
            return false;
        }
        boolean bonemeal = recipe.bonemeal() && inventory.getStackInSlot(SLOT_BONEMEAL).is(Items.BONE_MEAL);
        int ticks = roundTicks(recipe.ticks(), ECConfig.get(Config.timeMultiplier), bonemeal, ECConfig.get(Config.bonemealTimeFactor));
        long cost = roundCost(recipe.mruPerPlant(), plants, ECConfig.get(Config.mruMultiplier));
        // 付不起第一刻就先不开（不然骨粉白吃、株数被锁死在没电的时候）
        if (stepCost(cost, ticks, 0) > mru.getMRU()) {
            status = Status.NO_MRU;
            return false;
        }
        if (bonemeal) {
            inventory.extractItem(SLOT_BONEMEAL, 1, false);
        }
        lockedItem = seed.getItem();
        lockedPlants = plants;
        roundTicks = ticks;
        roundCost = cost;
        progress = 0;
        leakCounter = 0;
        displayPlants = plants;
        displayTicks = ticks;
        level.blockEntityChanged(worldPosition);
        return true;
    }

    private void deliver(ServerLevel server, CultivatorRecipe recipe) {
        if (!worstCaseFits(recipe, lockedPlants)) {
            status = Status.OUTPUT_FULL;
            return;
        }
        List<ItemStack> products;
        if (recipe.isGeneric()) {
            long now = server.getGameTime();
            if (now < genericRetryAt && genericRetryAt - now <= GENERIC_RETRY) {
                status = Status.OUTPUT_FULL;
                return;
            }
            products = new ArrayList<>();
            Vec3 origin = Vec3.atCenterOf(worldPosition);
            try {
                for (int plant = 0; plant < lockedPlants; plant++) {
                    products.addAll(recipe.rollGenericPlant(server, origin, lockedItem));
                }
            } catch (RuntimeException e) {
                Item item = lockedItem;
                if (UNSUPPORTED_GENERIC.add(item)) {
                    EssentialCraft5.LOGGER.warn("[魔力栽培器] {} 的成熟掉落表掷不出来，这次开服不再种它：{}",
                            BuiltInRegistries.ITEM.getKey(item), e.toString());
                }
                eligibleItem = null;
                resetRound();
                status = Status.UNSUPPORTED;
                return;
            }
            products = merge(products);
            // 掉落的堆叠上限比按 64 估的小时（少见），可能真放不下：照样停在最后一刻，隔 GENERIC_RETRY 刻再掷
            if (!insertOutputs(products, true)) {
                genericRetryAt = now + GENERIC_RETRY;
                status = Status.OUTPUT_FULL;
                return;
            }
        } else {
            products = recipe.rollExplicit(server.random, lockedPlants);
        }
        insertOutputs(products, false);
        resetRound();
        status = Status.WORKING;
    }

    private void resetRound() {
        if (lockedItem != null || progress != 0) {
            lockedItem = null;
            lockedPlants = 0;
            roundTicks = 0;
            roundCost = 0L;
            progress = 0;
            if (level != null) {
                level.blockEntityChanged(worldPosition);
            }
        }
    }

    private void updateDisplay(ItemStack seed, @Nullable CultivatorRecipe recipe) {
        if (lockedItem != null) {
            displayPlants = lockedPlants;
            displayTicks = roundTicks;
        } else if (recipe != null) {
            displayPlants = Math.min(seed.getCount(), recipe.maxPlants());
            displayTicks = roundTicks(recipe.ticks(), ECConfig.get(Config.timeMultiplier), false, 1.0D);
        } else {
            displayPlants = 0;
            displayTicks = 0;
        }
    }

    private void updateRenderStage() {
        int stage = lockedItem == null || roundTicks <= 0 ? -1
                : Math.min(RENDER_STAGES - 1, (int) ((long) progress * RENDER_STAGES / roundTicks));
        if (stage != renderStage) {
            renderStage = stage;
            markClientDirty();
        }
    }

    private void updateRenderSeed() {
        Item seed = inventory.getStackInSlot(SLOT_SEED).getItem();
        if (seed != renderSeed) {
            renderSeed = seed;
            markClientDirty();
        }
    }

    private boolean worstCaseFits(CultivatorRecipe recipe, int plants) {
        if (recipe.isGeneric()) {
            int empty = 0;
            for (int slot = FIRST_OUTPUT; slot < SLOTS; slot++) {
                if (inventory.getStackInSlot(slot).isEmpty()) {
                    empty++;
                }
            }
            return empty >= recipe.genericSlotsNeeded(plants);
        }
        return insertOutputs(recipe.worstCase(plants), true);
    }

    // 输出格的槽位规则不让任何东西放进来，所以直接改格子，不走 insertItem
    private boolean insertOutputs(List<ItemStack> stacks, boolean simulate) {
        ItemStack[] slots = new ItemStack[OUTPUTS];
        for (int i = 0; i < OUTPUTS; i++) {
            slots[i] = inventory.getStackInSlot(FIRST_OUTPUT + i).copy();
        }
        boolean fits = true;
        for (ItemStack original : stacks) {
            ItemStack rest = original.copy();
            for (int i = 0; i < OUTPUTS && !rest.isEmpty(); i++) {
                ItemStack there = slots[i];
                if (!there.isEmpty() && ItemStack.isSameItemSameComponents(there, rest)) {
                    int move = Math.min(rest.getCount(), there.getMaxStackSize() - there.getCount());
                    if (move > 0) {
                        there.grow(move);
                        rest.shrink(move);
                    }
                }
            }
            for (int i = 0; i < OUTPUTS && !rest.isEmpty(); i++) {
                if (slots[i].isEmpty()) {
                    int move = Math.min(rest.getCount(), rest.getMaxStackSize());
                    slots[i] = rest.split(move);
                }
            }
            if (!rest.isEmpty()) {
                fits = false;
            }
        }
        if (!simulate) {
            for (int i = 0; i < OUTPUTS; i++) {
                if (!ItemStack.matches(slots[i], inventory.getStackInSlot(FIRST_OUTPUT + i))) {
                    inventory.setStackInSlot(FIRST_OUTPUT + i, slots[i]);
                }
            }
        }
        return fits;
    }

    private static List<ItemStack> merge(List<ItemStack> stacks) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack target = null;
            for (ItemStack existing : out) {
                if (ItemStack.isSameItemSameComponents(existing, stack)) {
                    target = existing;
                    break;
                }
            }
            if (target == null) {
                out.add(stack.copy());
            } else {
                target.grow(stack.getCount());
            }
        }
        List<ItemStack> split = new ArrayList<>();
        for (ItemStack stack : out) {
            CultivatorRecipe.split(split, stack.copyWithCount(1), stack.getCount());
        }
        return split;
    }

    public Status getStatus() {
        return status;
    }

    public int getProgress() {
        return progress;
    }

    public int getRoundTicks() {
        return roundTicks;
    }

    public int getLockedPlants() {
        return lockedPlants;
    }

    public long getRoundCost() {
        return roundCost;
    }

    public boolean inRound() {
        return lockedItem != null;
    }

    public int getDisplayPlants() {
        return displayPlants;
    }

    public int getDisplayTicks() {
        return displayTicks;
    }

    public int getRenderStage() {
        return renderStage;
    }

    public ItemStack getRenderSeed() {
        return new ItemStack(renderSeed);
    }

    public void setTestProgress(int p) {
        if (lockedItem != null) {
            progress = Math.max(0, Math.min(roundTicks, p));
        }
    }

    // 测试不改真数据包、真标签：GameTest 不碰共享状态
    public void setTestGenericOnly(Predicate<ItemStack> blacklist) {
        testGenericOnly = true;
        testBlacklist = blacklist;
        eligibleItem = null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ResourceLocation id = lockedItem == null ? null : BuiltInRegistries.ITEM.getKey(lockedItem);
        if (id != null) {
            tag.putString(TAG_LOCKED, id.toString());
            tag.putInt(TAG_PLANTS, lockedPlants);
            tag.putInt(TAG_ROUND_TICKS, roundTicks);
            tag.putLong(TAG_ROUND_COST, roundCost);
            tag.putInt(TAG_PROGRESS, progress);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        lockedItem = null;
        lockedPlants = 0;
        roundTicks = 0;
        roundCost = 0L;
        progress = 0;
        if (tag.contains(TAG_LOCKED)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString(TAG_LOCKED));
            Item item = id == null ? null : BuiltInRegistries.ITEM.get(id);
            int ticks = tag.getInt(TAG_ROUND_TICKS);
            int plants = tag.getInt(TAG_PLANTS);
            // 物品没了（模组卸掉）或数值坏了：当这一轮没开过
            if (item != null && item != Items.AIR && ticks > 0 && plants > 0) {
                lockedItem = item;
                lockedPlants = plants;
                roundTicks = ticks;
                roundCost = Math.max(0L, tag.getLong(TAG_ROUND_COST));
                progress = Math.max(0, Math.min(ticks, tag.getInt(TAG_PROGRESS)));
            }
        }
        // 只有客户端收到的更新包里有这个键（存档里没有，服务端每刻重算）
        if (tag.contains(TAG_STAGE)) {
            renderStage = tag.getInt(TAG_STAGE);
        }
        if (tag.contains(TAG_RENDER_SEED, Tag.TAG_STRING)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString(TAG_RENDER_SEED));
            Item item = id == null ? null : BuiltInRegistries.ITEM.get(id);
            renderSeed = item == null ? Items.AIR : item;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        // 更新包不带本轮的锁定值（客户端用不到），只带渲染档和样本种类（直接取格子里的，区块刚发过去时也对）
        tag.remove(TAG_LOCKED);
        tag.remove(TAG_PLANTS);
        tag.remove(TAG_ROUND_TICKS);
        tag.remove(TAG_ROUND_COST);
        tag.remove(TAG_PROGRESS);
        tag.putInt(TAG_STAGE, renderStage);
        ItemStack seed = inventory.getStackInSlot(SLOT_SEED);
        ResourceLocation seedId = seed.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(seed.getItem());
        tag.putString(TAG_RENDER_SEED, seedId == null ? "" : seedId.toString());
        return tag;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new MagicalCultivatorMenu(id, inventory, this);
    }

    @Override
    protected boolean ambientWorking() {
        return status == Status.WORKING;
    }

    @Override
    protected MachineAmbience.Profile ambience() {
        return AMBIENCE;
    }
}
