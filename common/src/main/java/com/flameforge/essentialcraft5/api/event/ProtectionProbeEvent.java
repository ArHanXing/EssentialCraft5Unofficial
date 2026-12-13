package com.flameforge.essentialcraft5.api.event;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * 只用来问能不能动，方块不会被破坏，被取消就当不能动；真替玩家破坏方块时发的仍是普通 {@code BreakEvent}。
 * 是 {@code BreakEvent} 的子类，只认 BreakEvent 的保护模组照样收得到；要区分探测和真挖的监听器判 {@code instanceof ProtectionProbeEvent}。
 * 发事件时玩家主手是空的，{@link #getExpToDrop()} 不反映手上的工具。
 * 类名以 {@code ProbeEvent} 结尾是有意的：混合端靠这个后缀认出探测，只问权限、不当成真挖，改名会失效。
 */
public class ProtectionProbeEvent extends BlockEvent.BreakEvent {

    public ProtectionProbeEvent(Level level, BlockPos pos, BlockState state, Player player) {
        super(level, pos, state, player);
    }
}
