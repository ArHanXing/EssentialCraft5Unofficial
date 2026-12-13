package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

// 挖下来总是白色、染色不消耗染料，都照原作。底图很暗的（虚空石、虚空玻璃）整张乘色会发黑，改用两层模型，只染上面那层纹路。
// 原作的潜行分支走不到（1.12 潜行且手里有东西时不调 onBlockActivated），这里靠 SneakDyeing 放行，按原作的本意生效。
// 范围染色只给真玩家：混合端不把假玩家的放置事件转给领地保护；连带的格子逐格以玩家身份发放置事件，被拦下的不染。
public class DyeableBlock extends Block {

    public static final EnumProperty<DyeColor> COLOR = EnumProperty.create("color", DyeColor.class);

    // 原作 getAllInBoxMutable(pos ± 2)
    private static final int AREA_RADIUS = 2;

    private final boolean glass;

    public DyeableBlock(Properties properties, boolean glass) {
        super(properties);
        this.glass = glass;
        registerDefaultState(stateDefinition.any().setValue(COLOR, DyeColor.WHITE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(COLOR);
    }

    public static int tintColor(BlockState state) {
        return state.getValue(COLOR).getFireworkColor();
    }

    // 不用 Forge 的 DyeColor.getColor：它按标签找时循环到 BLACK 之前就停了，标签里的黑色染料认不出来
    @Nullable
    public static DyeColor dyeColor(ItemStack stack) {
        // 原作排除 ItemBlock：染色的羊毛、陶瓦之类如果带染料矿辞，不该被当成染料
        if (stack.isEmpty() || stack.getItem() instanceof BlockItem) {
            return null;
        }
        if (stack.getItem() instanceof DyeItem dye) {
            return dye.getDyeColor();
        }
        for (DyeColor color : DyeColor.values()) {
            if (stack.is(color.getTag())) {
                return color;
            }
        }
        return null;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        DyeColor color = dyeColor(stack);
        if (color == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            // 混合端不把假玩家的放置事件转给领地保护，连带的格子没人管，只给真玩家范围染色
            if (player.isShiftKeyDown() && ECProtection.isRealPlayer(player)) {
                for (BlockPos cursor : BlockPos.betweenClosed(pos.offset(-AREA_RADIUS, -AREA_RADIUS, -AREA_RADIUS),
                        pos.offset(AREA_RADIUS, AREA_RADIUS, AREA_RADIUS))) {
                    BlockPos target = cursor.immutable();
                    // 逐格查交互权限（出生点保护、世界边界）：范围染色能伸到玩家点不到的格子
                    if (!level.mayInteract(player, target)) {
                        continue;
                    }
                    if (target.equals(pos)) {
                        recolor(level, target, color);
                    } else {
                        recolorGuarded(level, target, color, player, hit.getDirection());
                    }
                }
            } else {
                recolor(level, pos, color);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    // 同原作只通知客户端（flag 2），不触发邻居更新
    private boolean recolor(Level level, BlockPos pos, DyeColor color) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(this) || state.getValue(COLOR) == color) {
            return false;
        }
        level.setBlock(pos, state.setValue(COLOR, color), Block.UPDATE_CLIENTS);
        return true;
    }

    // 只对真玩家调：假玩家的放置事件混合端不转，等于放行。
    // mayInteract 只看出生点保护和世界边界、不发事件；点中的那格有 RightClickBlock 管，连带的格子没有，站在自己领地边上就能改掉别人领地里的颜色。
    // 所以照 MagicalLanternItem.placePermanent 补一次 EntityPlaceEvent，被拦下就还原这一格。
    // 不用 BreakEvent 探测，免得 CoreProtect 之类记下假的破坏日志。
    private void recolorGuarded(Level level, BlockPos pos, DyeColor color, Player player, Direction face) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(this) || state.getValue(COLOR) == color) {
            return;
        }
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, pos, Block.UPDATE_CLIENTS);
        level.setBlock(pos, state.setValue(COLOR, color), Block.UPDATE_CLIENTS);
        if (EventHooks.onBlockPlace(player, snapshot, face)) {
            // 同 recolor 只通知客户端、不触发邻居更新
            snapshot.restore(Block.UPDATE_CLIENTS);
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
        return adjacent.is(this) || super.skipRendering(state, adjacent, direction);
    }

    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return glass ? Shapes.empty() : super.getVisualShape(state, level, pos, context);
    }

    @SuppressWarnings("deprecation")
    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return glass ? 1F : super.getShadeBrightness(state, level, pos);
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return glass || super.propagatesSkylightDown(state, level, pos);
    }

    // 潜行时原版不调方块的 useItemOn（手里有东西直接走物品的 useOn），潜行拿染料范围染色只能在这里放行。
    // 只把 DEFAULT 升成 ALLOW：领地这类模组在更高优先级只设了 useBlock DENY、没取消事件时，改回 ALLOW 就绕过了它们。
    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class SneakDyeing {

        private SneakDyeing() {
        }

        @SubscribeEvent
        public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
            if (event.getEntity().isShiftKeyDown() && dyeColor(event.getItemStack()) != null
                    && event.getLevel().getBlockState(event.getPos()).getBlock() instanceof DyeableBlock
                    && !event.getUseBlock().isFalse()) {
                event.setUseBlock(TriState.TRUE);
            }
        }
    }
}
