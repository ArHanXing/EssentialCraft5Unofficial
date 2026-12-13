package com.flameforge.essentialcraft5.network;

import com.flameforge.essentialcraft5.EssentialCraft5;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 本模组唯一的网络通道。
 * <p>
 * 规则（从原作的漏洞吸取的）：
 * <ul>
 *   <li>包 ID 只能追加在末尾；改任何包的格式、增删包都要升 {@link #PROTOCOL}。注意模块包（{@link #registerC2S} / {@link #registerS2C}）
 *       排在框架自带的包之后、末尾的配置重发包之前，加模块包会挪动重发包的 ID，所以也要升。</li>
 *   <li>C2S 包一律用 {@code ctx.player()} 认人，坐标/UUID/创造模式这类东西不信客户端给的，
 *       并校验玩家当前打开的菜单确实是对应机器。原作的五芒星按钮信客户端报的 isCreative、
 *       MIM 取物包信客户端给的 requester UUID、魔力之翼包带「坐标 + 任意玩家 UUID」，都是能被利用的洞。</li>
 *   <li><b>界面按钮不走自定义包</b>：一律 {@code AbstractContainerMenu#clickMenuButton}（客户端 {@code gameMode.handleInventoryButtonClick}），
 *       原版已经校验了「打开的就是这个菜单、stillValid、不是旁观者」。</li>
 *   <li>方块实体的渲染状态走原版方块实体更新包，界面数值走菜单的 ContainerData，不走这里。</li>
 * </ul>
 * 两端都必须装本模组（内容模组），所以协议版本严格相等，载荷不设为可选。
 * <p>
 * 线上是两个载荷 {@code essentialcraft5:c2s}、{@code essentialcraft5:s2c}，载荷体 = 序号（一个字节）+ 包体；两个方向共用一套序号，
 * 和以前 SimpleChannel 的帧一样。包类本身不实现 {@code CustomPacketPayload}，仍是静态 {@code encode} / {@code decode}。
 * <p>
 * <b>模块自己加包</b>：在注册类的 {@code init()} 里调 {@link #registerC2S} / {@link #registerS2C}（模组构造阶段），
 * ID 排在框架自带的包后面、按调用顺序分配（init 的顺序在 ECRegistries 里写死，两端一致）。C2S 的处理器已经在服务端主线程、
 * 拿到的是真的发送者；处理器里仍要自己校验一切（距离、手里 / 身上的物品、冷却），不信包里的任何东西。decoder 里读字符串用
 * {@code readUtf(最大长度)}、读集合先限长度，防恶意客户端发超大包。
 * <pre>
 * ECNetwork.registerC2S(C2SFooPacket.class, C2SFooPacket::encode, C2SFooPacket::decode, (packet, player) -&gt; …);
 * ECNetwork.registerS2C(S2CBarPacket.class, S2CBarPacket::encode, S2CBarPacket::decode, packet -&gt; BarClient.handle(packet));
 * </pre>
 * S2C 的 clientHandler 只在客户端调用；里面只调 client 包里类的静态方法（lambda 体里引用的类到执行时才加载，专用服不会碰到）。
 * encode / decode 拿到的缓冲实际是 {@link RegistryFriendlyByteBuf}，要编物品之类的用 {@link #registryBuf} 取。
 */
public final class ECNetwork {

    // 改任何包的格式、增删包都要升；模块包排在框架自带的包之后、配置重发包之前，加模块包也会挪动重发包的 ID。
    // 1.21.1 版和 1.20.1 版用同一个号，包的个数、顺序、包体都一样，以后哪边加包两边一起升；测试按整数读它，保持纯数字。
    public static final String PROTOCOL = "14";

    public static final CustomPacketPayload.Type<Envelope> C2S = new CustomPacketPayload.Type<>(EssentialCraft5.id("c2s"));
    public static final CustomPacketPayload.Type<Envelope> S2C = new CustomPacketPayload.Type<>(EssentialCraft5.id("s2c"));

    // 序号在线上是一个无符号字节
    private static final int MAX_PACKETS = 256;

    /** 框架自带的包（{@link #register} 里按顺序）、模块包（按登记顺序）、末尾的配置重发包，下标就是序号 */
    private static final List<Def<?>> PACKETS = new ArrayList<>();
    private static final List<Def<?>> MODULE_PACKETS = new ArrayList<>();
    private static final Map<Class<?>, Integer> BY_TYPE = new IdentityHashMap<>();
    private static boolean registered;

    private ECNetwork() {
    }

    private record Def<T>(Class<T> type, boolean toServer, BiConsumer<T, FriendlyByteBuf> encoder,
                          Function<FriendlyByteBuf, T> decoder, BiConsumer<T, IPayloadContext> handler) {
    }

    /** 线上的载荷。包对象原样带着，远程连接时由 {@link #codec} 编成「序号 + 包体」 */
    public record Envelope(int id, Object packet) implements CustomPacketPayload {
        @Override
        public Type<Envelope> type() {
            return PACKETS.get(id).toServer() ? C2S : S2C;
        }
    }

    /** 排出全部包的序号；可以重复调，只排一次。必须在所有模块 init() 之后（模组构造完） */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        add(new Def<>(S2CPlayerDataPacket.class, false, S2CPlayerDataPacket::encode, S2CPlayerDataPacket::decode,
                S2CPlayerDataPacket::handle));
        add(new Def<>(C2SWingsPacket.class, true, C2SWingsPacket::encode, C2SWingsPacket::decode, C2SWingsPacket::handle));
        add(new Def<>(S2CWingsStopPacket.class, false, S2CWingsStopPacket::encode, S2CWingsStopPacket::decode,
                S2CWingsStopPacket::handle));
        add(new Def<>(S2CMatrixCodexPacket.class, false, S2CMatrixCodexPacket::encode, S2CMatrixCodexPacket::decode,
                S2CMatrixCodexPacket::handle));
        add(new Def<>(S2CMatrixStatusPacket.class, false, S2CMatrixStatusPacket::encode, S2CMatrixStatusPacket::decode,
                S2CMatrixStatusPacket::handle));
        add(new Def<>(S2CBossFxPacket.class, false, S2CBossFxPacket::encode, S2CBossFxPacket::decode, S2CBossFxPacket::handle));
        add(new Def<>(S2CBossWarningPacket.class, false, S2CBossWarningPacket::encode, S2CBossWarningPacket::decode,
                S2CBossWarningPacket::handle));
        for (Def<?> def : MODULE_PACKETS) {
            add(def);
        }
        // 追加在最末：远程服热重载 SERVER 配置后重发 toml，客户端照握手的做法载入
        add(new Def<>(S2CConfigResyncPacket.class, false, S2CConfigResyncPacket::encode, S2CConfigResyncPacket::decode,
                S2CConfigResyncPacket::handle));
    }

    private static void add(Def<?> def) {
        if (PACKETS.size() >= MAX_PACKETS) {
            throw new IllegalStateException("网络包超过 " + MAX_PACKETS + " 个：" + def.type().getName());
        }
        if (BY_TYPE.put(def.type(), PACKETS.size()) != null) {
            throw new IllegalStateException("网络包登记了两次：" + def.type().getName());
        }
        PACKETS.add(def);
    }

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        register();
        PayloadRegistrar registrar = event.registrar(PROTOCOL);
        registrar.playToServer(C2S, codec(true), ECNetwork::receive);
        registrar.playToClient(S2C, codec(false), ECNetwork::receive);
    }

    private static StreamCodec<RegistryFriendlyByteBuf, Envelope> codec(boolean toServer) {
        return StreamCodec.of((buf, envelope) -> {
            buf.writeByte(envelope.id());
            encode(PACKETS.get(envelope.id()), envelope.packet(), buf);
        }, buf -> {
            int id = buf.readUnsignedByte();
            if (id >= PACKETS.size() || PACKETS.get(id).toServer() != toServer) {
                throw new DecoderException("未知的本模组网络包序号 " + id);
            }
            return new Envelope(id, PACKETS.get(id).decoder().apply(buf));
        });
    }

    private static <T> void encode(Def<T> def, Object packet, FriendlyByteBuf buf) {
        def.encoder().accept(def.type().cast(packet), buf);
    }

    private static void receive(Envelope envelope, IPayloadContext ctx) {
        Def<?> def = PACKETS.get(envelope.id());
        Object packet = envelope.packet();
        // 单人和局域网房主走内存连接，载荷不编解码，收到的是发送方手里的那个对象。
        // 以前的通道在内存连接上也照样编解码，这里补一次来回：decode 里的夹值、限长照样生效，两端也不共用一个可变对象
        if (ctx.connection().isMemoryConnection()) {
            packet = copy(def, packet, ctx.player().registryAccess());
        }
        handle(def, packet, ctx);
    }

    private static <T> T copy(Def<T> def, Object packet, RegistryAccess access) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access, ConnectionType.NEOFORGE);
        try {
            def.encoder().accept(def.type().cast(packet), buf);
            return def.decoder().apply(buf);
        } finally {
            buf.release();
        }
    }

    private static <T> void handle(Def<T> def, Object packet, IPayloadContext ctx) {
        def.handler().accept(def.type().cast(packet), ctx);
    }

    // handler 在服务端主线程调用，player 是真正的发送者
    public static <T> void registerC2S(Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, T> decoder,
                                       BiConsumer<T, ServerPlayer> handler) {
        checkOpen(type);
        MODULE_PACKETS.add(new Def<>(type, true, encoder, decoder, (packet, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sender) {
                handler.accept(packet, sender);
            }
        }));
    }

    public static <T> void registerS2C(Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, T> decoder,
                                       Consumer<T> clientHandler) {
        checkOpen(type);
        MODULE_PACKETS.add(new Def<>(type, false, encoder, decoder, (packet, ctx) -> clientHandler.accept(packet)));
    }

    private static synchronized void checkOpen(Class<?> type) {
        if (registered) {
            throw new IllegalStateException("网络包要在模块 init() 里登记（模组构造阶段），已经晚了：" + type.getName());
        }
    }

    public static int packetId(Class<?> type) {
        Integer id = BY_TYPE.get(type);
        return id == null ? -1 : id;
    }

    public static List<Class<?>> packetOrder() {
        List<Class<?>> order = new ArrayList<>(PACKETS.size());
        for (Def<?> def : PACKETS) {
            order.add(def.type());
        }
        return Collections.unmodifiableList(order);
    }

    /**
     * encode / decode 里要用带注册表的编码（物品、数据组件）时取这个。经本通道收发的缓冲都是 {@link RegistryFriendlyByteBuf}；
     * 测试里自己 new 的普通缓冲会在这里报错。
     */
    public static RegistryFriendlyByteBuf registryBuf(FriendlyByteBuf buf) {
        if (buf instanceof RegistryFriendlyByteBuf registryBuf) {
            return registryBuf;
        }
        throw new IllegalArgumentException("这个包要带注册表的缓冲（RegistryFriendlyByteBuf）");
    }

    private static Envelope wrap(Object packet, boolean toServer) {
        Integer id = BY_TYPE.get(packet.getClass());
        if (id == null || PACKETS.get(id).toServer() != toServer) {
            throw new IllegalArgumentException("没登记过的" + (toServer ? " C2S " : " S2C ") + "包：" + packet.getClass().getName());
        }
        return new Envelope(id, packet);
    }

    public static void sendTo(ServerPlayer player, Object packet) {
        PacketDistributor.sendToPlayer(player, wrap(packet, false));
    }

    /** 只能在客户端调 */
    public static void sendToServer(Object packet) {
        PacketDistributor.sendToServer(wrap(packet, true));
    }

    public static void sendNear(ServerLevel level, double x, double y, double z, double radius, Object packet) {
        PacketDistributor.sendToPlayersNear(level, null, x, y, z, radius, wrap(packet, false));
    }

    public static void sendToTracking(Entity entity, Object packet) {
        PacketDistributor.sendToPlayersTrackingEntity(entity, wrap(packet, false));
    }

    public static void sendToTrackingAndSelf(Entity entity, Object packet) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, wrap(packet, false));
    }

    public static void sendToTrackingChunk(ServerLevel level, ChunkPos chunk, Object packet) {
        PacketDistributor.sendToPlayersTrackingChunk(level, chunk, wrap(packet, false));
    }

    public static void sendToAll(Object packet) {
        PacketDistributor.sendToAllPlayers(wrap(packet, false));
    }
}
