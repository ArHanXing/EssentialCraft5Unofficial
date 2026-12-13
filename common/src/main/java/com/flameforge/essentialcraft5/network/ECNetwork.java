package com.flameforge.essentialcraft5.network;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;

/**
 * 本模组唯一的网络通道。
 * <p>
 * 规则（从原作的漏洞吸取的）：
 * <ul>
 *   <li>包 ID 只能追加在末尾；改任何包的格式、增删包都要升 {@link #PROTOCOL}。注意模块包（{@link #registerC2S} / {@link #registerS2C}）
 *       排在框架自带的包之后、末尾的配置重发包之前，加模块包会挪动重发包的 ID，所以也要升。</li>
 *   <li>C2S 包一律用 {@code ctx.getSender()} 认人，坐标/UUID/创造模式这类东西不信客户端给的，
 *       并校验玩家当前打开的菜单确实是对应机器。原作的五芒星按钮信客户端报的 isCreative、
 *       MIM 取物包信客户端给的 requester UUID、魔力之翼包带「坐标 + 任意玩家 UUID」，都是能被利用的洞。</li>
 *   <li><b>界面按钮不走自定义包</b>：一律 {@code AbstractContainerMenu#clickMenuButton}（客户端 {@code gameMode.handleInventoryButtonClick}），
 *       原版已经校验了「打开的就是这个菜单、stillValid、不是旁观者」。</li>
 *   <li>方块实体的渲染状态走原版方块实体更新包，界面数值走菜单的 ContainerData，不走这里。</li>
 * </ul>
 * 两端都必须装本模组（内容模组），所以协议版本严格相等。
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
 */
public final class ECNetwork {

    public static final String PROTOCOL = "14";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            EssentialCraft5.id("main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private static final List<IntConsumer> MODULE_PACKETS = new ArrayList<>();
    private static boolean registered;

    private ECNetwork() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        int id = 0;
        CHANNEL.messageBuilder(S2CPlayerDataPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CPlayerDataPacket::encode)
                .decoder(S2CPlayerDataPacket::decode)
                .consumerMainThread(S2CPlayerDataPacket::handle)
                .add();
        CHANNEL.messageBuilder(C2SWingsPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SWingsPacket::encode)
                .decoder(C2SWingsPacket::decode)
                .consumerMainThread(C2SWingsPacket::handle)
                .add();
        CHANNEL.messageBuilder(S2CWingsStopPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CWingsStopPacket::encode)
                .decoder(S2CWingsStopPacket::decode)
                .consumerMainThread(S2CWingsStopPacket::handle)
                .add();
        CHANNEL.messageBuilder(S2CMatrixCodexPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CMatrixCodexPacket::encode)
                .decoder(S2CMatrixCodexPacket::decode)
                .consumerMainThread(S2CMatrixCodexPacket::handle)
                .add();
        CHANNEL.messageBuilder(S2CMatrixStatusPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CMatrixStatusPacket::encode)
                .decoder(S2CMatrixStatusPacket::decode)
                .consumerMainThread(S2CMatrixStatusPacket::handle)
                .add();
        CHANNEL.messageBuilder(S2CBossFxPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CBossFxPacket::encode)
                .decoder(S2CBossFxPacket::decode)
                .consumerMainThread(S2CBossFxPacket::handle)
                .add();
        CHANNEL.messageBuilder(S2CBossWarningPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CBossWarningPacket::encode)
                .decoder(S2CBossWarningPacket::decode)
                .consumerMainThread(S2CBossWarningPacket::handle)
                .add();
        for (IntConsumer packet : MODULE_PACKETS) {
            packet.accept(id++);
        }
        CHANNEL.messageBuilder(S2CConfigResyncPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CConfigResyncPacket::encode)
                .decoder(S2CConfigResyncPacket::decode)
                .consumerMainThread(S2CConfigResyncPacket::handle)
                .add();
    }

    // handler 在服务端主线程调用，player 是真正的发送者
    public static <T> void registerC2S(Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, T> decoder,
                                       BiConsumer<T, ServerPlayer> handler) {
        checkOpen(type);
        MODULE_PACKETS.add(id -> CHANNEL.messageBuilder(type, id, NetworkDirection.PLAY_TO_SERVER)
                .encoder(encoder)
                .decoder(decoder)
                .consumerMainThread((packet, ctx) -> {
                    ServerPlayer sender = ctx.get().getSender();
                    if (sender != null) {
                        handler.accept(packet, sender);
                    }
                })
                .add());
    }

    public static <T> void registerS2C(Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, T> decoder,
                                       Consumer<T> clientHandler) {
        checkOpen(type);
        MODULE_PACKETS.add(id -> CHANNEL.messageBuilder(type, id, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(encoder)
                .decoder(decoder)
                .consumerMainThread((packet, ctx) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> clientHandler.accept(packet)))
                .add());
    }

    private static void checkOpen(Class<?> type) {
        if (registered) {
            throw new IllegalStateException("网络包要在模块 init() 里登记（模组构造阶段），已经晚了：" + type.getName());
        }
    }

    public static void sendTo(ServerPlayer player, Object packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /** 只能在客户端调 */
    public static void sendToServer(Object packet) {
        CHANNEL.sendToServer(packet);
    }
}
