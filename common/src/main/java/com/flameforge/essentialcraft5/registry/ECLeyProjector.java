package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.LeyProjectorBlock;
import com.flameforge.essentialcraft5.blockentity.LeyProjectorBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.LeyProjectorMenu;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

// 原作魔力采石场的继承者，原作 magicalQuarry 维持 removed；世界里一格不动，用 MRU 投影出所在维度岩层会有的矿。
// 方块照原作 registerBlockSimple(…, 1, 1, 0)：硬度 1、抗爆按 1.12 规则换算、不透光度 0。
// 模型是原作 magicalquarry.json，导入后 cube_7 下表面的 #-1 换成 #3：原作模型的 bug，照原样会画成紫黑块。
// 投影表由 tools/gen/ley_projector_tables.py 生成，改数值改脚本再重跑。
public final class ECLeyProjector {

    public static final DeferredBlock<LeyProjectorBlock> LEY_PROJECTOR = ECBlocks.register("ley_projector",
            () -> new LeyProjectorBlock(ECBlocks.machine(MapColor.COLOR_PURPLE, 1F, ECBlocks.legacyResistance(1F, 1F, true))
                    .noOcclusion()),
            BlockSpec.of(BlockSpec.existing("ley_projector")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LeyProjectorBlockEntity>> LEY_PROJECTOR_BE =
            ECBlockEntities.type("ley_projector", LeyProjectorBlockEntity::new, LEY_PROJECTOR);

    public static final DeferredHolder<MenuType<?>, MenuType<LeyProjectorMenu>> LEY_PROJECTOR_MENU =
            ECMenus.register("ley_projector", LeyProjectorMenu::new);

    /** 透镜格收的物品（淡青宝石）：放 1 个 = 投影出的矿按时运 I 掉落 */
    public static final TagKey<Item> LENSES = ECTags.modItem("ley_projector_lenses");

    private ECLeyProjector() {
    }

    public static void init() {
        ECConfig.machine(LeyProjectorBlockEntity.Config::define);
    }
}
