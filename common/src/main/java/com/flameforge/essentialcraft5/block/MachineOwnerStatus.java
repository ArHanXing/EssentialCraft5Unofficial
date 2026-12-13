package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.MRUBlockEntity;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

// 这些机器没有界面，看不到主人状态行，玩家不知道它为什么不动。只在主手空着、没潜行时接管，拿着东西照旧能对着机器放方块、用物品。
// 主人名字只在服务端有，不同步给客户端，所以文字在服务端拼好发动作栏；客户端只按同样的条件返回成功，两端一致。
public final class MachineOwnerStatus {

    private MachineOwnerStatus() {
    }

    public static InteractionResult use(Level level, BlockPos pos, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(pos) instanceof MRUBlockEntity machine)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            player.displayClientMessage(message(machine), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static Component message(MRUBlockEntity machine) {
        String name = ECProtection.ownerName(machine);
        if (name.isEmpty()) {
            name = "?";
        }
        return switch (ECProtection.ownerState(machine)) {
            case NONE -> Component.translatable("message.essentialcraft5.machine_owner.none").withStyle(ChatFormatting.RED);
            case OFFLINE -> ECProtection.Config.requireOwnerOnline()
                    ? Component.translatable("message.essentialcraft5.machine_owner.offline", name).withStyle(ChatFormatting.GOLD)
                    : Component.translatable("message.essentialcraft5.machine_owner.offline_working", name);
            case ONLINE -> Component.translatable("message.essentialcraft5.machine_owner", name);
        };
    }
}
