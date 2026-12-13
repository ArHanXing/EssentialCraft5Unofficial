package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.MagicalCultivatorBlock;
import com.flameforge.essentialcraft5.blockentity.MagicalCultivatorBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.MagicalCultivatorMenu;
import com.flameforge.essentialcraft5.recipe.CultivatorRecipe;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

// EC5 新机器，原作没有。种子、树苗当样本不消耗，作物在机器里按配方计时长成；世界里一格方块都不动。
// 模型手写：玻璃窗下有湿耕地（顶面高 1.6 像素，同渲染器的 SOIL_Y）、嫩芽和四面朝里的内壁，斜着往里看也不会透出下面的世界。
// 没有显式配方的作物走通用路线：只收 CropBlock 子类、并且种得在普通耕地上的，BLACKLIST 里的不收。
// 31 个显式配方由 tools/gen/cultivator_recipes.py 生成。
public final class ECCultivator {

    public static final DeferredHolder<RecipeType<?>, RecipeType<CultivatorRecipe>> CULTIVATOR = ECRecipes.type("cultivator");
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<CultivatorRecipe>> CULTIVATOR_SERIALIZER =
            ECRecipes.serializer("cultivator", CultivatorRecipe.Serializer::new);

    public static final DeferredBlock<MagicalCultivatorBlock> MAGICAL_CULTIVATOR = ECBlocks.register("magical_cultivator",
            () -> new MagicalCultivatorBlock(ECBlocks.machine(MapColor.COLOR_LIGHT_BLUE, 1F, ECBlocks.legacyResistance(1F, 1F, true))
                    .noOcclusion()),
            BlockSpec.of(BlockSpec.existing("magical_cultivator")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MagicalCultivatorBlockEntity>> MAGICAL_CULTIVATOR_BE =
            ECBlockEntities.type("magical_cultivator", MagicalCultivatorBlockEntity::new, MAGICAL_CULTIVATOR);

    public static final DeferredHolder<MenuType<?>, MenuType<MagicalCultivatorMenu>> MAGICAL_CULTIVATOR_MENU =
            ECMenus.register("magical_cultivator", MagicalCultivatorMenu::new);

    // 整合包发现某种作物不该种时往这里加；显式配方不看它，要去掉用数据包删配方
    public static final TagKey<Item> BLACKLIST = ECTags.modItem("cultivator_blacklist");

    private ECCultivator() {
    }

    public static void init() {
        ECConfig.machine(MagicalCultivatorBlockEntity.Config::define);
    }
}
