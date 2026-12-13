package com.flameforge.essentialcraft5.shim.network;

import com.flameforge.essentialcraft5.shim.network.simple.SimpleChannel;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static com.flameforge.essentialcraft5.shim.network.NetworkDirection.PLAY_TO_CLIENT;
import static com.flameforge.essentialcraft5.shim.network.NetworkDirection.PLAY_TO_SERVER;

public final class SimpleChannelTest {
    private record Up(int value) {
    }

    private record Down(boolean value) {
    }

    public static void main(String[] args) {
        SimpleChannel channel = new SimpleChannel(new ResourceLocation("essentialcraft5", "test"));
        AtomicInteger seen = new AtomicInteger();
        channel.messageBuilder(Down.class, 0, PLAY_TO_CLIENT)
                .encoder((value, out) -> out.writeBoolean(value.value))
                .decoder(in -> new Down(in.readBoolean()))
                .consumerMainThread((value, ctx) -> seen.set(value.value ? 1 : -1)).add();
        channel.messageBuilder(Up.class, 1, PLAY_TO_SERVER)
                .encoder((value, out) -> out.writeVarInt(value.value))
                .decoder(in -> new Up(in.readVarInt()))
                .consumerMainThread((value, ctx) -> seen.set(value.value)).add();
        if (!channel.packetOrder().equals(List.of(Down.class, Up.class))) {
            throw new AssertionError("消息顺序不对");
        }
        reject(IllegalArgumentException.class, () -> channel.encode(new Up(1), PLAY_TO_CLIENT));
        reject(IllegalArgumentException.class, () -> channel.encode(new Object(), PLAY_TO_SERVER));
        reject(IllegalStateException.class, () -> channel.messageBuilder(Up.class, 2, PLAY_TO_SERVER).add());
        reject(IllegalStateException.class, () -> channel.messageBuilder(String.class, 256, PLAY_TO_SERVER).add());
        Runnable pending;
        FriendlyByteBuf data = channel.encode(new Up(300), PLAY_TO_SERVER);
        try {
            if (data.readableBytes() != 3 || data.getUnsignedByte(0) != 1
                    || data.getUnsignedByte(1) != 0xac || data.getUnsignedByte(2) != 2) {
                throw new AssertionError("应当是一个序号字节加 VarInt");
            }
            reject(DecoderException.class, () -> channel.receive(data, PLAY_TO_CLIENT, null));
            data.readerIndex(0);
            pending = channel.receive(data, PLAY_TO_SERVER, null);
            if (seen.get() != 0 || data.isReadable()) {
                throw new AssertionError("解码时不应直接执行处理器");
            }
            data.clear();
            reject(DecoderException.class, () -> channel.receive(data, PLAY_TO_SERVER, null));
            data.writeByte(255);
            reject(DecoderException.class, () -> channel.receive(data, PLAY_TO_SERVER, null));
            data.clear();
            data.writeBytes(new byte[]{0, 1, 3});
            reject(DecoderException.class, () -> channel.receive(data, PLAY_TO_CLIENT, null));
        } finally {
            data.release();
        }
        pending.run();
        if (seen.get() != 300) {
            throw new AssertionError("释放缓冲后未能派发正确内容");
        }
    }

    private static void reject(Class<? extends RuntimeException> expected, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException error) {
            if (expected.isInstance(error)) {
                return;
            }
            throw error;
        }
        throw new AssertionError("应拒绝无效的消息或注册");
    }
}
