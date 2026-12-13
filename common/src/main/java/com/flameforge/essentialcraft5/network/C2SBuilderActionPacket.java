package com.flameforge.essentialcraft5.network;

import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

// 以后加面板操作只追加 action 的取值，别的 action 的格式不动。
// 坐标、面都不信：服务端（item/BuilderAim）按建筑高度、世界边界、离眼睛多远先筛一遍，再用自己的视线复核。
// 表里的注册名、权重、项数也都不信，服务端逐项校验；项数超过 MAX_LIST 的包直接解不开。
public record C2SBuilderActionPacket(int action, int hand, int a, int b, long pos, int face, List<ResourceLocation> ids, List<Integer> weights) {

    public static final int SET_SIZE = 0;
    public static final int CYCLE_SHAPE = 1;
    public static final int UNDO = 2;
    public static final int STOP = 3;
    public static final int CLIENT_PREFS = 4;
    public static final int REMOVE_MODULE = 5;
    public static final int AIM_START = 6;
    public static final int SET_MIX = 7;
    public static final int SET_DISCARD = 8;
    public static final int SET_SHAPE = 9;
    public static final int SET_MODE = 10;
    public static final int TOGGLE_MODULE = 11;
    public static final int PICK_BLOCK = 12;
    public static final int PANEL_SYNC = 13;

    // 服务端另按配置夹得更小，这里只是解包的上限
    public static final int MAX_LIST = 64;

    public C2SBuilderActionPacket(int action, int hand, int a, int b, long pos, int face) {
        this(action, hand, a, b, pos, face, List.of(), List.of());
    }

    public C2SBuilderActionPacket(int action, int hand, int a, int b) {
        this(action, hand, a, b, 0L, 0);
    }

    public static C2SBuilderActionPacket aim(int hand, BlockPos pos, Direction face) {
        return new C2SBuilderActionPacket(AIM_START, hand, 0, 0, pos.asLong(), face.get3DDataValue());
    }

    public static C2SBuilderActionPacket setMix(int hand, List<ResourceLocation> blocks, List<Integer> weights) {
        if (blocks.size() != weights.size()) {
            throw new IllegalArgumentException("方块和权重数目不一致");
        }
        return new C2SBuilderActionPacket(SET_MIX, hand, blocks.size(), 0, 0L, 0, List.copyOf(blocks), List.copyOf(weights));
    }

    public static C2SBuilderActionPacket pickBlock(int hand, ResourceLocation block) {
        return new C2SBuilderActionPacket(PICK_BLOCK, hand, 1, 0, 0L, 0, List.of(block), List.of());
    }

    public static C2SBuilderActionPacket setDiscard(int hand, List<ResourceLocation> items) {
        return new C2SBuilderActionPacket(SET_DISCARD, hand, items.size(), 0, 0L, 0, List.copyOf(items), List.of());
    }

    public static void encode(C2SBuilderActionPacket packet, FriendlyByteBuf buf) {
        buf.writeByte(packet.action);
        buf.writeByte(packet.hand);
        buf.writeVarInt(packet.a);
        buf.writeVarInt(packet.b);
        if (packet.action == AIM_START) {
            buf.writeLong(packet.pos);
            buf.writeByte(packet.face);
        } else if (packet.action == SET_MIX) {
            for (int i = 0; i < packet.a; i++) {
                buf.writeResourceLocation(packet.ids.get(i));
                buf.writeVarInt(packet.weights.get(i));
            }
        } else if (packet.action == SET_DISCARD || packet.action == PICK_BLOCK) {
            for (int i = 0; i < packet.a; i++) {
                buf.writeResourceLocation(packet.ids.get(i));
            }
        }
    }

    public static C2SBuilderActionPacket decode(FriendlyByteBuf buf) {
        int action = buf.readUnsignedByte();
        int hand = buf.readUnsignedByte();
        int a = buf.readVarInt();
        int b = buf.readVarInt();
        if (action == AIM_START) {
            return new C2SBuilderActionPacket(action, hand, a, b, buf.readLong(), buf.readUnsignedByte());
        }
        if (action == SET_MIX || action == SET_DISCARD || action == PICK_BLOCK) {
            if (a < 0 || a > MAX_LIST || action == PICK_BLOCK && a != 1) {
                throw new DecoderException("创世神之杖操作包的表项数不对：" + a);
            }
            List<ResourceLocation> ids = new ArrayList<>(a);
            List<Integer> weights = new ArrayList<>(action == SET_MIX ? a : 0);
            for (int i = 0; i < a; i++) {
                ids.add(buf.readResourceLocation());
                if (action == SET_MIX) {
                    weights.add(buf.readVarInt());
                }
            }
            return new C2SBuilderActionPacket(action, hand, a, b, 0L, 0, ids, weights);
        }
        return new C2SBuilderActionPacket(action, hand, a, b);
    }
}
