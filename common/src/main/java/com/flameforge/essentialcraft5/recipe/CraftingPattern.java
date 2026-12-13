package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.item.CraftingFrameItem;
import com.flameforge.essentialcraft5.menu.GhostSlots;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.RecipeMatcher;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

// 样本按行排（原作框架按列、合成器按行，读时转置、取走样本重算时又漏了转置）；产物不存，每次用配方现算，原作存了一份还信它。
// 默认按配方原料：原作的矿辞比较把「两件都没有矿辞」当成相同，框架会收进配不上的东西卡死；拿不到位置的特殊配方整张退回精确。
// 精确模式不比数量：原作连数量一起比，格子里超过 1 个就永远不合成。
// 空框架当没装：原作空框架每 tick 空指针崩服、打开界面崩客户端
public final class CraftingPattern {

    public static final String TAG = "ec5_pattern";
    public static final int SIZE = CrafterGrid.SIZE;

    private static final String GRID = "Grid";
    private static final String SLOT = "Slot";
    private static final String MODE = "Mode";
    private static final String RECIPE = "Recipe";
    /** 读 Grid 列表时最多看这么多项（正常最多 9 项；/give 塞进来的超长列表不逐项解析） */
    private static final int MAX_GRID_ENTRIES = 64;

    public enum Mode {
        INGREDIENT("ingredient"),
        EXACT("exact");

        public final String id;

        Mode(String id) {
            this.id = id;
        }

        public Mode next() {
            return this == INGREDIENT ? EXACT : INGREDIENT;
        }

        public String translationKey() {
            return "gui.essentialcraft5.crafting_frame.mode." + id;
        }

        public static Mode byId(@Nullable String id) {
            return EXACT.id.equals(id) ? EXACT : INGREDIENT;
        }

        public static Mode byOrdinal(int ordinal) {
            return ordinal == EXACT.ordinal() ? EXACT : INGREDIENT;
        }
    }

    // 界面同步的是 ordinal（0 没装、1 有效、2 失效），顺序不能动
    public enum State {
        NONE,
        VALID,
        INVALID;

        public static State byOrdinal(int ordinal) {
            return ordinal >= 0 && ordinal < values().length ? values()[ordinal] : NONE;
        }
    }

    private static final CraftingPattern NONE_PATTERN = new CraftingPattern(State.NONE, emptySamples(), Mode.INGREDIENT, null, null, null);

    private final State state;
    private final ItemStack[] samples;
    private final Mode mode;
    @Nullable
    private final ResourceLocation recipeId;
    @Nullable
    private final CraftingRecipe recipe;
    @Nullable
    private final List<Predicate<ItemStack>> cells;

    private CraftingPattern(State state, ItemStack[] samples, Mode mode, @Nullable ResourceLocation recipeId, @Nullable CraftingRecipe recipe,
                            @Nullable List<Predicate<ItemStack>> cells) {
        this.state = state;
        this.samples = samples;
        this.mode = mode;
        this.recipeId = recipeId;
        this.recipe = recipe;
        this.cells = cells;
    }

    public static ItemStack[] emptySamples() {
        ItemStack[] out = new ItemStack[SIZE];
        Arrays.fill(out, ItemStack.EMPTY);
        return out;
    }

    public static ItemStack[] samples(ItemStack frame) {
        ItemStack[] out = emptySamples();
        CompoundTag data = StackData.peekOrNull(frame, TAG);
        if (data == null) {
            return out;
        }
        ListTag grid = data.getList(GRID, Tag.TAG_COMPOUND);
        for (int i = 0; i < grid.size() && i < MAX_GRID_ENTRIES; i++) {
            CompoundTag entry = grid.getCompound(i);
            if (!entry.contains(SLOT, Tag.TAG_ANY_NUMERIC)) {
                continue;
            }
            int slot = entry.getInt(SLOT);
            if (slot >= 0 && slot < SIZE) {
                out[slot] = GhostSlots.load(entry);
            }
        }
        return out;
    }

    public static Mode mode(ItemStack frame) {
        CompoundTag data = StackData.peekOrNull(frame, TAG);
        return data == null ? Mode.INGREDIENT : Mode.byId(data.getString(MODE));
    }

    @Nullable
    public static ResourceLocation recipeId(ItemStack frame) {
        CompoundTag data = StackData.peekOrNull(frame, TAG);
        if (data == null || !data.contains(RECIPE, Tag.TAG_STRING)) {
            return null;
        }
        return ResourceLocation.tryParse(data.getString(RECIPE));
    }

