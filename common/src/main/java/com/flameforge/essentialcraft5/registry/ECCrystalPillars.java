package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.MithrilineCrystalPillarBlock;
import com.flameforge.essentialcraft5.block.TripleTallBlock;
import com.flameforge.essentialcraft5.blockentity.MithrilineCrystalPillarBlockEntity;
import com.flameforge.essentialcraft5.datagen.ECBlockLoot;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.critereon.StatePropertiesPredicate;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.ExplosionCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemBlockStatePropertyCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.client.model.generators.loaders.ObjModelBuilder;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 原作 BlockMithrilineCrystal 的 meta 6 / 9 / 12 → void / demonic / shade_crystal_pillar，和米斯莱柱、淡青柱同一个方块类。
// 附魔加成只在底座；产能、上限五种共用米斯莱柱那一份配置，原作就是全类共用。暗渎柱原作没有配方，这里有生存配方。
// 照淡青柱写：三格高、活塞推不动，只有底座掉落；地图颜色和破坏粒子照原作的 CrystalType 和 blockstate。
// 灵魂五芒星 2、3 档的结构按注册名写在 ECPentacle，柱子一注册就成立。
public final class ECCrystalPillars {

    public static final DeferredBlock<MithrilineCrystalPillarBlock> VOID_CRYSTAL_PILLAR = ECBlocks.register("void_crystal_pillar",
            () -> new MithrilineCrystalPillarBlock(properties(MapColor.COLOR_BLACK),
                    // 类型字段在后面：lambda 里要写类名限定，否则是非法前向引用
                    MithrilineCrystalPillarBlock.Tier.VOID, () -> ECCrystalPillars.VOID_CRYSTAL_PILLAR_BE.get()),
            spec("void_crystal_pillar", "block/voidstone", "voidcrystal"));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MithrilineCrystalPillarBlockEntity>> VOID_CRYSTAL_PILLAR_BE =
            ECBlockEntities.type("void_crystal_pillar", MithrilineCrystalPillarBlockEntity::new, VOID_CRYSTAL_PILLAR);

    public static final DeferredBlock<MithrilineCrystalPillarBlock> DEMONIC_CRYSTAL_PILLAR = ECBlocks.register("demonic_crystal_pillar",
            () -> new MithrilineCrystalPillarBlock(properties(MapColor.COLOR_RED),
                    MithrilineCrystalPillarBlock.Tier.DEMONIC, () -> ECCrystalPillars.DEMONIC_CRYSTAL_PILLAR_BE.get()),
            spec("demonic_crystal_pillar", "block/demonicplatingblock", "demoniccrystal"));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MithrilineCrystalPillarBlockEntity>> DEMONIC_CRYSTAL_PILLAR_BE =
            ECBlockEntities.type("demonic_crystal_pillar", MithrilineCrystalPillarBlockEntity::new, DEMONIC_CRYSTAL_PILLAR);

    public static final DeferredBlock<MithrilineCrystalPillarBlock> SHADE_CRYSTAL_PILLAR = ECBlocks.register("shade_crystal_pillar",
            () -> new MithrilineCrystalPillarBlock(properties(MapColor.COLOR_GRAY),
                    MithrilineCrystalPillarBlock.Tier.SHADE, () -> ECCrystalPillars.SHADE_CRYSTAL_PILLAR_BE.get()),
            spec("shade_crystal_pillar", "block/corruption/shade/7", "shadecrystal")
                    .item(ShadePillarItem::new));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MithrilineCrystalPillarBlockEntity>> SHADE_CRYSTAL_PILLAR_BE =
            ECBlockEntities.type("shade_crystal_pillar", MithrilineCrystalPillarBlockEntity::new, SHADE_CRYSTAL_PILLAR);

    private ECCrystalPillars() {
    }

    // 配置共用米斯莱柱那一份，不用再登记
    public static void init() {
    }

    public static String floatingModelName(String registryName) {
        return registryName + "_floating";
    }

    // 三段会被推散，必须推不动
    private static BlockBehaviour.Properties properties(MapColor color) {
        return BlockBehaviour.Properties.of()
                .mapColor(color)
                .instrument(NoteBlockInstrument.BASEDRUM)
                .sound(SoundType.GLASS)
                .strength(1F, ECBlocks.legacyResistance(1F, 1F, false))
                .requiresCorrectToolForDrops()
                .noOcclusion()
                .pushReaction(PushReaction.BLOCK);
    }

    private static BlockSpec spec(String name, String particle, String crystal) {
        return BlockSpec.of((provider, block) -> {
            ModelFile empty = provider.models().getBuilder(provider.name(block))
                    .texture("particle", provider.modLoc(particle));
            provider.getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder().modelFile(empty).build());
            provider.models().getBuilder(floatingModelName(name))
                    .parent(provider.models().getExistingFile(provider.mcLoc("block/block")))
                    .customLoader(ObjModelBuilder::begin)
                    .modelLocation(provider.modLoc("models/block/mithrilinecrystal.obj"))
                    .flipV(true)
                    .overrideMaterialLibrary(provider.modLoc("models/block/" + crystal + ".mtl"))
                    .end()
                    .texture("particle", provider.modLoc("block/model/" + crystal));
            provider.itemModels().withExistingParent(provider.name(block), provider.mcLoc("item/generated"))
                    .texture("layer0", provider.modLoc("block/icons/" + crystal));
        }).loot(ECCrystalPillars::bottomOnly);
    }

    private static void bottomOnly(ECBlockLoot loot, Block block) {
        loot.table(block, LootTable.lootTable().withPool(LootPool.lootPool()
                .setRolls(ConstantValue.exactly(1F))
                .add(LootItem.lootTableItem(block).when(LootItemBlockStatePropertyCondition.hasBlockStateProperties(block)
                        .setProperties(StatePropertiesPredicate.Builder.properties()
                                .hasProperty(TripleTallBlock.PART, TripleTallBlock.Part.BOTTOM))))
                .when(ExplosionCondition.survivesExplosion())));
    }

    // 翻译键沿用只放创造栏那时的 CreativeOnly 键名
    public static final class ShadePillarItem extends BlockItem {

        public ShadePillarItem(Block block) {
            super(block, new Item.Properties().rarity(Rarity.EPIC));
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.shade_crystal_pillar").withStyle(ChatFormatting.GRAY));
        }
    }

    public static List<DeferredBlock<MithrilineCrystalPillarBlock>> all() {
        return List.of(VOID_CRYSTAL_PILLAR, DEMONIC_CRYSTAL_PILLAR, SHADE_CRYSTAL_PILLAR);
    }
}
