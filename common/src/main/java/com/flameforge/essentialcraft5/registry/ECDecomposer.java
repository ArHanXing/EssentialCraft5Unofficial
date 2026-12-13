package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.api.IElementalCrystal;
import com.flameforge.essentialcraft5.block.ElementalDecomposerBlock;
import com.flameforge.essentialcraft5.blockentity.ElementalDecomposerBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.ElementalDecomposerMenu;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

// EC5 新机器，原作没有：把原版杂物按物品标签分成四元素点数，32 点出一颗普通精华，每种元素第 16 颗是罕见精华；量不大，但能挑元素。
// 四个分解标签默认只放原版里大家天天扔的东西，不放本模组物品、不放值钱的。
public final class ECDecomposer {

    public static final DeferredBlock<ElementalDecomposerBlock> ELEMENTAL_DECOMPOSER = ECBlocks.register("elemental_decomposer",
            () -> new ElementalDecomposerBlock(ECBlocks.machine(MapColor.COLOR_LIGHT_BLUE, 1F, ECBlocks.legacyResistance(1F, 1F, true))),
            BlockSpec.of((provider, block) -> {
                // 原版 orientable_with_bottom：正面朝北，horizontalBlock 按 facing 转；底面用顶面贴图
                ModelFile model = provider.models().orientableWithBottom(provider.name(block),
                        provider.tex("block/elemental_decomposer_side"), provider.tex("block/elemental_decomposer_front"),
                        provider.tex("block/elemental_decomposer_top"), provider.tex("block/elemental_decomposer_top"));
                provider.horizontalBlock(block, model);
                provider.simpleBlockItem(block, model);
            }));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ElementalDecomposerBlockEntity>> ELEMENTAL_DECOMPOSER_BE =
            ECBlockEntities.type("elemental_decomposer", ElementalDecomposerBlockEntity::new, ELEMENTAL_DECOMPOSER);

    public static final DeferredHolder<MenuType<?>, MenuType<ElementalDecomposerMenu>> ELEMENTAL_DECOMPOSER_MENU =
            ECMenus.register("elemental_decomposer", ElementalDecomposerMenu::new);

    // 下标同 IElementalCrystal.Element#ordinal()
    public static final TagKey<Item> FIRE = ECTags.modItem("decomposer/fire");
    public static final TagKey<Item> WATER = ECTags.modItem("decomposer/water");
    public static final TagKey<Item> EARTH = ECTags.modItem("decomposer/earth");
    public static final TagKey<Item> AIR = ECTags.modItem("decomposer/air");

    private ECDecomposer() {
    }

    public static TagKey<Item> tag(IElementalCrystal.Element element) {
        return switch (element) {
            case FIRE -> FIRE;
            case WATER -> WATER;
            case EARTH -> EARTH;
            case AIR -> AIR;
        };
    }

    public static void init() {
        ECConfig.machine(ElementalDecomposerBlockEntity.Config::define);
    }
}
