package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.MatrixAbsorberBlock;
import com.flameforge.essentialcraft5.blockentity.MatrixAbsorberBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.SoulStoneItem;
import com.flameforge.essentialcraft5.menu.MatrixAbsorberMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

// MRU 的起点。地面物品仪式（ritual.GroundRituals）：四种元素凝聚块、钻石给 MRU 聚集体 +5000、绿宝石 → 灵魂石；
// UBMRU 杀怪获得、杀玩家夺取、死亡清零（player.UBMRUEvents）；矩阵换能器把 UBMRU 按 10:1 换成 MRU。
// 新旧注册名：soulStone:0 → soul_stone；matrixAbsorber → matrix_absorber（英文显示名 Matrix Destructor）。
public final class ECBootstrap {

    // 原作 meta 1 的灌注版不移植
    public static final DeferredItem<SoulStoneItem> SOUL_STONE = ECItems.register("soul_stone",
            () -> new SoulStoneItem(new Item.Properties().stacksTo(1)),
            ItemSpec.generated("item/matrix/soulstone"));

    public static final DeferredBlock<MatrixAbsorberBlock> MATRIX_ABSORBER = ECBlocks.register("matrix_absorber",
            () -> new MatrixAbsorberBlock(ECBlocks.machine(MapColor.COLOR_PURPLE, 1F, ECBlocks.legacyResistance(1F, 1F, true))
                    .noOcclusion()),
            BlockSpec.of(BlockSpec.obj("matrixabsorber", "block/model/matrixabsorber")));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MatrixAbsorberBlockEntity>> MATRIX_ABSORBER_BE =
            ECBlockEntities.type("matrix_absorber", MatrixAbsorberBlockEntity::new, MATRIX_ABSORBER);
    public static final DeferredHolder<MenuType<?>, MenuType<MatrixAbsorberMenu>> MATRIX_ABSORBER_MENU =
            ECMenus.register("matrix_absorber", MatrixAbsorberMenu::new);

    private ECBootstrap() {
    }

    public static void init() {
        ECConfig.machine(MatrixAbsorberBlockEntity.Config::define);
    }
}
