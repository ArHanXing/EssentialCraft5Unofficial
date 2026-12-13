package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.MRUConverterBlock;
import com.flameforge.essentialcraft5.block.creative.InfiniteESPESourceBlock;
import com.flameforge.essentialcraft5.block.creative.InfiniteMRUSourceBlock;
import com.flameforge.essentialcraft5.block.creative.InfiniteThermalSourceBlock;
import com.flameforge.essentialcraft5.blockentity.MRUConverterBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MRUConverterBlockEntity.ConverterTier;
import com.flameforge.essentialcraft5.blockentity.creative.InfiniteESPESourceBlockEntity;
import com.flameforge.essentialcraft5.blockentity.creative.InfiniteMRUSourceBlockEntity;
import com.flameforge.essentialcraft5.item.creative.CreativeOnly;
import com.flameforge.essentialcraft5.item.creative.CreativeWardItem;
import com.flameforge.essentialcraft5.item.creative.InfiniteMRUCrystalItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

// 原作没有、EC5 新增：没有配方，不进战利品、交易、地牢，只放创造栏，由服主用指令或商店发。
// 到了玩家手里生存照常能用：三个方块镐挖掉自己、可以搬走，抗爆同黑曜石，不进 wither_immune / dragon_immune。
// 都不动世界方块、不漏 MRU、不产生腐化或辐射；两个源的周期扫描只看已完全加载的区块。
// 共用框架里只加了判断：IMRUHandlerItem.isInfinite、MRUDrain、CorruptionTicker、hoanna/Radiation、UBMRUEvents。
public final class ECCreative {

    // 同黑曜石，原版的爆炸（TNT、苦力怕、末影水晶、凋灵生成）都炸不动
    public static final float BLAST_RESISTANCE = 1200F;

    public static final DeferredBlock<InfiniteMRUSourceBlock> INFINITE_MRU_SOURCE = ECBlocks.register("infinite_mru_source",
            () -> new InfiniteMRUSourceBlock(infiniteBlock(MapColor.COLOR_PURPLE)
                    .lightLevel(state -> 10)),
            BlockSpec.of(BlockSpec.cubeAll("block/creative/infinite_mru_source"))
                    .item(block -> CreativeOnly.blockItem(block, "tooltip.essentialcraft5.creative.infinite_mru_source",
                            InfiniteMRUSourceBlockEntity.RADIUS, InfiniteMRUSourceBlockEntity.MAX_FILLED)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InfiniteMRUSourceBlockEntity>> INFINITE_MRU_SOURCE_BE =
            ECBlockEntities.type("infinite_mru_source", InfiniteMRUSourceBlockEntity::new, INFINITE_MRU_SOURCE);

    public static final DeferredBlock<InfiniteESPESourceBlock> INFINITE_ESPE_SOURCE = ECBlocks.register("infinite_espe_source",
            () -> new InfiniteESPESourceBlock(infiniteBlock(MapColor.COLOR_GREEN)
                    .lightLevel(state -> 10)),
            BlockSpec.of(BlockSpec.cubeAll("block/creative/infinite_espe_source"))
                    .item(block -> CreativeOnly.blockItem(block, "tooltip.essentialcraft5.creative.infinite_espe_source",
                            InfiniteESPESourceBlockEntity.RADIUS, InfiniteESPESourceBlockEntity.MAX_FILLED)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InfiniteESPESourceBlockEntity>> INFINITE_ESPE_SOURCE_BE =
            ECBlockEntities.type("infinite_espe_source", InfiniteESPESourceBlockEntity::new, INFINITE_ESPE_SOURCE);

    public static final DeferredBlock<InfiniteThermalSourceBlock> INFINITE_THERMAL_SOURCE = ECBlocks.register("infinite_thermal_source",
            () -> new InfiniteThermalSourceBlock(infiniteBlock(MapColor.COLOR_ORANGE)
                    .lightLevel(state -> InfiniteThermalSourceBlock.isCold(state) ? 7 : 13)),
            BlockSpec.of((provider, block) -> {
                ModelFile hot = provider.models().cubeAll("infinite_thermal_source_hot",
                        provider.tex("block/creative/infinite_thermal_source_hot"));
                ModelFile cold = provider.models().cubeAll("infinite_thermal_source_cold",
                        provider.tex("block/creative/infinite_thermal_source_cold"));
                provider.getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder()
                        .modelFile(InfiniteThermalSourceBlock.isCold(state) ? cold : hot).build());
                provider.simpleBlockItem(block, hot);
            }).item(block -> CreativeOnly.blockItem(block, "tooltip.essentialcraft5.creative.infinite_thermal_source",
                    (int) InfiniteThermalSourceBlock.COLD_VALUE)));

    // 方块类、方块实体类和四档生存共用，菜单、配置在 ECConverters，这里只登记方块和它自己的方块实体类型。
    // 物品提示由方块写，所以物品用普通的史诗稀有度方块物品
    public static final DeferredBlock<MRUConverterBlock> INFINITE_MRU_CONVERTER = ECBlocks.register("infinite_mru_converter",
            () -> new MRUConverterBlock(ConverterTier.INFINITE, infiniteBlock(MapColor.COLOR_YELLOW)),
            BlockSpec.of(MRUConverterBlock.models("infinite"))
                    .item(block -> new BlockItem(block, new Item.Properties().rarity(Rarity.EPIC))));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MRUConverterBlockEntity>> INFINITE_MRU_CONVERTER_BE =
            ECBlockEntities.type("infinite_mru_converter", MRUConverterBlockEntity::new,
                    INFINITE_MRU_CONVERTER);

    public static final DeferredItem<InfiniteMRUCrystalItem> INFINITE_MRU_CRYSTAL = ECItems.register("infinite_mru_crystal",
            () -> new InfiniteMRUCrystalItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)),
            ItemSpec.generated("item/creative/infinite_mru_crystal").tags(ECTags.CURIOS_RING));

    public static final DeferredItem<CreativeWardItem> CREATIVE_WARD = ECItems.register("creative_ward",
            () -> new CreativeWardItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)),
            ItemSpec.generated("item/creative/creative_ward").tags(ECTags.CURIOS_NECKLACE));

    private ECCreative() {
    }

    // 硬度 1 同原作的创造 MRU 源，什么镐都挖得快
    private static BlockBehaviour.Properties infiniteBlock(MapColor color) {
        return ECBlocks.machine(color, 1F, BLAST_RESISTANCE);
    }

    public static void init() {
    }
}
