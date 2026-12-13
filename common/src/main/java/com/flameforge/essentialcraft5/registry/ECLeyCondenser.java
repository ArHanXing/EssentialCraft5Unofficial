package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.LeyCondenserBlock;
import com.flameforge.essentialcraft5.blockentity.LeyCondenserBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.LeyCondenserMenu;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

// EC5 新机器，原作没有：后期按需凝聚指定的原版矿物和下界之星，世界里一格不动；配方吃掉一台地脉投影仪，要数学核心。
// 方块属性照投影仪（硬度 1、抗爆按 1.12 规则换算、透天空光）；模型继承投影仪，只换外壳贴图。
public final class ECLeyCondenser {

    public static final DeferredBlock<LeyCondenserBlock> LEY_CONDENSER = ECBlocks.register("ley_condenser",
            () -> new LeyCondenserBlock(ECBlocks.machine(MapColor.COLOR_PURPLE, 1F, ECBlocks.legacyResistance(1F, 1F, true))
                    .noOcclusion()),
            BlockSpec.of(BlockSpec.existing("ley_condenser")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LeyCondenserBlockEntity>> LEY_CONDENSER_BE =
            ECBlockEntities.type("ley_condenser", LeyCondenserBlockEntity::new, LEY_CONDENSER);

    public static final DeferredHolder<MenuType<?>, MenuType<LeyCondenserMenu>> LEY_CONDENSER_MENU =
            ECMenus.register("ley_condenser", LeyCondenserMenu::new);

    /** 四种数学核心（加 / 减 / 乘 / 除法核心）：凝聚器配方里任选一种 */
    public static final TagKey<Item> MATH_CORES = ECTags.modItem("math_cores");

    private ECLeyCondenser() {
    }

    public static void init() {
        ECConfig.machine(LeyCondenserBlockEntity.Config::define);
    }
}
