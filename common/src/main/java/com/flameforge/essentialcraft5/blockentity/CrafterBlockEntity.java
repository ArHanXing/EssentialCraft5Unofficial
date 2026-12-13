package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.item.CraftingFrameItem;
import com.flameforge.essentialcraft5.menu.CrafterMenu;
import com.flameforge.essentialcraft5.recipe.CrafterGrid;
import com.flameforge.essentialcraft5.recipe.CraftingPattern;
import com.flameforge.essentialcraft5.registry.ECCrafter;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

// 只动自己的物品栏、不碰世界，所以不需要主人：/setblock 放的、主人不在线的照样合成。产物放不下就不合成、不扣原料。
// 界面槽位直接改内部物品栏，Shift 点击原地并数量也不触发回调，所以手放的按上次核对的内容比出来
public class CrafterBlockEntity extends MRUBlockEntity implements RedstonePulseReceiver {

    public static final class Config {
        public static ModConfigSpec.IntValue pulseInterval;
        public static ModConfigSpec.IntValue assemblyLineCrafts;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("crafter");
            pulseInterval = builder.comment("Minimum ticks between two crafts (one craft per rising redstone edge).",
                            "两次合成之间至少隔多少刻（红石每从无到有一次合成一次）")
                    .defineInRange("pulse_interval", DEFAULT_PULSE_INTERVAL, 1, 200);
            assemblyLineCrafts = builder.comment("Research book step \"assembly line\": crafts in a row whose ingredients all came in through hoppers, pipes or Magical Mirrors (none put in by hand).",
                            "研究手册「产线」一步：连续多少次合成的原料全部由漏斗、管道或魔力镜送进来（没有一件是手放的）")
                    .defineInRange("assembly_line_crafts", DEFAULT_ASSEMBLY_LINE_CRAFTS, 1, 10_000);
            builder.pop();
        }
    }

    public static final int DEFAULT_PULSE_INTERVAL = 4;
    public static final int DEFAULT_ASSEMBLY_LINE_CRAFTS = 64;
    // 只由代码发，进度文件被数据包删掉时什么都不做
    public static final ResourceLocation GUIDE_ASSEMBLY_LINE = EssentialCraft5.id("guide/automation/assembly_line");
    public static final String GUIDE_CRITERION = "awarded_by_code";
    private static final String TAG_ASSEMBLY = "assembly_line";
    private static final String TAG_ASSEMBLY_CRAFTS = "crafts";
    private static final String TAG_ASSEMBLY_PENDING = "pending";
    private static final String TAG_ASSEMBLY_MANUAL = "manual";
    public static final int GRID_SLOTS = CraftingPattern.SIZE;
    public static final int SLOT_OUTPUT = 9;
    public static final int SLOT_FRAME = 10;
    public static final int SLOTS = 11;
    // 同原作 getInventoryStackLimit
    public static final int OUTPUT_LIMIT = 64;

    private final PulseGate gate = new PulseGate(CrafterBlockEntity::pulseInterval);
    private final CraftingPattern.Cache patternCache = new CraftingPattern.Cache();
    private final RecipeManager.CachedCheck<CraftingInput, CraftingRecipe> recipeCheck = RecipeManager.createCheck(RecipeType.CRAFTING);
    @Nullable
    private ItemStack[] missedGrid;
    @Nullable
    private RecipeManager missedManager;

    private int assemblyCrafts;
    private boolean assemblyPending;
    private final int[] manualCount = new int[GRID_SLOTS];
    // 不存盘：读档时取当时的内容
    private final ItemStack[] knownStack = new ItemStack[GRID_SLOTS];
    private final int[] knownCount = new int[GRID_SLOTS];

    public CrafterBlockEntity(BlockPos pos, BlockState state) {
        super(ECCrafter.CRAFTER_BE.get(), pos, state, () -> 0, SLOTS);
        Arrays.fill(knownStack, ItemStack.EMPTY);
    }

    private static int pulseInterval() {
        // 注册类的 init() 登记配置之前（理论上不会发生）按默认值
        return Config.pulseInterval == null ? DEFAULT_PULSE_INTERVAL : ECConfig.get(Config.pulseInterval);
    }

    public static int assemblyLineCrafts() {
        return Config.assemblyLineCrafts == null ? DEFAULT_ASSEMBLY_LINE_CRAFTS : ECConfig.get(Config.assemblyLineCrafts);
    }

    @Override
    protected boolean hasBoundGemSlot() {
        return false;
    }

    // 渲染用不到物品栏，只走菜单同步给开着界面的人
    @Override
    protected boolean syncInventoryToClient() {
        return false;
    }

    public CraftingPattern pattern() {
        return patternCache.get(inventory.getStackInSlot(SLOT_FRAME), level);
    }

    public CraftingPattern.State frameState() {
        return pattern().state();
    }

    public static boolean slotRule(int slot, ItemStack stack, CraftingPattern pattern) {
        if (stack.isEmpty()) {
            return false;
        }
        if (slot == SLOT_FRAME) {
            return stack.getItem() instanceof CraftingFrameItem;
        }
        if (slot < 0 || slot >= GRID_SLOTS) {
            return false;
        }
        return switch (pattern.state()) {
            // 没有配方拿合成框架当原料；拒掉它，Shift 点框架时才会进 10 号框架格，而不是落进空着的 0 号合成格
            case NONE -> !(stack.getItem() instanceof CraftingFrameItem);
            case VALID -> pattern.accepts(slot, stack);
            case INVALID -> false;
        };
    }

    // 槽位规则依赖框架格，所以客户端用自己框架格里那件、按客户端的配方表解析；MachineMenu.clientHandler 只收静态规则，用不上
    public static ItemStackHandler clientHandler(Level level) {
        CraftingPattern.Cache cache = new CraftingPattern.Cache();
        return new ItemStackHandler(SLOTS) {
            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return slotRule(slot, stack, cache.get(getStackInSlot(SLOT_FRAME), level));
            }
        };
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack, pattern());
    }

    @Override
    protected boolean canAutomationInsert(int slot, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (slot == SLOT_FRAME) {
            return inventory.getStackInSlot(SLOT_FRAME).isEmpty() && stack.getItem() instanceof CraftingFrameItem;
        }
        if (slot < 0 || slot >= GRID_SLOTS) {
            return false;
        }
        CraftingPattern pattern = pattern();
        return pattern.state() != CraftingPattern.State.INVALID && cachedBalancedCell(pattern, stack) == slot;
    }

    // NeoForge 的漏斗拿同一个物品对象对 11 个槽逐个 insertItem，每问一次都要把 9 格样板试一遍，所以全都没变就用上次的结果。
    // 9 格按对象 + 数量比，不在 onContentsChanged 里记版本号：MRUBlockEntity 没开这个钩子，原地改数量的代码也不经过它
    @Nullable
    private ItemStack balancedStack;
    @Nullable
    private Object balancedTag;
    @Nullable
    private CraftingPattern balancedPattern;
    private long balancedTime = Long.MIN_VALUE;
    private int balancedResult = -1;
    private final ItemStack[] balancedCells = new ItemStack[GRID_SLOTS];
    private final int[] balancedCounts = new int[GRID_SLOTS];

    private int cachedBalancedCell(CraftingPattern pattern, ItemStack stack) {
        long now = level == null ? Long.MIN_VALUE : level.getGameTime();
        if (stack == balancedStack && StackData.identity(stack) == balancedTag && pattern == balancedPattern && now == balancedTime && sameCellsAsBalanced()) {
            return balancedResult;
        }
        int result = balancedCell(pattern, stack);
        balancedStack = stack;
        balancedTag = StackData.identity(stack);
        balancedPattern = pattern;
        balancedTime = now;
        balancedResult = result;
        for (int i = 0; i < GRID_SLOTS; i++) {
            ItemStack cell = inventory.getStackInSlot(i);
            balancedCells[i] = cell;
            balancedCounts[i] = cell.getCount();
        }
        return result;
    }

    private boolean sameCellsAsBalanced() {
        for (int i = 0; i < GRID_SLOTS; i++) {
            ItemStack cell = inventory.getStackInSlot(i);
            if (cell != balancedCells[i] || cell.getCount() != balancedCounts[i]) {
                return false;
            }
        }
        return true;
    }

    // 没框架时只往已经有同种物品的格子补：原作什么都收，漏斗会全塞进 0 号格
    int balancedCell(CraftingPattern pattern, ItemStack stack) {
        int best = -1;
        int bestCount = Integer.MAX_VALUE;
        for (int i = 0; i < GRID_SLOTS; i++) {
            ItemStack cell = inventory.getStackInSlot(i);
            boolean wants;
            if (pattern.isValid()) {
                wants = pattern.accepts(i, stack) && (cell.isEmpty() || canStack(cell, stack));
            } else {
                wants = !cell.isEmpty() && canStack(cell, stack);
            }
            if (wants && cell.getCount() < bestCount) {
                best = i;
                bestCount = cell.getCount();
            }
        }
        return best;
    }

    private boolean canStack(ItemStack cell, ItemStack stack) {
        return ItemStack.isSameItemSameComponents(cell, stack)
                && cell.getCount() < Math.min(cell.getMaxStackSize(), inventory.getSlotLimit(0));
    }

    // 下方漏斗每刻都从 0 号往后问一遍；哈希样本靠 GhostSlots 按 NBT 内容缓存，不会每刻重算
    @Override
    protected boolean isOutputSlot(int slot) {
        if (slot == SLOT_OUTPUT) {
            return true;
        }
        if (slot < 0 || slot >= GRID_SLOTS) {
            return false;
        }
        CraftingPattern pattern = pattern();
        ItemStack cell = inventory.getStackInSlot(slot);
        return pattern.isValid() && !cell.isEmpty() && !pattern.accepts(slot, cell);
    }

    @Override
    public PulseGate pulseGate() {
        return gate;
    }

    @Override
    public boolean onRedstonePulse(ServerLevel level, BlockState state) {
        craftOnce();
        return false;
    }

    public boolean craftOnce() {
        if (level == null || level.isClientSide) {
            return false;
        }
        CraftingPattern pattern = pattern();
        if (pattern.state() == CraftingPattern.State.INVALID) {
            return false;
        }
        ItemStack[] cells = new ItemStack[GRID_SLOTS];
        for (int i = 0; i < GRID_SLOTS; i++) {
            cells[i] = inventory.getStackInSlot(i);
        }
        CrafterGrid grid = new CrafterGrid(cells);
        if (grid.isEmpty()) {
            return false;
        }
        // 配方只认裁掉空行空列后的输入，剩余物按偏移放回原格
        CraftingInput.Positioned positioned = grid.asPositionedCraftInput();
        CraftingInput input = positioned.input();
        CraftingRecipe recipe = findRecipe(pattern, input, cells);
        if (recipe == null) {
            return false;
        }
        ItemStack result = recipe.assemble(input, level.registryAccess());
        if (result.isEmpty()) {
            return false;
        }
        ItemStack output = inventory.getStackInSlot(SLOT_OUTPUT);
        if (!fits(output, result)) {
            return false;
        }
        // 剩余物照原版在扣料之前按原样算（格子里还是合成前的东西）
        NonNullList<ItemStack> remaining = recipe.getRemainingItems(input);
        boolean automatedOnly = reconcileGrid();

        for (int i = 0; i < GRID_SLOTS; i++) {
            ItemStack cell = inventory.getStackInSlot(i);
            if (!cell.isEmpty()) {
                ItemStack left = cell.copy();
                left.shrink(1);
                inventory.setStackInSlot(i, left.isEmpty() ? ItemStack.EMPTY : left);
                // 先算用掉的是手放的那件
                if (manualCount[i] > 0) {
                    manualCount[i]--;
                }
            }
        }
        if (output.isEmpty()) {
            inventory.setStackInSlot(SLOT_OUTPUT, result.copy());
        } else {
            ItemStack merged = output.copy();
            merged.grow(result.getCount());
            inventory.setStackInSlot(SLOT_OUTPUT, merged);
        }

        List<ItemStack> drops = new ArrayList<>();
        for (int i = 0; i < remaining.size(); i++) {
            ItemStack rest = remaining.get(i);
            int slot = (i / input.width() + positioned.top()) * CrafterGrid.WIDTH + i % input.width() + positioned.left();
            if (!rest.isEmpty() && slot < GRID_SLOTS) {
                placeRemainder(slot, rest.copy(), drops);
            }
        }
        dropOnTop(drops);
        // 剩余物是机器自己放回去的，不算手放：合成完照现在的内容重记
        for (int i = 0; i < GRID_SLOTS; i++) {
            remember(i);
        }
        countAssemblyCraft(automatedOnly);
        return true;
    }

    @Override
    protected void onAutomationInserted(int slot, int count) {
        if (slot >= 0 && slot < GRID_SLOTS) {
            reconcile(slot, count);
        }
    }

    private void reconcile(int slot, int automated) {
        ItemStack cell = inventory.getStackInSlot(slot);
        int before = cell.getCount() - automated;
        ItemStack known = knownStack[slot];
        if (cell.isEmpty() || before <= 0) {
            manualCount[slot] = 0;
        } else if (known.isEmpty() || !ItemStack.isSameItemSameComponents(known, cell)) {
            // 换了东西（或者原来是空的）：送来之前就在的那些都是别的途径放进来的
            manualCount[slot] = before;
            assemblyCrafts = 0;
        } else if (before > knownCount[slot]) {
            manualCount[slot] = Math.min(before, manualCount[slot] + before - knownCount[slot]);
            assemblyCrafts = 0;
        } else {
            manualCount[slot] = Math.min(manualCount[slot], before);
        }
        remember(slot);
    }

    private boolean reconcileGrid() {
        boolean automatedOnly = true;
        for (int i = 0; i < GRID_SLOTS; i++) {
            reconcile(i, 0);
            if (!inventory.getStackInSlot(i).isEmpty() && manualCount[i] > 0) {
                automatedOnly = false;
            }
        }
        return automatedOnly;
    }

    private void remember(int slot) {
        ItemStack cell = inventory.getStackInSlot(slot);
        knownStack[slot] = cell;
        knownCount[slot] = cell.getCount();
        manualCount[slot] = Math.min(manualCount[slot], cell.getCount());
    }

    private void countAssemblyCraft(boolean automatedOnly) {
        int target = assemblyLineCrafts();
        if (!automatedOnly) {
            assemblyCrafts = 0;
        } else if (assemblyCrafts < target) {
            assemblyCrafts++;
        }
        if (assemblyCrafts >= target) {
            assemblyPending = true;
        }
        if (assemblyPending) {
            ServerPlayer owner = ECProtection.onlineOwner(this);
            if (owner != null && !(owner instanceof FakePlayer)) {
                PlayerPentacleBlockEntity.award(owner, GUIDE_ASSEMBLY_LINE, GUIDE_CRITERION);
                assemblyPending = false;
            }
        }
        setChanged();
    }

    public int assemblyLineProgress() {
        return assemblyCrafts;
    }

    public boolean assemblyLinePending() {
        return assemblyPending;
    }

    public int manualCount(int slot) {
        return slot >= 0 && slot < GRID_SLOTS ? manualCount[slot] : 0;
    }

    @Nullable
    private CraftingRecipe findRecipe(CraftingPattern pattern, CraftingInput input, ItemStack[] cells) {
        if (pattern.isValid()) {
            CraftingRecipe recipe = pattern.recipe();
            return recipe != null && recipe.matches(input, level) ? recipe : null;
        }
        RecipeManager manager = level.getRecipeManager();
        if (missedGrid != null && missedManager == manager && sameItems(missedGrid, cells)) {
            return null;
        }
        Optional<RecipeHolder<CraftingRecipe>> found = recipeCheck.getRecipeFor(input, level);
        if (found.isEmpty()) {
            missedGrid = snapshot(cells);
            missedManager = manager;
            return null;
        }
        missedGrid = null;
        missedManager = null;
        return found.get().value();
    }

    private boolean fits(ItemStack output, ItemStack result) {
        if (output.isEmpty()) {
            return result.getCount() <= Math.min(result.getMaxStackSize(), OUTPUT_LIMIT);
        }
        return ItemStack.isSameItemSameComponents(output, result)
                && output.getCount() + result.getCount() <= Math.min(output.getMaxStackSize(), OUTPUT_LIMIT);
    }

    private void placeRemainder(int cell, ItemStack rest, List<ItemStack> drops) {
        ItemStack current = inventory.getStackInSlot(cell);
        if (current.isEmpty()) {
            inventory.setStackInSlot(cell, rest);
            return;
        }
        if (ItemStack.isSameItemSameComponents(current, rest) && current.getCount() + rest.getCount() <= current.getMaxStackSize()) {
            ItemStack merged = current.copy();
            merged.grow(rest.getCount());
            inventory.setStackInSlot(cell, merged);
            return;
        }
        ItemStack output = inventory.getStackInSlot(SLOT_OUTPUT);
        if (ItemStack.isSameItemSameComponents(output, rest)
                && output.getCount() + rest.getCount() <= Math.min(output.getMaxStackSize(), OUTPUT_LIMIT)) {
            ItemStack merged = output.copy();
            merged.grow(rest.getCount());
            inventory.setStackInSlot(SLOT_OUTPUT, merged);
            return;
        }
        drops.add(rest);
    }

    private void dropOnTop(List<ItemStack> drops) {
        if (drops.isEmpty() || level == null) {
            return;
        }
        double x = worldPosition.getX() + 0.5D;
        double y = worldPosition.getY() + 1.0D;
        double z = worldPosition.getZ() + 0.5D;
        for (ItemStack stack : drops) {
            ItemEntity entity = new ItemEntity(level, x, y, z, stack);
            entity.setDefaultPickUpDelay();
            level.addFreshEntity(entity);
        }
    }

    private static ItemStack[] snapshot(ItemStack[] cells) {
        ItemStack[] out = new ItemStack[cells.length];
        for (int i = 0; i < cells.length; i++) {
            out[i] = cells[i].copyWithCount(1);
        }
        return out;
    }

    private static boolean sameItems(ItemStack[] a, ItemStack[] b) {
        if (a.length != b.length) {
            return false;
        }
        for (int i = 0; i < a.length; i++) {
            if (a[i].isEmpty() != b[i].isEmpty() || (!a[i].isEmpty() && !ItemStack.isSameItemSameComponents(a[i], b[i]))) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        gate.save(tag, "pulse");
        if (level != null && !level.isClientSide) {
            // 手放的要在存盘前认出来：读档时按当时的内容重记，没核对过的手放原料会被当成自动化送来的
            for (int i = 0; i < GRID_SLOTS; i++) {
                reconcile(i, 0);
            }
        }
        CompoundTag line = new CompoundTag();
        line.putInt(TAG_ASSEMBLY_CRAFTS, assemblyCrafts);
        if (assemblyPending) {
            line.putBoolean(TAG_ASSEMBLY_PENDING, true);
        }
        line.putIntArray(TAG_ASSEMBLY_MANUAL, manualCount);
        tag.put(TAG_ASSEMBLY, line);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        gate.load(tag, "pulse");
        patternCache.invalidate();
        missedGrid = null;
        missedManager = null;
        // 旧存档没有这一段：格子里原有的东西按自动化送来的算（少等一轮），计数从 0 开始
        CompoundTag line = tag.getCompound(TAG_ASSEMBLY);
        assemblyCrafts = Math.max(0, line.getInt(TAG_ASSEMBLY_CRAFTS));
        assemblyPending = line.getBoolean(TAG_ASSEMBLY_PENDING);
        int[] manual = line.getIntArray(TAG_ASSEMBLY_MANUAL);
        for (int i = 0; i < GRID_SLOTS; i++) {
            manualCount[i] = i < manual.length ? Math.max(0, manual[i]) : 0;
            remember(i);
        }
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new CrafterMenu(id, inventory, this);
    }
}
