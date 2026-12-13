package com.flameforge.essentialcraft5.api.event;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.level.BlockEvent;

/**
 * 权限探测：以玩家身份发的破坏事件，只问能不能动这一格，方块不会被破坏，被取消就当不能动；只认 BreakEvent 的领地模组照样收得到。
 * 按破坏发奖励、记日志、连锁挖的监听器判 instanceof ProtectionProbeEvent 跳过；真替玩家破坏方块时发的仍是普通 BreakEvent。
 * 发事件时主手是空的，getExpToDrop 不反映玩家手上的工具。
 * 类名以 ProbeEvent 结尾别改：混合端按这个后缀认出探测，只问权限、不当成真挖了一格。
 */
public class ProtectionProbeEvent extends BlockEvent.BreakEvent {

    public ProtectionProbeEvent(Level level, BlockPos pos, BlockState state, Player player) {
        super(level, pos, state, player);
    }
}
