package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.client.hoanna.HoannaPortalOverlay;
import com.flameforge.essentialcraft5.hoanna.portal.HoannaPortalShape;
import com.flameforge.essentialcraft5.hoanna.portal.HoannaPortalTracker;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.LevelReader;
import net.neoforged.fml.loading.FMLEnvironment;
import org.joml.Vector3f;

// 只传真玩家，传送放在 PlayerTickEvent 的 END：不调 handleInsidePortal（那是下界门的计时，会送去下界），碰撞遍历中途换维度移除实体会出事。
// 在 #minecraft:portals 里，在门里下坐骑时原地下来，同原版下界门；不开随机刻，原作 updateTick 是空的。
// forceSolidOn：原版下界门靠 FlowingFluid.canHoldFluid 写死挡水，这个方块不在名单里，不强制实心的话流水、倒桶会把门格冲成水。
// 建门走 captureGuarded，捕获期间放 stable=false、放行后再改成 true：兴趣点只认 true，被拒还原时就不会去删从没登记的兴趣点、刷 POI data mismatch。
public class HoannaPortalBlock extends Block {

    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    /** 兴趣点只登记 stable=true 的状态（见类注释） */
    public static final BooleanProperty STABLE = BooleanProperty.create("stable");

    protected static final VoxelShape X_AXIS_AABB = Block.box(0.0D, 0.0D, 6.0D, 16.0D, 16.0D, 10.0D);
    protected static final VoxelShape Z_AXIS_AABB = Block.box(6.0D, 0.0D, 0.0D, 10.0D, 16.0D, 16.0D);

    // 颜色取门贴图的绿 #00C02A
    private static final DustParticleOptions GREEN_DUST = new DustParticleOptions(new Vector3f(0F, 0xC0 / 255F, 0x2A / 255F), 1.0F);

    public HoannaPortalBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X).setValue(STABLE, true));
    }

    public BlockState portalState(Direction.Axis axis, boolean stable) {
        return defaultBlockState().setValue(AXIS, axis.isHorizontal() ? axis : Direction.Axis.X).setValue(STABLE, stable);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(AXIS) == Direction.Axis.Z ? Z_AXIS_AABB : X_AXIS_AABB;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        Direction.Axis updateAxis = direction.getAxis();
        Direction.Axis portalAxis = state.getValue(AXIS);
        boolean perpendicular = portalAxis != updateAxis && updateAxis.isHorizontal();
        if (!perpendicular && !HoannaPortalShape.isPortal(neighbor) && !new HoannaPortalShape(level, pos, portalAxis).isComplete()) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide) {
            // 本地玩家的进门暗角：客户端自己计时，不发包（HoannaPortalOverlay 自己判断是不是本地玩家）
            if (FMLEnvironment.dist.isClient()) {
                HoannaPortalOverlay.inside(entity);
            }
            return;
        }
        if (entity instanceof ServerPlayer player && ECProtection.isRealPlayer(player)) {
            HoannaPortalTracker.inside(player, pos);
        }
    }

    // 环境音同原版下界门（1/100、音量 0.5）；粒子比原版每次 4 粒少，1/4 概率一粒
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(100) == 0) {
            level.playLocalSound(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, SoundEvents.PORTAL_AMBIENT, SoundSource.BLOCKS,
                    0.5F, random.nextFloat() * 0.4F + 0.8F, false);
        }
        if (random.nextInt(4) == 0) {
            boolean alongX = state.getValue(AXIS) == Direction.Axis.X;
            double along = random.nextDouble();
            double across = 0.5D + (random.nextDouble() - 0.5D) * 0.3D;
            double x = pos.getX() + (alongX ? along : across);
            double z = pos.getZ() + (alongX ? across : along);
            level.addParticle(GREEN_DUST, x, pos.getY() + random.nextDouble(), z, 0.0D, 0.02D, 0.0D);
        }
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return ItemStack.EMPTY;
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        if (rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90) {
            return state.setValue(AXIS, state.getValue(AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
        }
        return state;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, STABLE);
    }
}
