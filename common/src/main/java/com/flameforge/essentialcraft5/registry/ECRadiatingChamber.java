package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.RadiatingChamberBlock;
import com.flameforge.essentialcraft5.blockentity.RadiatingChamberBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.RadiatingChamberMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 辐射仓模块：radiatingChamber → radiating_chamber（方块、方块实体、菜单同名）。
 * <p>
 * 配方类型 essentialcraft5:radiating_chamber 在 ECRecipes（框架），配方是
 * data/essentialcraft5/recipes/radiating_chamber/ 下的 JSON（原作 RecipesCore.registerRadiatingChamber 的 14 条 + 机器本身的工作台配方）。
 * 客户端部分（界面、BER）见 client/RadiatingChamberClient。
 */
public final class ECRadiatingChamber {

    // 原作 registerBlockSimple 的参数先抗爆后硬度，抗爆换算成 1.0；不透光度 0，透天空光
    public static final DeferredBlock<RadiatingChamberBlock> RADIATING_CHAMBER = ECBlocks.register("radiating_chamber",
            () -> new RadiatingChamberBlock(ECBlocks.machine(MapColor.GOLD, 1F, ECBlocks.legacyResistance(1F, 1F, true)).noOcclusion()),
            BlockSpec.of(BlockSpec.obj("radiatingchamber", "block/model/radiatingchamber")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RadiatingChamberBlockEntity>> RADIATING_CHAMBER_BE =
            ECBlockEntities.type("radiating_chamber", RadiatingChamberBlockEntity::new, RADIATING_CHAMBER);

    public static final DeferredHolder<MenuType<?>, MenuType<RadiatingChamberMenu>> RADIATING_CHAMBER_MENU =
            ECMenus.register("radiating_chamber", RadiatingChamberMenu::new);

    private ECRadiatingChamber() {
    }

    public static void init() {
        ECConfig.machine(RadiatingChamberBlockEntity.Config::define);
    }
}
