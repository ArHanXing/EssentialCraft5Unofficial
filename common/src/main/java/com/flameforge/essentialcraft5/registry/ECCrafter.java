package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.CrafterBlock;
import com.flameforge.essentialcraft5.blockentity.CrafterBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.CraftingFrameItem;
import com.flameforge.essentialcraft5.menu.CrafterMenu;
import com.flameforge.essentialcraft5.menu.CraftingFrameMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

// 新旧注册名：device（meta 2，BlockRedstoneDeviceNotSided 按子类型拆开）→ crafter；craftingFrame → crafting_frame。
// 原作合成器硬度 1、抗爆 1，先硬度后抗爆，整块不透明。
// 手册「自动化」一章归本模块，ECRedstoneTools 交部件进来。
public final class ECCrafter {

    public static final DeferredBlock<CrafterBlock> CRAFTER = ECBlocks.register("crafter",
            () -> new CrafterBlock(ECBlocks.machine(MapColor.STONE, 1F, ECBlocks.legacyResistance(1F, 1F, false))),
            BlockSpec.of(BlockSpec.cubeAll("block/crafter")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CrafterBlockEntity>> CRAFTER_BE =
            ECBlockEntities.type("crafter", CrafterBlockEntity::new, CRAFTER);

    public static final DeferredHolder<MenuType<?>, MenuType<CrafterMenu>> CRAFTER_MENU =
            ECMenus.register("crafter", CrafterMenu::new);

    public static final DeferredItem<CraftingFrameItem> CRAFTING_FRAME = ECItems.register("crafting_frame",
            () -> new CraftingFrameItem(new Item.Properties().stacksTo(1)),
            ItemSpec.generated("item/itemcrafter"));

    public static final DeferredHolder<MenuType<?>, MenuType<CraftingFrameMenu>> CRAFTING_FRAME_MENU =
            ECMenus.register("crafting_frame", CraftingFrameMenu::new);

    private ECCrafter() {
    }

    public static void init() {
        ECConfig.machine(CrafterBlockEntity.Config::define);
    }
}
