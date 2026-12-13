package com.flameforge.essentialcraft5.client.guide;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.recipe.AttunementAscensionRecipe;
import com.flameforge.essentialcraft5.recipe.AttunementTransferRecipe;
import com.flameforge.essentialcraft5.recipe.MagicianTableRecipe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

// 模块的配方类型在 FMLClientSetupEvent 里登记画法（这时配方类型已注册，get() 取得到），配方页、Ctrl 查阅、点物品跳转就都认，不用改手册代码。
// 按产物查靠配方自己的 getResultItem，配方类要照常实现；登记的函数抛异常时这条不画、只记一次日志，同一类型登记两次后者覆盖。
// 同调升阶、同调转移和普通魔力工作台配方同属一个类型，不走登记，由魔力工作台的配方图和 JEI 分类按 magicianExtras 画。
// 升阶、转移配方没有固定产物，不出现在按产物查里；升格配方有产物，物品页查得到。
public final class GuideRecipeViews {

    private record Registration(int order, Function<Recipe<?>, RecipeView> view) {
    }

    private static final Map<RecipeType<?>, Registration> VIEWS = new ConcurrentHashMap<>();
    private static final AtomicInteger ORDER = new AtomicInteger();
    // 排版在窗口大小变化时会重做，出过错的只记一次
    private static final Set<Recipe<?>> REPORTED = ConcurrentHashMap.newKeySet();

    private GuideRecipeViews() {
    }

    // 传进来的一定是这个类型的配方（按 getType 分派），可以直接用具体的配方类当参数类型
    @SuppressWarnings("unchecked")
    public static <T extends Recipe<?>> void register(RecipeType<T> type, Function<? super T, RecipeView> view) {
        Objects.requireNonNull(type);
        Objects.requireNonNull(view);
        Function<Recipe<?>, RecipeView> erased = recipe -> ((Function<Recipe<?>, RecipeView>) (Function<?, ?>) view).apply(recipe);
        Registration old = VIEWS.put(type, new Registration(ORDER.getAndIncrement(), erased));
        if (old != null) {
            EssentialCraft5.LOGGER.warn("[指南] 配方类型 {} 的画法登记了两次，用后登记的", type);
        }
    }

    public static boolean has(RecipeType<?> type) {
        return VIEWS.containsKey(type);
    }

    static int order(RecipeType<?> type) {
        Registration registration = VIEWS.get(type);
        return registration == null ? Integer.MAX_VALUE : registration.order();
    }

    // JEI 接入也用它，两边的说明文字才一致
    @Nullable
    public static RecipeView view(Recipe<?> recipe) {
        Registration registration = VIEWS.get(recipe.getType());
        if (registration == null) {
            return null;
        }
        try {
            return registration.view().apply(recipe);
        } catch (RuntimeException e) {
            if (REPORTED.add(recipe)) {
                EssentialCraft5.LOGGER.warn("[指南] 配方 {}（类型 {}）的画法出错，跳过：{}", idOf(recipe), recipe.getType(), e.toString());
            }
            return null;
        }
    }

    /** 配方对象本身不带 id，只在出错写日志时到客户端配方表里反查一次 */
    private static String idOf(Recipe<?> recipe) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection != null) {
            for (RecipeHolder<?> holder : connection.getRecipeManager().getRecipes()) {
                if (holder.value() == recipe) {
                    return holder.id().toString();
                }
            }
        }
        return recipe.getClass().getName();
    }

    // results 和中心格的候选按下标一一对应、一起轮换；inputs 依次是中心、左上、右上、左下、右下
    public record MagicianExtras(ItemStack[][] inputs, ItemStack[] results, @Nullable Component badge, @Nullable Component note) {
    }

    @Nullable
    public static MagicianExtras magicianExtras(MagicianTableRecipe recipe) {
        if (recipe instanceof AttunementAscensionRecipe ascension) {
            ItemStack[][] inputs = new ItemStack[MagicianTableRecipe.INPUTS][];
            for (int i = 0; i < inputs.length; i++) {
                inputs[i] = ascension.displayInputs(i);
            }
            ItemStack[] results = new ItemStack[inputs[0].length];
            for (int i = 0; i < results.length; i++) {
                results[i] = ascension.displayResult(inputs[0][i]);
            }
            return new MagicianExtras(inputs, results,
                    Component.translatable("guide.essentialcraft5.recipe.attunement.badge_full", ascension.fromStage()), ascension.rankNote());
        }
        if (recipe instanceof AttunementTransferRecipe transfer) {
            ItemStack[][] inputs = new ItemStack[MagicianTableRecipe.INPUTS][];
            for (int i = 0; i < inputs.length; i++) {
                inputs[i] = transfer.displayInputs(i);
            }
            List<ItemStack[]> pairs = transfer.displayPairs();
            ItemStack[] results = new ItemStack[pairs.size()];
            for (int i = 0; i < results.length; i++) {
                results[i] = transfer.displayResult(pairs.get(i)[0], pairs.get(i)[1]);
            }
            return new MagicianExtras(inputs, results, Component.translatable("guide.essentialcraft5.recipe.attunement.badge_new"),
                    Component.translatable("guide.essentialcraft5.recipe.attunement.transfer"));
        }
        return null;
    }

    public static RegistryAccess registryAccess() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? RegistryAccess.EMPTY : minecraft.level.registryAccess();
    }
}
