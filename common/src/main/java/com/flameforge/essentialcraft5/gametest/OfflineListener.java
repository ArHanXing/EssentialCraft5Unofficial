package com.flameforge.essentialcraft5.gametest;

import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.jetbrains.annotations.Nullable;

/**
 * 测试里手搭的玩家连接：没有网络通道，发出去的包只进队列。
 * 构造器把自己挂到 {@code player.connection} 上；要改别的行为就写匿名子类。
 */
public class OfflineListener extends ServerGamePacketListenerImpl {

    public OfflineListener(MinecraftServer server, ServerPlayer player, CommonListenerCookie cookie) {
        super(server, new Connection(PacketFlow.SERVERBOUND), player, cookie);
    }

    // NeoForge 发自定义载荷前、换维度同步时间时都要查这条连接协商过哪些通道，连接没有网络通道时直接空指针，所以绕过检查
    @Override
    public void send(Packet<?> packet, @Nullable PacketSendListener listener) {
        connection.send(packet, listener);
    }

    @Override
    public boolean hasChannel(ResourceLocation payloadId) {
        return false;
    }
}
