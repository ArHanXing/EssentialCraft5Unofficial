package com.flameforge.essentialcraft5.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

// 照原版门、高花：上面两格都放得下才让放，玩家放的在 setPlacedBy 补、不经过玩家的在 onPlace 补，只补放得下的格子，不覆盖已有方块。
// 任何一段没了相邻段在 updateShape 跟着变空气；只有底座有方块实体和掉落，拆哪段都只掉一份；创造模式或工具不对时先把底座不掉落地清掉。
// 原作 onBlockAdded 把上两格直接设成中段，会覆盖上方方块，敲最上面那格还会连带删掉再上面一格、底座留着能再挖一份，所以重写。
// 子类写 newBlockEntity（通常只给底座）、形状、只在 part=bottom 掉落的战利品表，方块属性写 pushReaction(PushReaction.BLOCK)，免得三段被推散。
public abstract class TripleTallBlock extends BaseEntityBlock {

    public enum Part implements StringRepresentable {
        BOTTOM,
        MIDDLE,
        TOP;

        private static final Part[] VALUES = values();

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public int height() {
            return ordinal();
        }

        @Nullable
        public Part above() {
            return this == TOP ? null : VALUES[ordinal() + 1];
        }

        @Nullable
        public Part below() {
            return this == BOTTOM ? null : VALUES[ordinal() - 1];
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    protected TripleTallBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PART, Part.BOTTOM));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return MapCodec.unit(this);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART);
    }

    public static boolean isBottom(BlockState state) {
        return state.getValue(PART) == Part.BOTTOM;
    }

    public static BlockPos bottomOf(BlockPos pos, BlockState state) {
        return pos.below(state.getValue(PART).height());
    }

    /** BaseEntityBlock 默认不渲染方块模型（INVISIBLE），改回 MODEL：破坏粒子、子类的方块模型要靠它 */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();
        if (pos.getY() < level.getMaxBuildHeight() - 2
                && level.getBlockState(pos.above()).canBeReplaced(context)
                && level.getBlockState(pos.above(2)).canBeReplaced(context)) {
            return defaultBlockState();
        }
        return null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && isBottom(state)) {
            fillUpperParts(level, pos, state);
        }
    }

    /** 不经过玩家放下的（/setblock、GameTest、结构）在这里补上两段；玩家放的此时也会先走到这里 */
    @SuppressWarnings("deprecation")
    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && isBottom(state) && !oldState.is(this)) {
            fillUpperParts(level, pos, state);
        }
    }

    private void fillUpperParts(Level level, BlockPos pos, BlockState bottom) {
        BlockPos middle = pos.above();
        BlockPos top = pos.above(2);
        if (!canHold(level, middle, Part.MIDDLE) || !canHold(level, top, Part.TOP)) {
            return;
        }
        setPart(level, middle, bottom, Part.MIDDLE);
        setPart(level, top, bottom, Part.TOP);
    }

    private boolean canHold(Level level, BlockPos pos, Part part) {
        if (level.isOutsideBuildHeight(pos)) {
            return false;
        }
        BlockState existing = level.getBlockState(pos);
        return existing.is(this) && existing.getValue(PART) == part || existing.canBeReplaced();
    }

    private void setPart(Level level, BlockPos pos, BlockState bottom, Part part) {
        BlockState wanted = bottom.setValue(PART, part);
        if (level.getBlockState(pos) != wanted) {
            level.setBlock(pos, wanted, Block.UPDATE_ALL);
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
                                  BlockPos pos, BlockPos neighborPos) {
        Part part = state.getValue(PART);
        Part expected = direction == Direction.UP ? part.above() : direction == Direction.DOWN ? part.below() : null;
        if (expected != null) {
            return neighbor.is(this) && neighbor.getValue(PART) == expected ? state : Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && !isBottom(state)) {
            BlockPos bottom = bottomOf(pos, state);
            BlockState bottomState = level.getBlockState(bottom);
            // 底座会被 updateShape 连带拆掉并掉落；创造模式、或者工具不对时不该掉，先悄悄清掉（原版门、高花同样处理）
            if (bottomState.is(this) && isBottom(bottomState)
                    && (player.isCreative() || !player.hasCorrectToolForDrops(bottomState))) {
                level.setBlock(bottom, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                level.levelEvent(player, LevelEvent.PARTICLES_DESTROY_BLOCK, bottom, Block.getId(bottomState));
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
