package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.MRUConverterBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MRUConverterBlockEntity.ConverterTier;
import com.flameforge.essentialcraft5.blockentity.MRUConverterBlockEntity.Mode;
import com.flameforge.essentialcraft5.compat.botania.ManaBridge;
import com.flameforge.essentialcraft5.item.creative.CreativeOnly;
import com.flameforge.essentialcraft5.registry.BlockSpec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.client.model.generators.ConfiguredModel;
import net.minecraftforge.client.model.generators.ModelFile;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 两个属性只由方块实体改，改时只发客户端更新、不发邻居更新：不然邻居的 neighborChanged 又回头作废自己的能力缓存。
// 放下的时间决定每人全服台数的先后，同地脉凝聚器，Ctrl+中键复制出来的也改成现在。
// 打开界面时额外数据里再写档位序号：客户端菜单按它定槽数（无尽档没有宝石槽），不依赖客户端世界里的方块。
public class MRUConverterBlock extends MachineBlock<MRUConverterBlockEntity> {

    public static final EnumProperty<Mode> MODE = EnumProperty.create("mode", Mode.class);
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    private final ConverterTier tier;

    public MRUConverterBlock(ConverterTier tier, Properties properties) {
        super(properties, false);
        this.tier = tier;
        registerDefaultState(stateDefinition.any().setValue(MODE, Mode.ENERGY).setValue(ACTIVE, false));
    }

    public ConverterTier tier() {
        return tier;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(MODE, ACTIVE);
    }

    @Override
    protected BlockEntityType<MRUConverterBlockEntity> blockEntityType() {
        return tier.blockEntityType();
    }

    @SuppressWarnings("deprecation")
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof MRUConverterBlockEntity be) {
            NetworkHooks.openScreen(serverPlayer, be, buf -> {
                buf.writeBlockPos(pos);
                buf.writeByte(tier.ordinal());
            });
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof MRUConverterBlockEntity be) {
            be.markPlaced(level.getGameTime());
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos fromPos, boolean isMoving) {
        super.neighborChanged(state, level, pos, neighborBlock, fromPos, isMoving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof MRUConverterBlockEntity be) {
            be.onNeighborChanged(fromPos);
        }
    }

    @Override
    public void onNeighborChange(BlockState state, LevelReader level, BlockPos pos, BlockPos neighbor) {
        super.onNeighborChange(state, level, pos, neighbor);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof MRUConverterBlockEntity be) {
            be.onNeighborChanged(neighbor);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        boolean botania = ModList.get() != null && ModList.get().isLoaded(ManaBridge.MODID);
        String fe = MRUConverterBlockEntity.formatMilli(tier.outputMilli(Mode.ENERGY));
        String mana = MRUConverterBlockEntity.formatMilli(tier.outputMilli(Mode.MANA));
        if (tier == ConverterTier.INFINITE) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.creative.infinite_mru_converter").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("tooltip.essentialcraft5.mru_converter.infinite_rate", fe).withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.mru_converter").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("tooltip.essentialcraft5.mru_converter.rate", tier.maxPerTick(), fe).withStyle(ChatFormatting.GRAY));
        }
        if (botania && tier.outputMilli(Mode.MANA) > 0) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.mru_converter.rate_mana", mana).withStyle(ChatFormatting.GRAY));
        }
        if (tier == ConverterTier.INFINITE) {
            tooltip.add(CreativeOnly.tooltipLine());
        }
    }

    // 贴图取 block/mru_converter/<prefix>_{top,bottom,side} 和 port_{energy,mana}[_active]，
    // 画师的图按这些文件名覆盖，模型不用再改
    public static BlockSpec.ModelGen models(String prefix) {
        return (provider, block) -> {
            String name = provider.name(block);
            String base = "block/mru_converter/" + prefix;
            ModelFile[][] files = new ModelFile[Mode.values().length][2];
            for (Mode mode : Mode.values()) {
                for (int active = 0; active < 2; active++) {
                    String suffix = "_" + mode.getSerializedName() + (active == 1 ? "_active" : "");
                    files[mode.ordinal()][active] = provider.models()
                            .withExistingParent(name + suffix, provider.modLoc("block/mru_converter_base"))
                            .texture("top", provider.tex(base + "_top"))
                            .texture("bottom", provider.tex(base + "_bottom"))
                            .texture("side", provider.tex(base + "_side"))
                            .texture("particle", provider.tex(base + "_side"))
                            .texture("port", provider.tex("block/mru_converter/port" + suffix))
                            .renderType("cutout");
                }
            }
            provider.getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder()
                    .modelFile(files[state.getValue(MODE).ordinal()][state.getValue(ACTIVE) ? 1 : 0]).build());
            provider.simpleBlockItem(block, files[Mode.ENERGY.ordinal()][0]);
        };
    }
}
