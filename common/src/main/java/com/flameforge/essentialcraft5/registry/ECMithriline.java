package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.CreativeESPEStorageBlock;
import com.flameforge.essentialcraft5.block.DyeableBlock;
import com.flameforge.essentialcraft5.block.MithrilineCrystalPillarBlock;
import com.flameforge.essentialcraft5.block.MithrilineFurnaceBlock;
import com.flameforge.essentialcraft5.block.TripleTallBlock;
import com.flameforge.essentialcraft5.blockentity.CreativeESPEStorageBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MithrilineCrystalPillarBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MithrilineFurnaceBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.MithrilineFurnaceMenu;
import com.flameforge.essentialcraft5.recipe.MithrilineFurnaceRecipe;
import com.flameforge.essentialcraft5.structure.StructurePattern;
import com.flameforge.essentialcraft5.structure.StructurePatterns;
import net.minecraft.advancements.critereon.StatePropertiesPredicate;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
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
import net.neoforged.neoforge.client.model.generators.BlockModelBuilder;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 米斯莱与 ESPE 模块：米斯莱锭 / 水晶 / 板、米斯莱护板、米斯莱水晶（三格高的 ESPE 源）、
 * 米斯莱熔炉（新配方类型 {@code essentialcraft5:mithriline_furnace}）、创造 ESPE 源。
 * <p>
 * 新旧注册名（总表见 tools/id_map_*.json）：
 * <ul>
 *   <li>genItem:50 / 48 / 49 → mithriline_ingot / mithriline_crystal / mithriline_plate</li>
 *   <li>invertedPlating（BlockDyeable，字段名 invertedBlock）→ mithriline_plating</li>
 *   <li>mithrilineCrystal:0（BlockMithrilineCrystal，TYPE=mithriline，meta%3 是三段）→ mithriline_crystal_pillar
 *       （物品 genItem:48 已经叫 mithriline_crystal，方块加 _pillar；淡青 / 虚空 / 恶魔 / 暗渎四种在 ECCrystalPillars 里）</li>
 *   <li>mithrilineFurnace → mithriline_furnace；device:8（TileCreativeESPESource）→ creative_espe_storage</li>
 * </ul>
 * 工作台配方在 data/essentialcraft5/recipes/mithriline/，熔炉转化表在 recipes/mithriline/furnace/（tools/gen/mithriline_furnace_recipes.py 生成，
 * 改表后重跑），标签在 tools/tags/ecmithriline.json（米斯莱板进 essentialcraft5:plates/magic、米斯莱护板进富集仓外壳 essentialcraft5:mrucuec_casing），
 * 界面和手册文字在 tools/lang/keys/ecmithriline.json，手册章节 assets/essentialcraft5/guide/mithriline.json。
 * 客户端部分（熔炉界面、水晶柱 BER、手册配方画法）见 client/MithrilineClient。
 */
public final class ECMithriline {

    public static final DeferredItem<Item> MITHRILINE_INGOT = item("mithriline_ingot", "item/misc/mithrilineingot");
    public static final DeferredItem<Item> MITHRILINE_CRYSTAL = item("mithriline_crystal", "item/misc/mithrilinecrystal");
    public static final DeferredItem<Item> MITHRILINE_PLATE = item("mithriline_plate", "item/misc/mithrilineplate");