    public static void write(ItemStack frame, ItemStack[] samples, Mode mode, @Nullable ResourceLocation recipe) {
        ListTag grid = new ListTag();
        for (int i = 0; i < SIZE && i < samples.length; i++) {
            ItemStack sample = samples[i];
            if (sample != null && !sample.isEmpty()) {
                CompoundTag entry = GhostSlots.save(sample);
                entry.putByte(SLOT, (byte) i);
                grid.add(entry);
            }
        }
        if (grid.isEmpty() && mode == Mode.INGREDIENT && recipe == null) {
            StackData.remove(frame, TAG);
            return;
        }
        CompoundTag data = new CompoundTag();
        if (!grid.isEmpty()) {
            data.put(GRID, grid);
        }
        data.putString(MODE, mode.id);
        if (recipe != null) {
            data.putString(RECIPE, recipe.toString());
        }
        StackData.edit(frame, d -> d.put(TAG, data));
    }

    public static boolean allEmpty(ItemStack[] samples) {
        for (ItemStack sample : samples) {
            if (sample != null && !sample.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Nullable
    public static CraftingRecipe craftingRecipe(RecipeManager manager, @Nullable ResourceLocation id) {
        if (id == null) {
            return null;
        }
        return manager.byKey(id).map(RecipeHolder::value).orElse(null) instanceof CraftingRecipe crafting ? crafting : null;
    }

    // 记下的那条还配得上就留着它，反查选了第二条配方时不被第一条顶掉
    @Nullable
    public static ResourceLocation matchRecipe(ItemStack[] samples, @Nullable ResourceLocation current, Level level) {
        if (allEmpty(samples)) {
            return null;
        }
        CrafterGrid grid = new CrafterGrid(samples);
        RecipeManager manager = level.getRecipeManager();
        try {
            CraftingRecipe kept = craftingRecipe(manager, current);
            if (kept != null && kept.matches(grid.asCraftInput(), level)) {
                return current;
            }
            return manager.getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level)
                    .map(RecipeHolder::id).orElse(null);
        } catch (RuntimeException e) {
            // 别的模组的配方在奇怪的格子上抛异常：当作配不出（不让一次界面点击把服务器带崩）
            EssentialCraft5.LOGGER.warn("合成框架匹配配方时出错，当作配不出", e);
            return null;
        }
    }

    public static CraftingPattern none() {
        return NONE_PATTERN;
    }

    public static CraftingPattern resolve(ItemStack frame, @Nullable Level level) {
        if (level == null || !(frame.getItem() instanceof CraftingFrameItem)) {
            return NONE_PATTERN;
        }
        ItemStack[] samples = samples(frame);
        if (allEmpty(samples)) {
            return NONE_PATTERN;
        }
        Mode mode = mode(frame);
        ResourceLocation id = recipeId(frame);
        CraftingRecipe recipe = craftingRecipe(level.getRecipeManager(), id);
        try {
            if (recipe == null || !recipe.matches(new CrafterGrid(samples).asCraftInput(), level)) {
                return new CraftingPattern(State.INVALID, samples, mode, null, null, null);
            }
            return new CraftingPattern(State.VALID, samples, mode, id, recipe, cellRules(recipe, samples, mode));
        } catch (RuntimeException e) {
            EssentialCraft5.LOGGER.warn("解析合成框架（配方 {}）时出错，当作失效", id, e);
            return new CraftingPattern(State.INVALID, samples, mode, null, null, null);
        }
    }

    private static List<Predicate<ItemStack>> cellRules(CraftingRecipe recipe, ItemStack[] samples, Mode mode) {
        Ingredient[] byCell = mode == Mode.INGREDIENT ? ingredientsByCell(recipe, samples) : null;
        List<Predicate<ItemStack>> rules = new ArrayList<>(SIZE);
        for (int i = 0; i < SIZE; i++) {
            ItemStack sample = samples[i];
            if (sample.isEmpty()) {
                rules.add(stack -> false);
            } else if (byCell != null && byCell[i] != null && !byCell[i].isEmpty()) {
                Ingredient ingredient = byCell[i];
                rules.add(stack -> !stack.isEmpty() && ingredient.test(stack));
            } else {
                rules.add(stack -> !stack.isEmpty() && GhostSlots.matches(sample, stack));
            }
        }
        return rules;
    }

    @Nullable
    static Ingredient[] ingredientsByCell(CraftingRecipe recipe, ItemStack[] samples) {
        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        if (recipe instanceof ShapedRecipe shaped) {
            return shapedCells(shaped.getWidth(), shaped.getHeight(), ingredients, samples);
        }
        if (recipe instanceof ShapelessRecipe) {
            return shapelessCells(ingredients, samples);
        }
        return null;
    }

    // 照 ShapedRecipe.matches 的顺序试偏移和镜像，先镜像
    @Nullable
    private static Ingredient[] shapedCells(int width, int height, NonNullList<Ingredient> ingredients, ItemStack[] samples) {
        if (width < 1 || height < 1 || width > CrafterGrid.WIDTH || height > CrafterGrid.HEIGHT || ingredients.size() != width * height) {
            return null;
        }
        for (int ox = 0; ox <= CrafterGrid.WIDTH - width; ox++) {
            for (int oy = 0; oy <= CrafterGrid.HEIGHT - height; oy++) {
                for (boolean mirrored : new boolean[] {true, false}) {
                    Ingredient[] cells = placeShaped(width, height, ingredients, samples, ox, oy, mirrored);
                    if (cells != null) {
                        return cells;
                    }
                }
            }
        }
        return null;
    }

    @Nullable
    private static Ingredient[] placeShaped(int width, int height, NonNullList<Ingredient> ingredients, ItemStack[] samples,
                                            int ox, int oy, boolean mirrored) {
        Ingredient[] cells = new Ingredient[SIZE];
        for (int x = 0; x < CrafterGrid.WIDTH; x++) {
            for (int y = 0; y < CrafterGrid.HEIGHT; y++) {
                int k = x - ox;
                int l = y - oy;
                Ingredient ingredient = Ingredient.EMPTY;
                if (k >= 0 && l >= 0 && k < width && l < height) {
                    ingredient = ingredients.get(mirrored ? width - k - 1 + l * width : k + l * width);
                }
                int cell = x + y * CrafterGrid.WIDTH;
                if (!ingredient.test(samples[cell])) {
                    return null;
                }
                cells[cell] = ingredient;
            }
        }
        return cells;
    }

    @Nullable
    private static Ingredient[] shapelessCells(NonNullList<Ingredient> ingredients, ItemStack[] samples) {
        List<ItemStack> inputs = new ArrayList<>();
        List<Integer> cellOf = new ArrayList<>();
        for (int i = 0; i < SIZE; i++) {
            if (!samples[i].isEmpty()) {
                inputs.add(samples[i]);
                cellOf.add(i);
            }
        }
        if (inputs.size() != ingredients.size()) {
            return null;
        }
        int[] match = RecipeMatcher.findMatches(inputs, ingredients);
        if (match == null) {
            return null;
        }
        Ingredient[] cells = new Ingredient[SIZE];
        for (int j = 0; j < match.length; j++) {
            cells[cellOf.get(j)] = ingredients.get(match[j]);
        }
        return cells;
    }

    public State state() {
        return state;
    }

    public boolean isValid() {
        return state == State.VALID;
    }

    @Nullable
    public CraftingRecipe recipe() {
        return recipe;
    }

    @Nullable
    public ResourceLocation recipeId() {
        return recipeId;
    }

    public Mode mode() {
        return mode;
    }

    public ItemStack sample(int cell) {
        return cell >= 0 && cell < SIZE ? samples[cell] : ItemStack.EMPTY;
    }

    public boolean accepts(int cell, ItemStack stack) {
        return cells != null && cell >= 0 && cell < SIZE && !stack.isEmpty() && cells.get(cell).test(stack);
    }

    @Override
    public String toString() {
        return "CraftingPattern[" + state.name().toLowerCase(Locale.ROOT) + ", " + mode.id + ", "
                + (recipeId == null ? "-" : recipeId) + "]";
    }

    // 不是框架的物品（包括 NeoForge 的 SlotItemHandler.getMaxStackSize 临时把框架格清空的那一下）直接返回 none()，不顶掉缓存，否则每次都要重新解析。
    // 只在一个线程里用：机器在服务端线程，客户端菜单在渲染线程
    public static final class Cache {
        private ItemStack frame = ItemStack.EMPTY;
        @Nullable
        private Object tag;
        @Nullable
        private RecipeManager manager;
        private CraftingPattern pattern = NONE_PATTERN;

        public CraftingPattern get(ItemStack stack, @Nullable Level level) {
            if (level == null || !(stack.getItem() instanceof CraftingFrameItem)) {
                return NONE_PATTERN;
            }
            RecipeManager current = level.getRecipeManager();
            if (stack != frame || StackData.identity(stack) != tag || current != manager) {
                frame = stack;
                tag = StackData.identity(stack);
                manager = current;
                pattern = resolve(stack, level);
            }
            return pattern;
        }

        public void invalidate() {
            frame = ItemStack.EMPTY;
            tag = null;
            manager = null;
            pattern = NONE_PATTERN;
        }
    }
}
