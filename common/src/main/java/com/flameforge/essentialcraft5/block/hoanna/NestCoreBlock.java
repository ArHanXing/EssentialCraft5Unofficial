package com.flameforge.essentialcraft5.block.hoanna;

import com.flameforge.essentialcraft5.blockentity.NestCoreBlockEntity;
import com.flameforge.essentialcraft5.registry.ECHoannaFramework;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.Locale;

// 挖走普通破坏流程，领地保护管得到；挖掉什么都不掉。
// PHASE 只由方块实体改，方块只改自己的状态、不碰别的格子
public class NestCoreBlock extends BaseEntityBlock {

    public enum Phase implements StringRepresentable {
        ARMED,
        ACTIVE,
        DORMANT;

        private final String id = name().toLowerCase(Locale.ROOT);

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    public static final EnumProperty<Phase> PHASE = EnumProperty.create("phase", Phase.class);

    private static final DustParticleOptions EMBER = new DustParticleOptions(new Vector3f(0.45F, 0.06F, 0.05F), 1.0F);

    public NestCoreBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PHASE, Phase.ARMED));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return MapCodec.unit(this);
    }

    public static int lightLevel(BlockState state) {
        return switch (state.getValue(PHASE)) {
            case ARMED -> 4;
            case ACTIVE -> 7;
            case DORMANT -> 0;
        };
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PHASE);
    }

    /** BaseEntityBlock 默认不画方块模型 */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new NestCoreBlockEntity(pos, state);
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ECHoannaFramework.NEST_CORE_BE.get(), NestCoreBlockEntity::serverTick);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(PHASE) != Phase.ARMED || random.nextInt(3) != 0) {
            return;
        }
        level.addParticle(EMBER, pos.getX() + 0.2D + random.nextDouble() * 0.6D, pos.getY() + 1.05D, pos.getZ() + 0.2D + random.nextDouble() * 0.6D,
                0D, 0.02D, 0D);
    }
}