    // 原作 setHardness(4).setResistance(100)，抗爆换算成 60
    public static final DeferredBlock<DyeableBlock> MITHRILINE_PLATING = ECBlocks.register("mithriline_plating",
            () -> new DyeableBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GREEN)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(4F, ECBlocks.legacyResistance(4F, 100F, false))
                    .requiresCorrectToolForDrops(), false),
            BlockSpec.of(dyeableModel("block/invertedplatingblock")));

    // 物品用原作的平面图标：原作只有装了 CodeChickenLib 才用 3D 的物品渲染器
    // 别的柱子（淡青 / 虚空 / 恶魔 / 暗渎）复用方块实体类、各自注册类型，都要进 essentialcraft5:espe_pillars 标签
    public static final DeferredBlock<MithrilineCrystalPillarBlock> MITHRILINE_CRYSTAL_PILLAR = ECBlocks.register("mithriline_crystal_pillar",
            () -> new MithrilineCrystalPillarBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GREEN)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .sound(SoundType.GLASS)
                    .strength(1F, ECBlocks.legacyResistance(1F, 1F, false))
                    .requiresCorrectToolForDrops()
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK),
                    // 类型字段在后面，lambda 里要写类名限定，否则是非法前向引用
                    MithrilineCrystalPillarBlock.Tier.MITHRILINE, () -> ECMithriline.MITHRILINE_CRYSTAL_PILLAR_BE.get()),
            BlockSpec.of((provider, block) -> {
                ModelFile empty = provider.models().getBuilder(provider.name(block))
                        .texture("particle", provider.modLoc("block/invertedplatingblock"));
                provider.getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder().modelFile(empty).build());
                provider.objModel("mithriline_crystal_pillar_floating", "mithrilinecrystal", "block/model/mithrilinecrystal");
                provider.itemModels().withExistingParent(provider.name(block), provider.mcLoc("item/generated"))
                        .texture("layer0", provider.modLoc("block/icons/mithrilinecrystal"));
            }).loot((loot, block) -> loot.table(block, LootTable.lootTable().withPool(LootPool.lootPool()
                    .setRolls(ConstantValue.exactly(1F))
                    .add(LootItem.lootTableItem(block).when(LootItemBlockStatePropertyCondition.hasBlockStateProperties(block)
                            .setProperties(StatePropertiesPredicate.Builder.properties()
                                    .hasProperty(TripleTallBlock.PART, TripleTallBlock.Part.BOTTOM))))
                    .when(ExplosionCondition.survivesExplosion())))));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MithrilineCrystalPillarBlockEntity>> MITHRILINE_CRYSTAL_PILLAR_BE =
            ECBlockEntities.type("mithriline_crystal_pillar", MithrilineCrystalPillarBlockEntity::new, MITHRILINE_CRYSTAL_PILLAR);

    // 原作 registerBlockSimple 的参数先抗爆后硬度，抗爆换算成 1.0；不透光度 1，不透天空光
    public static final DeferredBlock<MithrilineFurnaceBlock> MITHRILINE_FURNACE = ECBlocks.register("mithriline_furnace",
            () -> new MithrilineFurnaceBlock(ECBlocks.machine(MapColor.COLOR_GREEN, 1F, ECBlocks.legacyResistance(1F, 1F, true)).noOcclusion()),
            BlockSpec.of(BlockSpec.obj("mithrilinefurnace", "block/model/mithrilinefurnace")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MithrilineFurnaceBlockEntity>> MITHRILINE_FURNACE_BE =
            ECBlockEntities.type("mithriline_furnace", MithrilineFurnaceBlockEntity::new, MITHRILINE_FURNACE);

    public static final DeferredHolder<MenuType<?>, MenuType<MithrilineFurnaceMenu>> MITHRILINE_FURNACE_MENU =
            ECMenus.register("mithriline_furnace", MithrilineFurnaceMenu::new);

    // 原作 setHardness(1).setResistance(1)，抗爆换算成 0.6
    public static final DeferredBlock<CreativeESPEStorageBlock> CREATIVE_ESPE_STORAGE = ECBlocks.register("creative_espe_storage",
            () -> new CreativeESPEStorageBlock(ECBlocks.machine(MapColor.STONE, 1F, ECBlocks.legacyResistance(1F, 1F, false))),
            BlockSpec.of(BlockSpec.cubeAll("block/creativeespestorage")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CreativeESPEStorageBlockEntity>> CREATIVE_ESPE_STORAGE_BE =
            ECBlockEntities.type("creative_espe_storage", CreativeESPEStorageBlockEntity::new, CREATIVE_ESPE_STORAGE);

    public static final DeferredHolder<RecipeType<?>, RecipeType<MithrilineFurnaceRecipe>> MITHRILINE_FURNACE_TYPE = ECRecipes.type("mithriline_furnace");
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<MithrilineFurnaceRecipe>> MITHRILINE_FURNACE_SERIALIZER =
            ECRecipes.serializer("mithriline_furnace", MithrilineFurnaceRecipe.Serializer::new);

    // 结构必须写在它引用的方块字段之后

    // 不参与结构判定，只画进手册、给熔炉列抽 ESPE 的位置
    public static final StructurePattern.Rule FURNACE_PILLAR = StructurePattern.Rule
            .block(MITHRILINE_CRYSTAL_PILLAR, "structure.essentialcraft5.mithriline_furnace.pillar").optional();

    // 同原作 isStructureCorrect：熔炉正下方那格不要求，护板颜色随意；四面对称，按北向写
    public static final StructurePattern FURNACE_STRUCTURE = StructurePatterns.register(EssentialCraft5.id("mithriline_furnace"),
            StructurePattern.builder()
                    .where('P', StructurePattern.Rule.block(MITHRILINE_PLATING, "structure.essentialcraft5.mithriline_furnace.plating"))
                    .where('C', FURNACE_PILLAR)
                    .where('F', StructurePattern.Rule.block(MITHRILINE_FURNACE))
                    .anchor('F')
                    .layer("  P  ", " PPP ", "PP PP", " PPP ", "  P  ")
                    .layer("P P P", " C C ", "P F P", " C C ", "P P P")
                    .layer("P C P", "     ", "C C C", "     ", "P C P")
                    .layer("C   C", "     ", "     ", "     ", "C   C")
                    .build());

    private ECMithriline() {
    }

    public static void init() {
        ECConfig.machine(MithrilineCrystalPillarBlockEntity.Config::define);
        ECConfig.machine(MithrilineFurnaceBlockEntity.Config::define);
        ECConfig.machine(CreativeESPEStorageBlockEntity.Config::define);
    }

    private static DeferredItem<Item> item(String name, String texture) {
        return ECItems.register(name, () -> new Item(new Item.Properties()), ItemSpec.generated(texture));
    }

    private static BlockSpec.ModelGen dyeableModel(String texture) {
        return (provider, block) -> {
            ResourceLocation tex = provider.tex(texture);
            BlockModelBuilder model = provider.models().withExistingParent(provider.name(block), provider.modLoc("block/cube_colored"))
                    .texture("particle", tex);
            for (Direction direction : Direction.values()) {
                model.texture(direction.getSerializedName(), tex);
            }
            provider.simpleBlockWithItem(block, model);
        };
    }
}
