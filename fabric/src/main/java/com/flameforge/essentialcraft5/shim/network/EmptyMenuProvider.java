package com.flameforge.essentialcraft5.shim.network;

import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

// 箱子没有额外数据，旁观者仍会通过原版的菜单入口打开它。
public interface EmptyMenuProvider extends ExtendedScreenHandlerFactory {
    @Override
    default void writeScreenOpeningData(ServerPlayer player, FriendlyByteBuf buffer) {
    }
}
