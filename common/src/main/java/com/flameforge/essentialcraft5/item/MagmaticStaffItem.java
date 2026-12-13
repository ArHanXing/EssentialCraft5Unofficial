package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.recipe.OreSmeltingRecipe;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 写在 onItemUseFirst，不覆盖 useOn：CommonHooks 只在 ItemStack#useOn 外面套放置捕获，捕获只撤回方块、不收回掉落，被拒会刷出合金。
// 也不写在 use 里：红石矿对手里不是方块物品的玩家一律返回 SUCCESS，不潜行就永远轮不到 use；亮着的红石矿也认。
// 放行才扣 MRU，原作先扣 500 再发破坏事件，在别人领地里点一下白扣；假玩家用不了，破坏要以真玩家身份问权限。
public class MagmaticStaffItem extends MRUStaffItem {

    /** 每次的花费（原作 playerUseMRU(…, 500)） */
    public static final int COST = 500;
    /** 掉落数翻倍的几率（原作 rand.nextFloat() &lt;= 0.33F） */
    public static final float DOUBLE_CHANCE = 0.33F;

    public MagmaticStaffItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        RecipeHolder<OreSmeltingRecipe> recipe = findOre(level.getRecipeManager(), state);
        if (recipe == null) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            // 客户端只决定挥不挥手；真正的判断和扣费在服务端
            return canAfford(player, stack, COST) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        return smelt(level, player, stack, pos, state, recipe) ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    public static boolean smelt(Level level, Player player, ItemStack stack, BlockPos pos, BlockState state, RecipeHolder<OreSmeltingRecipe> recipe) {
        if (player instanceof ServerPlayer serverPlayer
                && player.blockActionRestricted(level, pos, serverPlayer.gameMode.getGameModeForPlayer())) {
            return false;
        }
        if (state.getDestroySpeed(level, pos) < 0) {
            return false;
        }
        if (!canAfford(player, stack, COST)) {
            tellNoMRU(player, COST);
            return false;
        }
        if (!ECProtection.breakGuarded(player, level, pos, ItemStack.EMPTY, false)) {
            // 不是真玩家、出生点保护、权限插件拒绝：方块没动、不扣 MRU
            tellNoPermission(player);
            return false;
        }
        if (!MRUDrain.playerUseMRU(player, stack, COST)) {
            return false;   // 同一 tick 里刚确认过够，走不到这里；真走到了就不给合金
        }
        int count = Math.max(1, recipe.value().getDropAmount());
        if (level.random.nextFloat() <= DOUBLE_CHANCE) {
            count *= 2;
        }
        ItemEntity drop = new ItemEntity(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                MagmaticAlloyItem.create(recipe.id(), count),
                (level.random.nextDouble() - 0.5D) * 0.2D, level.random.nextDouble() * 0.1D, (level.random.nextDouble() - 0.5D) * 0.2D);
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);
        return true;
    }

    @Nullable
    public static RecipeHolder<OreSmeltingRecipe> findOre(RecipeManager recipes, BlockState state) {
        ItemStack block = new ItemStack(state.getBlock());
        if (block.isEmpty()) {
            return null;
        }
        RecipeType<?> type = BuiltInRegistries.RECIPE_TYPE.get(EssentialCraft5.id("ore_smelting"));
        if (type == null) {
            return null;
        }
        RecipeHolder<OreSmeltingRecipe> best = null;
        for (RecipeHolder<?> recipe : recipesOf(recipes, type)) {
            if (recipe.value() instanceof OreSmeltingRecipe ore && ore.isOre(block)) {
                @SuppressWarnings("unchecked")
                RecipeHolder<OreSmeltingRecipe> holder = (RecipeHolder<OreSmeltingRecipe>) recipe;
                if (best == null || OreSmeltingRecipe.ORDER.compare(holder, best) < 0) {
                    best = holder;
                }
            }
        }
        return best;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List<RecipeHolder<?>> recipesOf(RecipeManager recipes, RecipeType<?> type) {
        return (List) recipes.getAllRecipesFor((RecipeType) type);
    }

    @Override
    protected void addUsage(ItemStack stack, List<Component> tooltip) {
        tooltip.add(usage("tooltip.essentialcraft5.magmatic_staff.use", COST));
    }
}
