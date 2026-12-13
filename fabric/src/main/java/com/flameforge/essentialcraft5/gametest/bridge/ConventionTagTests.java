package com.flameforge.essentialcraft5.gametest.bridge;

import java.util.HashSet;
import java.util.Set;

import com.flameforge.essentialcraft5.recipe.OreSmeltingRecipe;
import com.flameforge.essentialcraft5.registry.ECWorldGen;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class ConventionTagTests {
    private ConventionTagTests() {
    }

    private static Set<Item> items(String namespace, String path) {
        Set<Item> found = new HashSet<>();
        for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(
                TagKey.create(Registries.ITEM, new ResourceLocation(namespace, path)))) {
            found.add(holder.value());
        }
        return found;
    }

    private static Set<Block> blocks(String namespace, String path) {
        Set<Block> found = new HashSet<>();
        for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(
                TagKey.create(Registries.BLOCK, new ResourceLocation(namespace, path)))) {
            found.add(holder.value());
        }
        return found;
    }

    @GameTest(template = "empty")
    public static void conventionTagsReachRecipesBothWays(GameTestHelper helper) {
        Set<Item> mirror = items("c", "ores/iron");
        Set<Item> forge = items("forge", "ores/iron");
        helper.assertTrue(!mirror.isEmpty() && forge.containsAll(mirror), "c:ores/iron 应存在并被 forge:ores/iron 收进");
        helper.assertTrue(items("c", "ores").containsAll(mirror), "Fabric API 的 c:ores 应收进铁矿石");
        OreSmeltingRecipe recipe = null;
        for (Item ore : mirror) {
            OreSmeltingRecipe found = OreSmeltingRecipe.find(helper.getLevel().getRecipeManager(), new ItemStack(ore));
            helper.assertTrue(found != null && found.isOre(new ItemStack(ore)), "熔炼配方应认得 c:ores/iron 里的 " + ore);
            recipe = found;
        }
        helper.assertTrue(recipe != null && recipe.product().is(net.minecraft.world.item.Items.IRON_INGOT), "应找到铁矿的熔炼配方");

        Item ownOre = ECWorldGen.ELEMENTAL_INFUSED_ORE.get().asItem();
        helper.assertTrue(items("c", "ores/elemental").contains(ownOre) && items("c", "ores").contains(ownOre),
                "本模组的元素矿石应出现在 c: 标签里");
        helper.assertTrue(blocks("c", "ores/elemental").contains(ECWorldGen.ELEMENTAL_INFUSED_ORE.get()),
                "方块标签也应有 c: 镜像");
        helper.assertTrue(items("forge", "ores/elemental").contains(ownOre), "原来的 forge: 标签要保留");
        helper.succeed();
    }
}
