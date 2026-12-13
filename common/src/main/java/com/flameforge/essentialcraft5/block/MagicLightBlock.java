package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.client.EssenceClient;
import com.flameforge.essentialcraft5.item.MagicalLanternItem;
import com.flameforge.essentialcraft5.registry.ECEssence;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Locale;

// 临时光源没有选取框、可以被直接替换：原作两种都有 0.2~0.8 的选取框，低头拿灯笼时脚下的光源挡住视线，点不到下面的方块。
// 临时光源到期时还有拿灯笼的人站在这格就续期，不删了再放：原作每 21 tick 删一次放一次，每次重算光照、还闪一下。
// 临时光源放置、删除用 flag 2|16：1.20 要加 UPDATE_KNOWN_SHAPE 才不触发侦测器，否则拿着灯笼从侦测器前走过每一步都触发。
// 透天空光（原作不透光度 1），隐形的光源不该投影子；永久光源的粒子先用品红尘埃顶上，同样只给 MRUVision.canSee 的玩家看。
@SuppressWarnings("deprecation")
public class MagicLightBlock extends Block {

    // 原作 scheduleUpdate 20
    public static final int LIFETIME = 20;
    public static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    public static final EnumProperty<LightType> TYPE = EnumProperty.create("type", LightType.class);

    private static final VoxelShape PLACED_SHAPE = Block.box(3.2D, 3.2D, 3.2D, 12.8D, 12.8D, 12.8D);

    public MagicLightBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TYPE, LightType.PLACED));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TYPE);
    }

    public static boolean isTemporary(BlockState state) {
        return state.getValue(TYPE) == LightType.SPAWNED;
    }

    public static boolean canPlaceAt(Level level, BlockPos pos) {
        if (!level.isInWorldBounds(pos)) {
            return false;
        }
        return isPlaceableAir(level.getBlockState(pos));
    }

    // 拿着灯笼时脚下那格一直是临时光源，低头右键地面时目标格就是它；只认空气的话，玩家最常做的这个动作什么都不发生。
    // 顶替以后残留的定时刻落到永久光源上，expire 看到不是临时光源直接返回。
    public static boolean canPlacePermanentAt(Level level, BlockPos pos) {
        if (!level.isInWorldBounds(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return isPlaceableAir(state) || (state.getBlock() instanceof MagicLightBlock && isTemporary(state));
    }

    private static boolean isPlaceableAir(BlockState state) {
        return state.isAir() && !state.is(Blocks.VOID_AIR);
    }

    // 只替换空气，不发放置事件：1 秒就没，同原作
    public static boolean placeTemporary(Level level, BlockPos pos) {
        if (level.isClientSide || !canPlaceAt(level, pos)) {
            return false;
        }
        MagicLightBlock block = ECEssence.MAGIC_LIGHT.get();
        if (!level.setBlock(pos, block.defaultBlockState().setValue(TYPE, LightType.SPAWNED), QUIET)) {
            return false;
        }
        level.scheduleTick(pos, block, LIFETIME);
        return true;
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        expire(state, level, pos);
    }

    /** 兜底：定时刻丢了（比如被别的模组清掉）也能靠随机刻消失。原作 setTickRandomly(true) 同理 */
    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return isTemporary(state);
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        expire(state, level, pos);
    }

    private void expire(BlockState state, ServerLevel level, BlockPos pos) {
        if (!isTemporary(state)) {
            return;
        }
        if (heldHere(level, pos)) {
            level.scheduleTick(pos, this, LIFETIME);
            return;
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET);
    }

    private static boolean heldHere(Level level, BlockPos pos) {
        return !level.getEntitiesOfClass(Player.class, new AABB(pos),
                player -> !player.isSpectator() && player.blockPosition().equals(pos) && MagicalLanternItem.isHolding(player)).isEmpty();
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!isTemporary(state)) {
            EssenceClient.magicLightParticles(level, pos, random);
        }
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return isTemporary(state) ? Shapes.empty() : PLACED_SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    /** 永久光源照原作不能被直接替换（要先挖掉）；临时光源可以，免得挡住在脚下放方块 */
    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return isTemporary(state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1F;
    }

    public enum LightType implements StringRepresentable {
        PLACED,
        SPAWNED;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
