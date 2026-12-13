package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.item.MagmaticAlloyItem;
import com.flameforge.essentialcraft5.recipe.OreSmeltingRecipe;
import com.flameforge.essentialcraft5.registry.ECMaterials;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

// 原作只看输出槽 +4 / +1 放得下就开工，做完按实际产量加再截到堆叠上限，青金石矿一次 32 个合金，多出来的直接没了；
// 这里按实际产量判断，放不下就停着等人取走。
public final class OreProcessing {

    public enum Status {
        IDLE(0xFFFFFF),
        WORKING(0x00FF00),
        NO_RECIPE(0xFF0000),
        NEED_MORE(0xFFFF00),
        NO_LAVA(0xFFFF00),
        NO_MRU(0xFFFF00),
        OUTPUT_FULL(0xFF0000),
        POWERED(0xFF0000);

        private static final Status[] VALUES = values();

        // 字色：红色要玩家处理，黄色是暂时条件不够，绿色正常；和辐射仓、绑定宝石状态的配色一致
        public final int color;

        Status(int color) {
            this.color = color;
        }

        public MutableComponent label() {
            return Component.translatable("gui.essentialcraft5.ore_processing." + name().toLowerCase(Locale.ROOT));
        }

        public static Status byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : IDLE;
        }
    }

    private OreProcessing() {
    }

    // 配方和数量没变就复用同一个堆叠：机器卡在输出槽满时也每 tick 都在判断。
    // 返回的堆叠只能读，不能改；put 会复制。
    public static final class Results {
        @Nullable
        private RecipeHolder<OreSmeltingRecipe> alloyRecipe;
        private ItemStack alloys = ItemStack.EMPTY;
        @Nullable
        private OreSmeltingRecipe productRecipe;
        private ItemStack products = ItemStack.EMPTY;

        public ItemStack alloys(RecipeHolder<OreSmeltingRecipe> recipe, int count) {
            if (recipe != alloyRecipe || alloys.getCount() != count) {
                alloyRecipe = recipe;
                alloys = MagmaticAlloyItem.create(recipe.id(), count);
            }
            return alloys;
        }

        public ItemStack products(OreSmeltingRecipe recipe) {
            if (recipe != productRecipe) {
                productRecipe = recipe;
                ItemStack product = recipe.product();
                products = product.isEmpty() ? ItemStack.EMPTY : product.copyWithCount(OreSmeltingRecipe.PRODUCTS_PER_ALLOY);
            }
            return products;
        }
    }

    public static boolean fits(ItemStackHandler inventory, int slot, ItemStack result) {
        if (result.isEmpty()) {
            return false;
        }
        ItemStack out = inventory.getStackInSlot(slot);
        int limit = Math.min(inventory.getSlotLimit(slot), result.getMaxStackSize());
        if (out.isEmpty()) {
            return result.getCount() <= limit;
        }
        return ItemStack.isSameItemSameComponents(out, result) && out.getCount() + result.getCount() <= limit;
    }

    // 用 setStackInSlot 写回、不原地 grow，ItemStackHandler 才知道变了；
    // 也不能用 insertItem：输出槽的槽位规则什么都不收。
    public static void put(ItemStackHandler inventory, int slot, ItemStack result) {
        ItemStack out = inventory.getStackInSlot(slot);
        inventory.setStackInSlot(slot, out.isEmpty() ? result.copy() : out.copyWithCount(out.getCount() + result.getCount()));
    }

    public static void addSlag(ItemStackHandler inventory, int slot) {
        Item slag = ECMaterials.MAGICAL_SLAG.get();
        ItemStack out = inventory.getStackInSlot(slot);
        if (out.isEmpty()) {
            inventory.setStackInSlot(slot, new ItemStack(slag));
        } else if (out.is(slag) && out.getCount() < Math.min(out.getMaxStackSize(), inventory.getSlotLimit(slot))) {
            inventory.setStackInSlot(slot, out.copyWithCount(out.getCount() + 1));
        }
    }
}
