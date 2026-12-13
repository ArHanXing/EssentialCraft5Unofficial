package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.MagicalChestBlock;
import com.flameforge.essentialcraft5.block.MagicalDisplayBlock;
import com.flameforge.essentialcraft5.blockentity.MagicalChestBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MagicalDisplayBlockEntity;
import com.flameforge.essentialcraft5.menu.MagicalChestMenu;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

// 方块实体都不继承 MRUBlockEntity：它的更新包是整份存档数据，会把箱子内容广播出去。
// 新旧注册名：chest（meta 0）→ magical_chest；chest（meta 1）→ void_chest；magicalDisplay → magical_display。
// 虚空箱和魔力箱同一套类，只换 MagicalChestBlock.Layout；方块实体类型和菜单类型各开一个，不动老存档里的 magical_chest。
// 三个方块原作都是 registerBlockSimple(…, 1, 1, 0)，先抗爆后硬度，换算成硬度 1、抗爆 1.0，透光。
public final class ECStorage {

    public static final DeferredBlock<MagicalChestBlock> MAGICAL_CHEST = ECBlocks.register("magical_chest",
            () -> new MagicalChestBlock(ECBlocks.machine(MapColor.COLOR_PURPLE, 1F, ECBlocks.legacyResistance(1F, 1F, true)),
                    MagicalChestBlock.Layout.MAGICAL, () -> ECStorage.MAGICAL_CHEST_BE.get(), () -> ECStorage.MAGICAL_CHEST_MENU.get()),
            BlockSpec.of((provider, block) -> {
                ModelFile particle = provider.models().getBuilder(provider.name(block))
                        .texture("particle", provider.modLoc("block/magicplatingblock"));
                provider.getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder().modelFile(particle).build());
                provider.itemModels().withExistingParent(provider.name(block), provider.modLoc("block/legacy_chest"))
                        .texture("chest", provider.modLoc("block/chests/magical"))
                        .texture("particle", provider.modLoc("block/magicplatingblock"));
            }));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MagicalChestBlockEntity>> MAGICAL_CHEST_BE =
            ECBlockEntities.type("magical_chest",
                    (pos, state) -> new MagicalChestBlockEntity(ECStorage.MAGICAL_CHEST_BE.get(), pos, state), MAGICAL_CHEST);

    public static final DeferredHolder<MenuType<?>, MenuType<MagicalChestMenu>> MAGICAL_CHEST_MENU = ECMenus.register("magical_chest",
            (containerId, playerInventory, buf) -> MagicalChestMenu.client(ECStorage.MAGICAL_CHEST_MENU.get(), containerId,
                    playerInventory, MagicalChestBlock.Layout.MAGICAL));

    public static final DeferredBlock<MagicalChestBlock> VOID_CHEST = ECBlocks.register("void_chest",
            () -> new MagicalChestBlock(ECBlocks.machine(MapColor.COLOR_BLACK, 1F, ECBlocks.legacyResistance(1F, 1F, true)),
                    MagicalChestBlock.Layout.VOID, () -> ECStorage.VOID_CHEST_BE.get(), () -> ECStorage.VOID_CHEST_MENU.get()),
            BlockSpec.of((provider, block) -> {
                ModelFile particle = provider.models().getBuilder(provider.name(block))
                        .texture("particle", provider.modLoc("block/voidstone"));
                provider.getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder().modelFile(particle).build());
                provider.itemModels().withExistingParent(provider.name(block), provider.modLoc("block/legacy_chest"))
                        .texture("chest", provider.modLoc("block/chests/void"))
                        .texture("particle", provider.modLoc("block/voidstone"));
            }));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MagicalChestBlockEntity>> VOID_CHEST_BE =
            ECBlockEntities.type("void_chest",
                    (pos, state) -> new MagicalChestBlockEntity(ECStorage.VOID_CHEST_BE.get(), pos, state), VOID_CHEST);

    public static final DeferredHolder<MenuType<?>, MenuType<MagicalChestMenu>> VOID_CHEST_MENU = ECMenus.register("void_chest",
            (containerId, playerInventory, buf) -> MagicalChestMenu.client(ECStorage.VOID_CHEST_MENU.get(), containerId,
                    playerInventory, MagicalChestBlock.Layout.VOID));

    public static final DeferredBlock<MagicalDisplayBlock> MAGICAL_DISPLAY = ECBlocks.register("magical_display",
            () -> new MagicalDisplayBlock(ECBlocks.machine(MapColor.NONE, 1F, ECBlocks.legacyResistance(1F, 1F, true)).noOcclusion(),
                    () -> ECStorage.MAGICAL_DISPLAY_BE.get()),
            BlockSpec.of((provider, block) -> {
                ModelFile model = provider.models().getExistingFile(provider.modLoc("block/magical_display"));
                provider.getVariantBuilder(block).forAllStates(state -> {
                    Direction facing = state.getValue(MagicalDisplayBlock.FACING);
                    int x = facing == Direction.DOWN ? 90 : facing == Direction.UP ? 270 : 0;
                    int y = switch (facing) {
                        case SOUTH -> 180;
                        case WEST -> 270;
                        case EAST -> 90;
                        default -> 0;
                    };
                    return ConfiguredModel.builder().modelFile(model).rotationX(x).rotationY(y).build();
                });
                provider.simpleBlockItem(block, model);
            }));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MagicalDisplayBlockEntity>> MAGICAL_DISPLAY_BE =
            ECBlockEntities.type("magical_display",
                    (pos, state) -> new MagicalDisplayBlockEntity(ECStorage.MAGICAL_DISPLAY_BE.get(), pos, state), MAGICAL_DISPLAY);

    private ECStorage() {
    }

    public static void init() {
    }
}
