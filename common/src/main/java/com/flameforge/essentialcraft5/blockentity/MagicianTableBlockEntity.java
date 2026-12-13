package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.ambience.MachineAmbiences;
import com.flameforge.essentialcraft5.ambience.MachineAmbience;
import com.flameforge.essentialcraft5.api.MagicianTableUpgrades;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.menu.MagicianTableMenu;
import com.flameforge.essentialcraft5.mru.ECCorruption;
import com.flameforge.essentialcraft5.recipe.ContainerInput;
import com.flameforge.essentialcraft5.recipe.MagicianTableRecipe;
import com.flameforge.essentialcraft5.recipe.PositionalInsertRule;
import com.flameforge.essentialcraft5.registry.ECMagicianTable;
import com.flameforge.essentialcraft5.registry.ECRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

// 配方只在物品栏变动、数据包重载后重查；做到一半换了配方进度清零，原作不清，能拿便宜原料白拿贵产物。
// 正在做的配方记注册名存盘：原作读档后靠总量猜配方，猜不中时进度不动，工作台卡死。
// MRU 小数部分累计着扣：原作每 tick 扣 (int)(系数)，元素核心、末影鳞合金等于白打折，倍率小于 1 时不耗 MRU。
// 输出槽不许放东西、合并时连数据组件一起比：原作能塞杂物堵住、合并丢 NBT；升级存物品本身，挖掉时一起掉。
public class MagicianTableBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.DoubleValue mruUsage;
        public static ModConfigSpec.BooleanValue generatesCorruption;
        public static ModConfigSpec.IntValue maxCorruptionGen;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("magician_table");
            maxMRU = builder.defineInRange("max_mru", ECConfig.DEVICE_MAX_MRU, 1, Integer.MAX_VALUE);
            mruUsage = builder.comment("MRU used per tick = this x the upgrade's speed factor (fractions are carried over).",
                            "每 tick 耗的 MRU = 这个值 × 升级的速度系数（小数部分累计着扣）")
                    .defineInRange("mru_usage_modifier", 1D, 0D, 1000D);
            generatesCorruption = builder.comment("Whether the table leaks MRU into nearby MRUCUs while working.",
                            "工作时是否向周围泄漏 MRU")
                    .define("generate_corruption", true);
            maxCorruptionGen = builder.comment("Max MRU leaked per working tick (a random amount from 0 to this).",
                            "工作时每 tick 最多泄漏多少 MRU（在 0 到这个值之间随机）")
                    .defineInRange("max_corruption_gen", 1, 0, 10000);
            builder.pop();
        }
    }

    public static final int SLOT_GEM = 0;
    public static final int SLOT_CENTER = 1;
    public static final int SLOT_TOP_LEFT = 2;
    public static final int SLOT_TOP_RIGHT = 3;
    public static final int SLOT_BOTTOM_LEFT = 4;
    public static final int SLOT_BOTTOM_RIGHT = 5;
    public static final int SLOT_OUTPUT = 6;
    public static final int SLOTS = 7;
    public static final int FIRST_INPUT = SLOT_CENTER;

    private static final String TAG_PROGRESS = "progress";
    private static final String TAG_DEBT = "mru_debt";
    private static final String TAG_RECIPE = "recipe";
    private static final String TAG_UPGRADE = "upgrade";
    private static final String TAG_LAST_RECIPE = "last_recipe";

    private double progress;
    private double mruDebt;
    private boolean workedThisTick;
    @Nullable
    private ResourceLocation activeRecipeId;
    @Nullable
    private ResourceLocation lastRecipeId;
    private ItemStack upgrade = ItemStack.EMPTY;

    private boolean inputsDirty = true;
    @Nullable
    private RecipeManager cachedManager;
    @Nullable
    private RecipeHolder<MagicianTableRecipe> cachedRecipe;

    public MagicianTableBlockEntity(BlockPos pos, BlockState state) {
        super(ECMagicianTable.MAGICIAN_TABLE_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), SLOTS);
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

    // 原作漏斗按槽号顺序塞，中心格满了就塞进四角、角料全堆进左上格，配方对不上，工作台卡死；玩家手放不受限。
    // 平手时照上一次出产物的配方放：MRU 碎片在 MRU 水晶里放中心、在灵魂碎片里放四角，不然漏斗供料的灵魂碎片线每轮卡一次。
    @Override
    protected boolean canAutomationInsert(int slot, ItemStack stack) {
        if (slot < FIRST_INPUT || slot >= FIRST_INPUT + MagicianTableRecipe.INPUTS) {
            return super.canAutomationInsert(slot, stack);
        }
        if (level == null) {
            return false;
        }
        ItemStack[] grid = new ItemStack[MagicianTableRecipe.INPUTS];
        for (int i = 0; i < grid.length; i++) {
            grid[i] = inventory.getStackInSlot(FIRST_INPUT + i);
        }
        return PositionalInsertRule.accepts(level.getRecipeManager().getAllRecipesFor(ECRecipes.MAGICIAN_TABLE.get()),
                grid, slot - FIRST_INPUT, stack, lastRecipeId);
    }

    // 物品栏每次变动（onContentsChanged）都会走到这里，借这个时机标记要重查配方
    @Override
    public void setChanged() {
        inputsDirty = true;
        super.setChanged();
    }

    @Override
    protected void serverTick() {
        workedThisTick = false;
        if (level == null) {
            return;
        }
        // 先查配方再看红石：界面要靠 cachedRecipe 显示停机时存着的进度（读档后第一 tick 也要填上）
        RecipeHolder<MagicianTableRecipe> holder = matchedRecipe();
        MagicianTableRecipe recipe = holder == null ? null : holder.value();
        if (neighborPowered()) {
            return;
        }
        // 原作两种情况都把进度清零：输入不再匹配任何配方；产物放不进输出槽
        if (recipe == null || !canOutput(recipe)) {
            clearProgress();
            return;
        }
        if (!holder.id().equals(activeRecipeId)) {
            clearProgress();
            activeRecipeId = holder.id();
            markSaved();
        }
        double speed = speedFactor();
        double cost = speed * ECConfig.get(Config.mruUsage) + mruDebt;
        int whole = (int) cost;
        if (mru.getMRU() < whole) {
            return;
        }
        progress += speed;
        workedThisTick = true;
        mruDebt = cost - whole;
        mru.extractMRU(whole, true);
        if (ECConfig.get(Config.generatesCorruption)) {
            ECCorruption.randomIncreaseAt(level, worldPosition, level.random, ECConfig.get(Config.maxCorruptionGen));
        }
        if (progress >= recipe.getMRU()) {
            craft(holder);
            clearProgress();
        }
        markSaved();
    }

    @Nullable
    private RecipeHolder<MagicianTableRecipe> matchedRecipe() {
        RecipeManager manager = level.getRecipeManager();
        // /reload 会换一个新的 RecipeManager，旧的配方对象随之作废
        if (inputsDirty || manager != cachedManager) {
            inputsDirty = false;
            cachedManager = manager;
            cachedRecipe = lookup(manager);
        }
        return cachedRecipe;
    }

    @Nullable
    private RecipeHolder<MagicianTableRecipe> lookup(RecipeManager manager) {
        ItemStack[] grid = new ItemStack[MagicianTableRecipe.INPUTS];
        boolean any = false;
        for (int i = 0; i < grid.length; i++) {
            grid[i] = inventory.getStackInSlot(FIRST_INPUT + i);
            any |= !grid[i].isEmpty();
        }
        // 全空不查：数据包里要是有五格全空的配方，工作台会凭空出货
        if (!any) {
            return null;
        }
        Container container = new SimpleContainer(grid);
        return manager.getRecipeFor(ECRecipes.MAGICIAN_TABLE.get(), ContainerInput.of(container), level, activeRecipeId)
                .orElse(null);
    }

    private Container inputContainer() {
        ItemStack[] grid = new ItemStack[MagicianTableRecipe.INPUTS];
        for (int i = 0; i < grid.length; i++) {
            grid[i] = inventory.getStackInSlot(FIRST_INPUT + i);
        }
        return new SimpleContainer(grid);
    }

    // 同调升阶、转移的产物带着中心那件的 NBT；算出来是空的（同调家族被关掉）就不开工
    private boolean canOutput(MagicianTableRecipe recipe) {
        ItemStack result = recipe.assemble(inputContainer(), level.registryAccess());
        if (result.isEmpty()) {
            return false;
        }
        ItemStack output = inventory.getStackInSlot(SLOT_OUTPUT);
        if (output.isEmpty()) {
            return true;
        }
        int limit = Math.min(output.getMaxStackSize(), inventory.getSlotLimit(SLOT_OUTPUT));
        return ItemStack.isSameItemSameComponents(output, result) && output.getCount() + result.getCount() <= limit;
    }

    // 产物要按扣料之前的输入拼；同调转移的旧件要留在角格，配方要留下的格子换成它、不扣
    private void craft(RecipeHolder<MagicianTableRecipe> holder) {
        MagicianTableRecipe recipe = holder.value();
        Container inputs = inputContainer();
        ItemStack result = recipe.assemble(inputs, level.registryAccess());
        ItemStack output = inventory.getStackInSlot(SLOT_OUTPUT);
        ItemStack placed;
        if (output.isEmpty()) {
            placed = result;
        } else {
            placed = output.copy();
            placed.grow(result.getCount());
        }
        // 扣料之前留一份五格的快照给 crafted 钩子（扣料会改格子里的物品）
        ItemStack[] before = new ItemStack[MagicianTableRecipe.INPUTS];
        for (int i = 0; i < before.length; i++) {
            before[i] = inputs.getItem(i).copy();
        }
        inventory.setStackInSlot(SLOT_OUTPUT, placed);
        for (int i = 0; i < MagicianTableRecipe.INPUTS; i++) {
            ItemStack stack = inventory.getStackInSlot(FIRST_INPUT + i);
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack keep = recipe.remainderAt(i, stack);
            if (keep != null) {
                inventory.setStackInSlot(FIRST_INPUT + i, keep);
            } else {
                inventory.extractItem(FIRST_INPUT + i, recipe.countAt(i), false);
            }
        }
        // 物品栏变了，上面已经标记存盘
        lastRecipeId = holder.id();
        recipe.crafted(new SimpleContainer(before), inventory.getStackInSlot(SLOT_OUTPUT));
        if (recipe instanceof com.flameforge.essentialcraft5.recipe.AttunementAscensionRecipe
                && level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            com.flameforge.essentialcraft5.item.attunement.AttunementShowcase.ascended(serverLevel, worldPosition, result);
        }
    }

    private void clearProgress() {
        if (progress != 0D || activeRecipeId != null) {
            progress = 0D;
            activeRecipeId = null;
            markSaved();
        }
    }

    // 不走 setChanged：进度每 tick 都在变，用不着每次通知邻居
    private void markSaved() {
        if (level != null) {
            level.blockEntityChanged(worldPosition);
        }
    }

    public ItemStack getUpgrade() {
        return upgrade;
    }

    public boolean hasUpgrade() {
        return !upgrade.isEmpty();
    }

    public double speedFactor() {
        return MagicianTableUpgrades.efficiency(upgrade);
    }

    // 只在服务端调；返回 true 时由调用方扣手里的物品
    public boolean installUpgrade(ItemStack stack) {
        if (hasUpgrade() || MagicianTableUpgrades.get(stack) == null) {
            return false;
        }
        upgrade = stack.copyWithCount(1);
        upgradeChanged();
        return true;
    }

    // 只在服务端调
    public ItemStack removeUpgrade() {
        ItemStack removed = upgrade;
        if (!removed.isEmpty()) {
            upgrade = ItemStack.EMPTY;
            upgradeChanged();
        }
        return removed;
    }

    private void upgradeChanged() {
        setChanged();
        // 客户端要靠它画工作台里的升级方块，立即同步（装卸是玩家操作，频率很低）
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void dropContents() {
        super.dropContents();
        if (level != null && !upgrade.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), upgrade);
            upgrade = ItemStack.EMPTY;
        }
    }

    public double getProgress() {
        return progress;
    }

    @Nullable
    public ResourceLocation getLastRecipe() {
        return lastRecipeId;
    }

    public int requiredProgress() {
        return activeRecipeId != null && cachedRecipe != null && activeRecipeId.equals(cachedRecipe.id())
                ? cachedRecipe.value().getMRU() : 0;
    }

    // 界面按 short 同步，所以乘 100
    public int speedPercent() {
        return (int) Math.round(speedFactor() * 100D);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble(TAG_PROGRESS, progress);
        tag.putDouble(TAG_DEBT, mruDebt);
        if (activeRecipeId != null) {
            tag.putString(TAG_RECIPE, activeRecipeId.toString());
        }
        if (lastRecipeId != null) {
            tag.putString(TAG_LAST_RECIPE, lastRecipeId.toString());
        }
        if (!upgrade.isEmpty()) {
            tag.put(TAG_UPGRADE, StackData.save(upgrade, registries));
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        progress = Math.max(0D, tag.getDouble(TAG_PROGRESS));
        mruDebt = Math.max(0D, Math.min(tag.getDouble(TAG_DEBT), 1D));
        activeRecipeId = tag.contains(TAG_RECIPE) ? ResourceLocation.tryParse(tag.getString(TAG_RECIPE)) : null;
        // 只是漏斗的提示：配方被数据包删了也照样读回，用的时候在配方表里找不到就当没有
        lastRecipeId = tag.contains(TAG_LAST_RECIPE, Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString(TAG_LAST_RECIPE)) : null;
        upgrade = tag.contains(TAG_UPGRADE) ? StackData.load(tag.getCompound(TAG_UPGRADE), registries) : ItemStack.EMPTY;
        inputsDirty = true;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new MagicianTableMenu(id, inventory, this);
    }

    @Override
    protected boolean ambientWorking() {
        return workedThisTick;
    }

    @Override
    protected MachineAmbience.Profile ambience() {
        return MachineAmbiences.MAGICIAN;
    }
}
