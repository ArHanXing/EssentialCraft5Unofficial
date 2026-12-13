package com.flameforge.essentialcraft5.network;

import net.minecraft.network.FriendlyByteBuf;

// 能不能做都由服务端查（item/ComputerSealField#handleTerminalPacket），不信客户端；未知动作直接丢弃。
// 模块的两个动作带上那一行的注册名：格子号按装上的先后排，拆一块后面的会前挪，名单过期时会指到别的模块，服务端对不上就不做、回一份新名单。
public record C2SComputerTerminalPacket(byte action, byte part, byte slot, String module) {

    public static final byte TOGGLE_SEAL = 0;
    public static final byte REFRESH = 1;
    public static final byte MODULE_TOGGLE = 2;
    public static final byte MODULE_REMOVE = 3;
    // 和服务端发名单时 writeResourceLocation 同一个上限：名单里的长注册名（包括指令改出来的）都能原样发回来，客户端编码不会出错
    public static final int MAX_MODULE_ID = 32767;

    public C2SComputerTerminalPacket {
        module = module == null ? "" : module;
    }

    public C2SComputerTerminalPacket(byte action) {
        this(action, (byte) 0, (byte) 0, "");
    }

    // 模块的两个动作别用这个：不带注册名会被服务端当成名单过期
    public C2SComputerTerminalPacket(byte action, byte part, byte slot) {
        this(action, part, slot, "");
    }

    public C2SComputerTerminalPacket(byte action, int part, int slot, String module) {
        this(action, (byte) part, (byte) slot, module);
    }

    public static boolean carriesModule(byte action) {
        return action == MODULE_TOGGLE || action == MODULE_REMOVE;
    }

    public static void encode(C2SComputerTerminalPacket packet, FriendlyByteBuf buf) {
        buf.writeByte(packet.action);
        buf.writeByte(packet.part);
        buf.writeByte(packet.slot);
        if (carriesModule(packet.action)) {
            buf.writeUtf(packet.module, MAX_MODULE_ID);
        }
    }

    public static C2SComputerTerminalPacket decode(FriendlyByteBuf buf) {
        byte action = buf.readByte();
        byte part = buf.readByte();
        byte slot = buf.readByte();
        String module = carriesModule(action) ? buf.readUtf(MAX_MODULE_ID) : "";
        return new C2SComputerTerminalPacket(action, part, slot, module);
    }
}
