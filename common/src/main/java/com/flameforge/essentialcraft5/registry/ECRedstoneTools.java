package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.MetadataManagerBlock;
import com.flameforge.essentialcraft5.block.MimicBlock;
import com.flameforge.essentialcraft5.block.RedstoneTransmitterBlock;
import com.flameforge.essentialcraft5.block.camo.Camo;
import com.flameforge.essentialcraft5.blockentity.MimicBlockEntity;
import com.flameforge.essentialcraft5.blockentity.RedstoneTransmitterBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.RedstoneTransmitterMenu;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

// 新旧名：redstoneTransmitter → redstone_transmitter；metadataManager → metadata_manager（原作叫元数据管理器），mimic 不变。
// 都只动自己这一格，不需要主人、不探测领地；红石传递器靠绑定宝石绑定时对目标格 canEdit，之后只读已加载区块里的红石信号。
// 原作：拟态方块 setResistance(15).setHardness(3).setLightOpacity(15)；传递器、检测器 registerBlockSimple 0,0,0 / 1,1,15。
// 拟态方块进 essentialcraft5:mimic_blacklist、minecraft:prevent_mob_spawning_inside；伪装渲染由框架 client/camo 统一做。
public final class ECRedstoneTools {

    // 没有碰撞箱但液体流不进来（forceSolidOn）；面结实、寻路当墙在 MimicBlock 里覆盖，照原作 ROCK / SOLID
    public static final DeferredBlock<MimicBlock> MIMIC = ECBlocks.register("mimic",
            () -> new MimicBlock(ECBlocks.machine(MapColor.STONE, 3F, ECBlocks.legacyResistance(3F, 15F, true))
                    .noOcclusion()
                    .forceSolidOn()
                    .isValidSpawn((state, level, pos, type) -> false)
                    .isSuffocating((state, level, pos) -> false)
                    .isViewBlocking((state, level, pos) -> false)
                    .isRedstoneConductor((state, level, pos) -> false)),
            BlockSpec.of(BlockSpec.cubeAll("block/mimic")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MimicBlockEntity>> MIMIC_BE =
            ECBlockEntities.type("mimic", MimicBlockEntity::new, MIMIC);

    public static final DeferredBlock<RedstoneTransmitterBlock> REDSTONE_TRANSMITTER = ECBlocks.register("redstone_transmitter",
            () -> new RedstoneTransmitterBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .sound(SoundType.STONE)
                    .instabreak()
                    .noOcclusion()
                    .forceSolidOn()
                    .isRedstoneConductor((state, level, pos) -> false)),
            BlockSpec.of((provider, block) -> {
                ModelFile model = provider.models().getExistingFile(provider.modLoc("block/redstone_transmitter"));
                provider.getVariantBuilder(block).forAllStatesExcept(state -> {
                    Direction facing = state.getValue(RedstoneTransmitterBlock.FACING);
                    return ConfiguredModel.builder().modelFile(model)
                            .rotationX(rotationX(facing)).rotationY(rotationY(facing)).build();
                }, RedstoneTransmitterBlock.POWER);
                provider.simpleBlockItem(block, model);
            }));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RedstoneTransmitterBlockEntity>> REDSTONE_TRANSMITTER_BE =
            ECBlockEntities.type("redstone_transmitter", RedstoneTransmitterBlockEntity::new, REDSTONE_TRANSMITTER);

    public static final DeferredHolder<MenuType<?>, MenuType<RedstoneTransmitterMenu>> REDSTONE_TRANSMITTER_MENU =
            ECMenus.register("redstone_transmitter", RedstoneTransmitterMenu::new);

    public static final DeferredBlock<MetadataManagerBlock> METADATA_MANAGER = ECBlocks.register("metadata_manager",
            () -> new MetadataManagerBlock(ECBlocks.machine(MapColor.STONE, 1F, ECBlocks.legacyResistance(1F, 1F, true))
                    .isRedstoneConductor((state, level, pos) -> false)),
            BlockSpec.of((provider, block) -> {
                ModelFile model = provider.models().orientable(provider.name(block),
                        provider.tex("block/fortifiedstone"), provider.tex("block/metadatamanager"), provider.tex("block/fortifiedstone"));
                provider.getVariantBuilder(block).forAllStatesExcept(state -> {
                    Direction facing = state.getValue(MetadataManagerBlock.FACING);
                    return ConfiguredModel.builder().modelFile(model)
                            .rotationX(rotationX(facing)).rotationY(rotationY(facing)).uvLock(true).build();
                }, MetadataManagerBlock.POWER);
                provider.simpleBlockItem(block, model);
            }));

    private ECRedstoneTools() {
    }

    private static int rotationX(Direction facing) {
        return switch (facing) {
            case DOWN -> 90;
            case UP -> 270;
            default -> 0;
        };
    }

    private static int rotationY(Direction facing) {
        return switch (facing) {
            case SOUTH -> 180;
            case WEST -> 270;
            case EAST -> 90;
            default -> 0;
        };
    }

    public static void init() {
        ECConfig.machine(RedstoneTransmitterBlockEntity.Config::define);
        Camo.registerCamoBlock(MIMIC);
    }
}
