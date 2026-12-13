package com.flameforge.essentialcraft5.shim.network.simple;

import com.flameforge.essentialcraft5.shim.network.ClientNetwork;
import com.flameforge.essentialcraft5.shim.network.NetworkDirection;
import com.flameforge.essentialcraft5.shim.network.NetworkEvent;
import com.flameforge.essentialcraft5.shim.network.PacketDistributor;
import io.netty.handler.codec.DecoderException;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

import static com.flameforge.essentialcraft5.shim.network.NetworkDirection.PLAY_TO_CLIENT;
import static com.flameforge.essentialcraft5.shim.network.NetworkDirection.PLAY_TO_SERVER;

public final class SimpleChannel {
    private final ResourceLocation id;
    private final List<Message<?>> packets = new ArrayList<>();
    private final Map<Class<?>, Message<?>> byType = new IdentityHashMap<>();
    private boolean started;

    public SimpleChannel(ResourceLocation id) {
        this.id = id;
    }

    public ResourceLocation id() {
        return id;
    }

    public void registerServer() {
        if (started || packets.isEmpty()) {
            throw new IllegalStateException("通道尚未登记消息或已启用 " + id);
        }
        started = true;
        if (!ServerPlayNetworking.registerGlobalReceiver(id, (server, player, listener, buffer, response) -> {
            Runnable task = receive(buffer, PLAY_TO_SERVER, player);
            server.execute(() -> {
                if (listener.player == player && listener.isAcceptingMessages()) {
                    task.run();
                }
            });
        })) {
            throw new IllegalStateException("重复登记服务端通道 " + id);
        }
    }

    public <T> MessageBuilder<T> messageBuilder(Class<T> type, int index, NetworkDirection direction) {
        return new MessageBuilder<>(type, index, direction);
    }

    public List<Class<?>> packetOrder() {
        List<Class<?>> order = new ArrayList<>(packets.size());
        packets.forEach(packet -> order.add(packet.type));
        return List.copyOf(order);
    }

    public void send(PacketDistributor.PacketTarget target, Object packet) {
        if (!target.players().isEmpty()) {
            target.send(ServerPlayNetworking.createS2CPacket(id, encode(packet, PLAY_TO_CLIENT)));
        }
    }

    public void sendToServer(Object packet) {
        ClientNetwork.send(this, encode(packet, PLAY_TO_SERVER));
    }

    public FriendlyByteBuf encode(Object packet, NetworkDirection direction) {
        Message<?> entry = byType.get(packet.getClass());
        if (entry == null || entry.direction != direction) {
            throw new IllegalArgumentException("消息未登记或方向不符 " + packet.getClass().getName());
        }
        FriendlyByteBuf buffer = PacketByteBufs.create();
        try {
            buffer.writeByte(entry.index);
            entry.write(packet, buffer);
            return buffer;
        } catch (RuntimeException | Error failure) {
            buffer.release();
            throw failure;
        }
    }

    public Runnable receive(FriendlyByteBuf buffer, NetworkDirection direction, ServerPlayer sender) {
        if (!buffer.isReadable()) {
            throw new DecoderException("缺少消息序号");
        }
        int index = buffer.readUnsignedByte();
        if (index >= packets.size() || packets.get(index).direction != direction) {
            throw new DecoderException("未知消息或方向不符 " + index);
        }
        // 回调结束后 Fabric 会释放缓冲，送到主线程的任务只持有解码结果。
        Runnable task = packets.get(index).decode(buffer, sender);
        if (buffer.isReadable()) {
            throw new DecoderException("消息 " + index + " 含有多余数据");
        }
        return task;
    }

    private record Message<T>(Class<T> type, int index, NetworkDirection direction,
                              BiConsumer<T, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, T> decoder,
                              BiConsumer<T, Supplier<NetworkEvent.Context>> handler) {
        void write(Object packet, FriendlyByteBuf buffer) {
            encoder.accept(type.cast(packet), buffer);
        }

        Runnable decode(FriendlyByteBuf buffer, ServerPlayer sender) {
            T packet = decoder.apply(buffer);
            NetworkEvent.Context context = new NetworkEvent.Context(sender);
            return () -> handler.accept(packet, () -> context);
        }
    }

    public final class MessageBuilder<T> {
        private final Class<T> type;
        private final int index;
        private final NetworkDirection direction;
        private BiConsumer<T, FriendlyByteBuf> encoder;
        private Function<FriendlyByteBuf, T> decoder;
        private BiConsumer<T, Supplier<NetworkEvent.Context>> handler;

        private MessageBuilder(Class<T> type, int index, NetworkDirection direction) {
            this.type = Objects.requireNonNull(type);
            this.index = index;
            this.direction = Objects.requireNonNull(direction);
        }

        public MessageBuilder<T> encoder(BiConsumer<T, FriendlyByteBuf> encoder) {
            this.encoder = encoder;
            return this;
        }

        public MessageBuilder<T> decoder(Function<FriendlyByteBuf, T> decoder) {
            this.decoder = decoder;
            return this;
        }

        public MessageBuilder<T> consumerMainThread(BiConsumer<T, Supplier<NetworkEvent.Context>> handler) {
            this.handler = handler;
            return this;
        }

        public void add() {
            if (started || index != packets.size() || index >= 256 || byType.containsKey(type)) {
                throw new IllegalStateException("无效或重复的网络消息 " + index + " " + type.getName());
            }
            Message<T> message = new Message<>(type, index, direction, Objects.requireNonNull(encoder),
                    Objects.requireNonNull(decoder), Objects.requireNonNull(handler));
            packets.add(message);
            byType.put(type, message);
        }
    }
}
