package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.CrystalFormerBlock;
import com.flameforge.essentialcraft5.block.ElementalCrystalBlock;
import com.flameforge.essentialcraft5.blockentity.CrystalFormerBlockEntity;
import com.flameforge.essentialcraft5.blockentity.ElementalCrystalBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.ElementalCrystalItem;
import com.flameforge.essentialcraft5.menu.CrystalFormerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.CopyNbtFunction;
import net.minecraft.world.level.storage.loot.predicates.ExplosionCondition;
import net.minecraft.world.level.storage.loot.providers.nbt.ContextNbtProvider;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraftforge.client.model.generators.ItemModelBuilder;
import net.minecraftforge.client.model.generators.ModelFile;
import net.minecraftforge.registries.RegistryObject;

// elementalCrystal → elemental_crystal，物品是 ElementalCrystalItem；crystalFormer → crystal_former，方块实体、菜单同名。
// 水晶的大小和四元素存在方块实体里，挖下来走战利品表的 copy_nbt 放进 BlockEntityTag，放回去时原版 BlockItem 自动读回。
// 别的模块（ECEssence 的水晶控制器、提取器）只通过 api/IElementalCrystal 读写水晶，不 import 这里的类。
// 月亮井本身在 ECBlocks，这里只加它的工作台配方。
public final class ECCrystal {

    // 21 档对应原作 elementalcrystalinv 的 size=0~20
    private static final String ICON = "block/icons/elementalcrystal";

    // 碰撞箱是整格，但原作 isFullCube=false：1.20.1 的导红石、窒息、挡视线默认看碰撞箱是不是整格，不关掉的话水晶会被拉杆、红石粉充能，贴着它的机器就红石停机，所以照原版玻璃显式关掉。
    // 物品模型 1~20 档的覆盖从小到大写，后面的优先。
    // 原作挖下来和支撑方块没了是两条掉落路径，后者丢数据，这里统一走战利品表。
    public static final RegistryObject<ElementalCrystalBlock> ELEMENTAL_CRYSTAL = ECBlocks.register("elemental_crystal",
            () -> new ElementalCrystalBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .sound(SoundType.STONE)
                    .strength(3F, ECBlocks.legacyResistance(3F, 15F, false))
                    .requiresCorrectToolForDrops()
                    .noOcclusion()
                    .isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false)
                    .isViewBlocking((state, level, pos) -> false)
                    .lightLevel(ElementalCrystalBlock::lightEmission)),
            BlockSpec.of((provider, block) -> {
                ModelFile model = provider.models().getBuilder("elemental_crystal")
                        .texture("particle", provider.mcLoc("block/glass"));
                provider.simpleBlock(block, model);
                ItemModelBuilder item = provider.itemModels().withExistingParent("elemental_crystal", provider.mcLoc("item/generated"))
                        .texture("layer0", provider.modLoc(ICON + 0));
                for (int stage = 1; stage <= ElementalCrystalItem.STAGES; stage++) {
                    ModelFile stageModel = provider.itemModels().withExistingParent("elemental_crystal_" + stage, provider.mcLoc("item/generated"))
                            .texture("layer0", provider.modLoc(ICON + stage));
                    item.override().predicate(ElementalCrystalItem.SIZE_PREDICATE, ElementalCrystalItem.stageThreshold(stage)).model(stageModel).end();
                }
            }).loot((loot, block) -> {
                CopyNbtFunction.Builder copy = CopyNbtFunction.copyData(ContextNbtProvider.BLOCK_ENTITY);
                for (String key : ElementalCrystalBlockEntity.DATA_KEYS) {
                    copy.copy(key, "BlockEntityTag." + key);
                }
                loot.table(block, LootTable.lootTable().withPool(LootPool.lootPool()
                        .setRolls(ConstantValue.exactly(1F))
                        .when(ExplosionCondition.survivesExplosion())
                        .add(LootItem.lootTableItem(block).apply(copy))));
            }).item(block -> new ElementalCrystalItem(block, new Item.Properties())));

    public static final RegistryObject<BlockEntityType<ElementalCrystalBlockEntity>> ELEMENTAL_CRYSTAL_BE =
            ECBlockEntities.type("elemental_crystal", ElementalCrystalBlockEntity::new, ELEMENTAL_CRYSTAL);

    // OBJ 模型照原作 blockstate 要 flip-v；顶上 4 颗小水晶由 BER 画，和元素水晶共用模型
    public static final RegistryObject<CrystalFormerBlock> CRYSTAL_FORMER = ECBlocks.register("crystal_former",
            () -> new CrystalFormerBlock(ECBlocks.machine(MapColor.STONE, 1F, ECBlocks.legacyResistance(1F, 1F, true)).noOcclusion()),
            BlockSpec.of(BlockSpec.obj("crystalformer", "block/model/crystalformer")));

    public static final RegistryObject<BlockEntityType<CrystalFormerBlockEntity>> CRYSTAL_FORMER_BE =
            ECBlockEntities.type("crystal_former", CrystalFormerBlockEntity::new, CRYSTAL_FORMER);

    public static final RegistryObject<MenuType<CrystalFormerMenu>> CRYSTAL_FORMER_MENU =
            ECMenus.register("crystal_former", CrystalFormerMenu::new);

    private ECCrystal() {
    }

    public static void init() {
        ECConfig.machine(ElementalCrystalBlockEntity.Config::define);
        ECConfig.machine(CrystalFormerBlockEntity.Config::define);
    }
}
