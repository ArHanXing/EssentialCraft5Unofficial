package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.block.camo.Camo;
import com.flameforge.essentialcraft5.blockentity.MimicBlockEntity;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

// 永远没有碰撞箱，同原作：看着是墙，人和怪都能穿过去；但寻路当墙，怪不会专门从这里走进来。
// 六个面都算结实，火把、按钮、红石线、门都能贴上去；1.20 里这几样要 FULL 支撑，FULL 蕴含 RIGID / CENTER，副作用是铁轨、压力板也放得上，无害。
// 设伪装只在服务端做；被模仿的状态按放在拟态方块这一格算。放进 prevent_mob_spawning_inside：看着是墙的拟态方块里面是黑的、又没碰撞，会刷出怪。
// 液体流不进来（forceSolidOn），否则 1.20 的水会把没碰撞箱的方块冲掉。改伪装只改这一格的外观、不改世界，右键归领地和出生点保护管。
public class MimicBlock extends BaseEntityBlock {

    /** 读被模仿方块的形状时防重入（被模仿的方块在 getShape 里又回头读这一格时不至于无限递归） */
    private static final ThreadLocal<Boolean> READING_SHAPE = ThreadLocal.withInitial(() -> false);

    public MimicBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return MapCodec.unit(this);
    }

    public static boolean acceptsCamo(@Nullable BlockState state) {
        return Camo.isValid(state) && !(state.getBlock() instanceof MimicBlock);
    }

    @Nullable
    public static BlockState camoFor(Level level, BlockPos pos, Player player, InteractionHand hand, ItemStack held, BlockHitResult hit) {
        if (!(held.getItem() instanceof BlockItem blockItem)) {
            return null;
        }
        Block block = blockItem.getBlock();
        BlockState state;
        try {
            state = block.getStateForPlacement(new AtMimicContext(level, player, hand, held, hit, pos));
        } catch (RuntimeException e) {
            // 别的模组的方块在陌生位置算放置状态出错：当默认状态处理，不打印
            state = null;
        }
        if (state == null) {
            state = block.defaultBlockState();
        }
        return acceptsCamo(state) ? state : null;
    }

    // 读档时不校验伪装，免得数据包改了黑名单让已经伪装好的突然变样；所以这里再挡一次拟态方块自己，改过 NBT 的存档不会互相调用到栈溢出。
    // 服务端在别的线程上调用时读不到方块实体，返回 null。
    @Nullable
    public static BlockState camoAt(BlockGetter level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof MimicBlockEntity mimic) {
            BlockState camo = mimic.camo();
            return camo == null || camo.getBlock() instanceof MimicBlock ? null : camo;
        }
        return null;
    }

    // 潜行时两只手都空着才会调到这里；设伪装时吃掉这次右键，手里的方块不会顺手放出去
    @Override
    protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (player.isSpectator() || !player.mayBuild() || !(level.getBlockEntity(pos) instanceof MimicBlockEntity mimic)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (player.isSecondaryUseActive()) {
            if (!held.isEmpty() || mimic.camo() == null) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide) {
                mimic.setCamo(null);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        BlockState camo = camoFor(level, pos, player, hand, held, hit);
        if (camo == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            mimic.setCamo(camo);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    // 形状为空时也给整格，免得选不中、挖不掉
    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (READING_SHAPE.get()) {
            return Shapes.block();
        }
        BlockState camo = camoAt(level, pos);
        if (camo == null) {
            return Shapes.block();
        }
        READING_SHAPE.set(true);
        try {
            VoxelShape shape = camo.getShape(level, pos, context);
            return shape.isEmpty() ? Shapes.block() : shape;
        } catch (RuntimeException e) {
            return Shapes.block();
        } finally {
            READING_SHAPE.set(false);
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    // 不覆盖的话默认取碰撞形状（空），火把、按钮、拉杆、红石线、门都贴不上去。
    // 只能是常量、不读方块实体：原版在 BlockStateBase.Cache 里按状态缓存 isFaceSturdy。
    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.block();
    }

    // 不覆盖的话默认按碰撞不是满格算能走，怪会把路线画过拟态墙、从暗门穿进来，反而把拟态地板当悬崖绕开
    @SuppressWarnings("deprecation")
    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    /** 不参与遮挡计算（noOcclusion 下原版本来不读；这里写死，免得有人在别的线程上经由它去读方块实体） */
    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    // 和伪装无关、不能读方块实体：原版按方块状态缓存
    @SuppressWarnings("deprecation")
    @Override
    public int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return 15;
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return false;
    }

    /** BaseEntityBlock 默认 INVISIBLE；外观由框架的伪装模型画（没伪装时画自己的贴图） */
    @SuppressWarnings("deprecation")
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public MapColor getMapColor(BlockState state, BlockGetter level, BlockPos pos, MapColor defaultColor) {
        BlockState camo = camoAt(level, pos);
        return camo != null ? camo.getMapColor(level, pos) : defaultColor;
    }

    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        BlockState camo = camoAt(level, pos);
        return camo != null ? camo.getSoundType(level, pos, entity) : super.getSoundType(state, level, pos, entity);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MimicBlockEntity(pos, state);
    }

    // 放置位置是拟态方块自己：原版的上下文会算成点中的面外面那一格，楼梯朝向、栅栏连接就按错的格子算了。
    // 只拿来算状态，不真放。
    private static final class AtMimicContext extends BlockPlaceContext {
        private final BlockPos at;

        AtMimicContext(Level level, Player player, InteractionHand hand, ItemStack stack, BlockHitResult hit, BlockPos at) {
            super(level, player, hand, stack, hit);
            this.at = at.immutable();
        }

        @Override
        public BlockPos getClickedPos() {
            return at;
        }

        @Override
        public boolean replacingClickedOnBlock() {
            return false;
        }
    }
}
