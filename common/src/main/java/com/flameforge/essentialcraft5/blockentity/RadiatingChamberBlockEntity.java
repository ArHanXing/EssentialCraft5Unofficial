package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.ambience.MachineAmbiences;
import com.flameforge.essentialcraft5.ambience.MachineAmbience;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.menu.RadiatingChamberMenu;
import com.flameforge.essentialcraft5.mru.ECCorruption;
import com.flameforge.essentialcraft5.recipe.PositionalInsertRule;
import com.flameforge.essentialcraft5.recipe.RadiatingChamberRecipe;
import com.flameforge.essentialcraft5.registry.ECRadiatingChamber;
import com.flameforge.essentialcraft5.registry.ECRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

// 每 tick 按当前平衡值选配方，换了配方进度清零：原作只在开始时挑，平衡值拉到混沌区，出来的还是旧配方的东西。
// 原作按注册顺序取第一条，RecipeManager 没有稳定顺序：自带配方区间写成不重叠，数据包加了重叠的按配方 ID 取第一条。
// 输出放不下停在原处（原作清零）；合并要求数据组件一致；进度连同配方 ID 存盘，原作不存，投影要从头做 1 万 tick。
// 上、下格只有一个带目标平衡值的故障核心、另一格空着时走 GlitchyCoreDecoder；Status 只往末尾加。
public class RadiatingChamberBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.DoubleValue mruUsage;
        public static ModConfigSpec.BooleanValue generateCorruption;
        public static ModConfigSpec.IntValue maxCorruptionGen;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("radiating_chamber");
            maxMRU = builder.defineInRange("max_mru", ECConfig.DEVICE_MAX_MRU, 1, Integer.MAX_VALUE);
            mruUsage = builder.comment("MRU used per working tick = this × the recipe's cost modifier (rounded down).",
                            "工作时每 tick 耗能 = 这个值 × 配方的耗能倍率（向下取整）")
                    .defineInRange("mru_usage_modifier", 1D, 0D, 1_000_000D);
            generateCorruption = builder.comment("Whether the chamber leaks MRU into nearby MRUCUs while working.",
                            "工作时是否向附近的 MRU 聚集体泄漏 MRU")
                    .define("generate_corruption", true);
            maxCorruptionGen = builder.comment("Max MRU leaked per working tick (a random amount from 0 to this).",
                            "每个工作 tick 最多泄漏多少 MRU（在 0 到这个值之间随机）")
                    .defineInRange("max_corruption_gen", 1, 0, 10000);
            builder.pop();
        }
    }

    public enum Status {
        IDLE(0xFFFFFF),
        WORKING(0x00FF00),
        WRONG_BALANCE(0xFFFF00),
        NO_MRU(0xFFFF00),
        OUTPUT_FULL(0xFF0000),
        POWERED(0xFF0000),
        DECODING(0x00FF00),
        DECODE_BALANCE(0xFFFF00),
        LOCATING(0x00FF00);

        private static final Status[] VALUES = values();

        // 字色：红色要玩家处理，黄色是暂时条件不够，绿色正常；和绑定宝石状态的配色一致
        public final int color;

        Status(int color) {
            this.color = color;
        }

        public MutableComponent label() {
            return Component.translatable("gui.essentialcraft5.radiating_chamber." + name().toLowerCase(Locale.ROOT));
        }

        public static Status byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : IDLE;
        }
    }

    public static final int SLOT_GEM = 0;
    public static final int SLOT_TOP = 1;
    public static final int SLOT_BOTTOM = 2;
    public static final int SLOT_OUTPUT = 3;
    public static final int SLOTS = 4;

    public static final String TAG_PROGRESS = "progress";
    public static final String TAG_RECIPE = "recipe";
    public static final String TAG_LAST_RECIPE = "last_recipe";

    private int progress;
    @Nullable
    private ResourceLocation progressRecipe;
    @Nullable
    private ResourceLocation lastRecipe;

    @Nullable
    private RecipeHolder<RadiatingChamberRecipe> displayRecipe;
    private Status status = Status.IDLE;

    private List<RecipeHolder<RadiatingChamberRecipe>> candidates = List.of();
    @Nullable
    private RecipeManager seenRecipes;
    private final ItemStack[] seenStacks = {ItemStack.EMPTY, ItemStack.EMPTY};
    private final Object[] seenTags = new Object[2];
    private final boolean[] seenEmpty = {true, true};
    private final GlitchyCoreDecoder decoder = new GlitchyCoreDecoder();

    public RadiatingChamberBlockEntity(BlockPos pos, BlockState state) {
        super(ECRadiatingChamber.RADIATING_CHAMBER_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), SLOTS);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return slot != SLOT_OUTPUT && defaultSlotRule(slot, stack);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    @Override
    protected boolean isOutputSlot(int slot) {
        return slot == SLOT_OUTPUT;
    }

    // 原作什么都收：漏斗里两个空白投影时第二个进下格，配方要求下格为空，辐射仓停在空闲直到手动掏出来；玩家手放不受限。
    // 平手时照上一次出产物的配方放：铁锭在强化石、强化玻璃里放下格，在 MRU 磁体里放上格，不然漏斗供料的磁体线每轮卡一次。
    @Override
    protected boolean canAutomationInsert(int slot, ItemStack stack) {
        if (slot != SLOT_TOP && slot != SLOT_BOTTOM) {
            return super.canAutomationInsert(slot, stack);
        }
        if (level == null) {
            return false;
        }
        ItemStack[] grid = {inventory.getStackInSlot(SLOT_TOP), inventory.getStackInSlot(SLOT_BOTTOM)};
        return PositionalInsertRule.accepts(level.getRecipeManager().getAllRecipesFor(ECRecipes.RADIATING_CHAMBER.get()),
                grid, slot - SLOT_TOP, stack, lastRecipe);
    }

    // 原作按注册顺序取第一条；配方表没有稳定顺序，按 ID 排是为了结果可重复
    public static List<RecipeHolder<RadiatingChamberRecipe>> findCandidates(RecipeManager recipes, Level level,
                                                                          ItemStack top, ItemStack bottom) {
        if (top.isEmpty() && bottom.isEmpty()) {
            return List.of();
        }
        Container view = new SimpleContainer(top, bottom);
        return recipes.getAllRecipesFor(ECRecipes.RADIATING_CHAMBER.get()).stream()
                .filter(holder -> holder.value().matches(view, level))
                .sorted(Comparator.comparing(RecipeHolder::id))
                .toList();
    }

    @Nullable
    public static RecipeHolder<RadiatingChamberRecipe> pick(List<RecipeHolder<RadiatingChamberRecipe>> candidates, float balance) {
        for (RecipeHolder<RadiatingChamberRecipe> holder : candidates) {
            if (holder.value().acceptsBalance(balance)) {
                return holder;
            }
        }
        return null;
    }

    /**
     * 某条配方每个工作 tick 的耗能（原作 (int)(mruUsage × costModifier)，向下取整）。
     * 倍率是 float（JSON 里的 0.7 读进来是 0.699999988），先还原成写的十进制值；再按相对容差取整，
     * 免得 0.57 × 100 = 56.999… 取整成 56。默认配置下结果和原作一样。
     */
    public static int costPerTick(RadiatingChamberRecipe recipe) {
        double raw = ECConfig.get(Config.mruUsage) * Double.parseDouble(Float.toString(recipe.getCostModifier()));
        return Math.max(0, (int) Math.floor(raw * (1 + 1e-9)));
    }

    @Override
    protected void serverTick() {
        if (level == null) {
            return;
        }
        GlitchyCoreDecoder.Input decode = GlitchyCoreDecoder.input(inventory.getStackInSlot(SLOT_TOP), inventory.getStackInSlot(SLOT_BOTTOM));
        if (decode == null) {
            decoder.reset();
        } else {
            // 解码分支：不找配方，配方进度清掉（故障核心不是任何配方的原料，普通分支也会清）
            setProgress(0, null);
            displayRecipe = null;
            if (neighborPowered()) {
                decoder.track(decode);
                status = Status.POWERED;
            } else if (level instanceof ServerLevel server) {
                status = decoder.tick(this, server, decode);
            }
            return;
        }
        if (neighborPowered()) {
            status = Status.POWERED;
            // 停机时界面照样显示正在做的配方和进度（读档后第一 tick 也要填上）
            refreshCandidates();
            RecipeHolder<RadiatingChamberRecipe> shown = null;
            for (RecipeHolder<RadiatingChamberRecipe> candidate : candidates) {
                if (candidate.id().equals(progressRecipe)) {
                    shown = candidate;
                    break;
                }
            }
            if (shown == null) {
                shown = pick(candidates, mru.getBalance());
            }
            displayRecipe = shown != null ? shown : candidates.isEmpty() ? null : candidates.get(0);
            return;
        }
        refreshCandidates();
        RecipeHolder<RadiatingChamberRecipe> holder = pick(candidates, mru.getBalance());
        if (holder == null) {
            // 原作：原料拿走、或平衡值出了所有区间，进度清零
            setProgress(0, null);
            displayRecipe = candidates.isEmpty() ? null : candidates.get(0);
            status = candidates.isEmpty() ? Status.IDLE : Status.WRONG_BALANCE;
            return;
        }
        displayRecipe = holder;
        RadiatingChamberRecipe recipe = holder.value();
        if (!holder.id().equals(progressRecipe)) {
            // 修原作 bug：平衡值变了选中另一条配方时，旧配方的进度不能带过去
            setProgress(0, holder.id());
        }
        if (!canOutput(recipe.getResult())) {
            status = Status.OUTPUT_FULL;
            return;
        }
        int cost = costPerTick(recipe);
        if (mru.getMRU() < cost) {
            status = Status.NO_MRU;
            return;
        }
        status = Status.WORKING;
        mru.extractMRU(cost, true);
        if (ECConfig.get(Config.generateCorruption)) {
            ECCorruption.randomIncreaseAt(level, worldPosition, level.random, ECConfig.get(Config.maxCorruptionGen));
        }
        if (progress + 1 >= recipe.getMRU()) {
            craft(holder);
            setProgress(0, null);
        } else {
            setProgress(progress + 1, holder.id());
        }
    }

    private void refreshCandidates() {
        RecipeManager recipes = level.getRecipeManager();
        boolean changed = recipes != seenRecipes;
        for (int i = 0; i < 2; i++) {
            ItemStack stack = inventory.getStackInSlot(SLOT_TOP + i);
            // 引用变了是换了一堆；NBT 引用变了是物品被改了；原地 shrink 到 0 引用不变，要单独看是否为空
            if (stack != seenStacks[i] || StackData.identity(stack) != seenTags[i] || stack.isEmpty() != seenEmpty[i]) {
                seenStacks[i] = stack;
                seenTags[i] = StackData.identity(stack);
                seenEmpty[i] = stack.isEmpty();
                changed = true;
            }
        }
        if (changed) {
            seenRecipes = recipes;
            candidates = findCandidates(recipes, level, seenStacks[0], seenStacks[1]);
        }
    }

    private boolean canOutput(ItemStack result) {
        if (result.isEmpty()) {
            return false;
        }
        ItemStack out = inventory.getStackInSlot(SLOT_OUTPUT);
        if (out.isEmpty()) {
            return true;
        }
        int limit = Math.min(inventory.getSlotLimit(SLOT_OUTPUT), out.getMaxStackSize());
        return ItemStack.isSameItemSameComponents(out, result) && out.getCount() + result.getCount() <= limit;
    }

    private void craft(RecipeHolder<RadiatingChamberRecipe> holder) {
        RadiatingChamberRecipe recipe = holder.value();
        ItemStack top = inventory.getStackInSlot(SLOT_TOP);
        ItemStack bottom = inventory.getStackInSlot(SLOT_BOTTOM);
        ItemStack result = recipe.assemble(new SimpleContainer(top, bottom), level.registryAccess());
        ItemStack out = inventory.getStackInSlot(SLOT_OUTPUT);
        // 用 setStackInSlot 写回（不原地 grow），ItemStackHandler 才知道变了：存盘、客户端同步都靠它
        inventory.setStackInSlot(SLOT_OUTPUT, out.isEmpty() ? result : out.copyWithCount(out.getCount() + result.getCount()));
        // 原作两个原料槽各扣 1（空槽扣了等于没扣）
        inventory.extractItem(SLOT_TOP, 1, false);
        inventory.extractItem(SLOT_BOTTOM, 1, false);
        // 物品栏变了，上面已经标记存盘
        lastRecipe = holder.id();
    }

    private void setProgress(int value, @Nullable ResourceLocation recipe) {
        if (value != progress || (recipe == null ? progressRecipe != null : !recipe.equals(progressRecipe))) {
            progress = value;
            progressRecipe = recipe;
            // 耗能为 0 时 MRU 不变，基类不会标记存盘，这里自己标
            level.blockEntityChanged(worldPosition);
        }
    }

    public int getProgress() {
        return progress;
    }

    @Nullable
    public ResourceLocation getProgressRecipe() {
        return progressRecipe;
    }

    @Nullable
    public ResourceLocation getLastRecipe() {
        return lastRecipe;
    }

    @Nullable
    public RadiatingChamberRecipe getDisplayRecipe() {
        return displayRecipe == null ? null : displayRecipe.value();
    }

    @Nullable
    public ResourceLocation getDisplayRecipeId() {
        return displayRecipe == null ? null : displayRecipe.id();
    }

    public Status getStatus() {
        return status;
    }

    @Nullable
    public GlitchyCoreDecoder.View decodeView() {
        return decoder.view();
    }

    public int getDecodeProgress() {
        return decoder.progress();
    }

    public int getLocateSamples() {
        return decoder.locateSamples();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (progressRecipe != null && progress > 0) {
            tag.putInt(TAG_PROGRESS, progress);
            tag.putString(TAG_RECIPE, progressRecipe.toString());
        }
        if (lastRecipe != null) {
            tag.putString(TAG_LAST_RECIPE, lastRecipe.toString());
        }
        decoder.save(tag);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // 配方 ID 读回来先不解析：第一次 tick 选出的配方还是它，进度就接着算；换了（数据包删改）就清零
        ResourceLocation recipe = tag.contains(TAG_RECIPE, Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString(TAG_RECIPE)) : null;
        progress = recipe != null ? Math.max(0, tag.getInt(TAG_PROGRESS)) : 0;
        progressRecipe = recipe;
        // 只是漏斗的提示：配方被数据包删了也照样读回，用的时候在配方表里找不到就当没有
        lastRecipe = tag.contains(TAG_LAST_RECIPE, Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString(TAG_LAST_RECIPE)) : null;
        // 解码进度连同当时的输入（格子、目标平衡值）读回；第一刻输入对得上就接着解
        decoder.load(tag);
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new RadiatingChamberMenu(id, inventory, this);
    }

    @Override
    protected boolean ambientWorking() {
        return status == Status.WORKING;
    }

    @Override
    protected MachineAmbience.Profile ambience() {
        return MachineAmbiences.RADIATING;
    }
}
