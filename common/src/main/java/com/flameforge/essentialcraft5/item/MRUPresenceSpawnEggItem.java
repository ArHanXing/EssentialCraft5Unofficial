package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.entity.MRUPresenceEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

// 聚集体在 1.20 不是 Mob，原版 SpawnEggItem / ForgeSpawnEggItem 只收 Mob 类型，所以自己写；出生点保护服务端在这之前已经查过。
// 原作取的是方块用的 MRU_HANDLER_CAPABILITY，拿到 null 抛空指针被 catch 吞掉，放出来的存量是 0；这里真的给 500。
// 原作放在方块底部；聚集体悬浮、没有碰撞，这里放在格子正中，和 /ec5 mrucu create 一致。
// 改过名的蛋不把名字带给聚集体：原作因为上面那个异常，起名那段从没执行过。
public class MRUPresenceSpawnEggItem extends Item {

    public static final int MRU = 500;
    public static final float BALANCE = 1.0F;
    public static final int BACKGROUND_COLOR = 0x2A1745;
    public static final int HIGHLIGHT_COLOR = 0x4DE8E8;

    public MRUPresenceSpawnEggItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        BlockPos clicked = context.getClickedPos();
        Direction face = context.getClickedFace();
        BlockState state = level.getBlockState(clicked);
        BlockPos pos = state.getCollisionShape(level, clicked).isEmpty() ? clicked : clicked.relative(face);
        Player player = context.getPlayer();
        spawn(serverLevel, pos);
        ItemStack stack = context.getItemInHand();
        if (player == null || !player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        level.gameEvent(player, GameEvent.ENTITY_PLACE, pos);
        return InteractionResult.CONSUME;
    }

    public static MRUPresenceEntity spawn(ServerLevel level, BlockPos pos) {
        Vec3 center = Vec3.atCenterOf(pos);
        MRUPresenceEntity presence = MRUPresenceEntity.create(level, center.x, center.y, center.z, MRU, BALANCE, false, true);
        level.addFreshEntity(presence);
        return presence;
    }
}
