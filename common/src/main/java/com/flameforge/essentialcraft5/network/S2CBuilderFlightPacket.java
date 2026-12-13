package com.flameforge.essentialcraft5.network;

import com.flameforge.essentialcraft5.client.builder.BuilderFlightClient;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

// 只是画面：发包时服务端还没取料、没改世界，真放在 leadTicks 刻之后照常逐格复核，没放成的格子客户端自己碎掉。
// 超出上限、下标越界、种类不认得的包在解码时丢掉。
public record S2CBuilderFlightPacket(int kind, int casterId, int jobId, int leadTicks, long base, int[] palette, int[] cells) {

    public static final int KIND_PLACE = 0;
    public static final int KIND_UNDO = 1;
    public static final int KIND_END = 2;
    public static final int MAX_PALETTE = 8;
    public static final int MAX_CELLS = 256;
    public static final int MAX_OFFSET = 255;

    public static int packCell(int dx, int dy, int dz, int paletteIndex) {
        return (dx & 0xFF) | (dy & 0xFF) << 8 | (dz & 0xFF) << 16 | (paletteIndex & 0xFF) << 24;
    }

    public int count() {
        return cells.length;
    }

    public int dx(int i) {
        return cells[i] & 0xFF;
    }

    public int dy(int i) {
        return cells[i] >>> 8 & 0xFF;
    }

    public int dz(int i) {
        return cells[i] >>> 16 & 0xFF;
    }

    public int paletteIndex(int i) {
        return cells[i] >>> 24 & 0xFF;
    }

    public int stateId(int i) {
        return palette[paletteIndex(i)];
    }

    public BlockPos pos(int i) {
        BlockPos origin = BlockPos.of(base);
        return origin.offset(dx(i), dy(i), dz(i));
    }

    public static void encode(S2CBuilderFlightPacket packet, FriendlyByteBuf buf) {
        int paletteSize = Math.min(packet.palette.length, MAX_PALETTE);
        int count = Math.min(packet.cells.length, MAX_CELLS);
        buf.writeByte(packet.kind);
        buf.writeVarInt(packet.casterId);
        buf.writeVarInt(packet.jobId);
        buf.writeByte(packet.leadTicks);
        buf.writeLong(packet.base);
        buf.writeVarInt(paletteSize);
        for (int i = 0; i < paletteSize; i++) {
            buf.writeVarInt(packet.palette[i]);
        }
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            int cell = packet.cells[i];
            buf.writeByte(cell & 0xFF);
            buf.writeByte(cell >>> 8 & 0xFF);
            buf.writeByte(cell >>> 16 & 0xFF);
            if (paletteSize > 1) {
                buf.writeByte(cell >>> 24 & 0xFF);
            }
        }
    }

    public static S2CBuilderFlightPacket decode(FriendlyByteBuf buf) {
        int kind = buf.readUnsignedByte();
        if (kind > KIND_END) {
            throw new DecoderException("创世神之杖飞行包的种类不对：" + kind);
        }
        int casterId = buf.readVarInt();
        int jobId = buf.readVarInt();
        int leadTicks = buf.readUnsignedByte();
        long base = buf.readLong();
        int paletteSize = buf.readVarInt();
        if (paletteSize < 0 || paletteSize > MAX_PALETTE) {
            throw new DecoderException("创世神之杖飞行包的调色板大小不对：" + paletteSize);
        }
        int[] palette = new int[paletteSize];
        for (int i = 0; i < paletteSize; i++) {
            palette[i] = buf.readVarInt();
        }
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_CELLS) {
            throw new DecoderException("创世神之杖飞行包的格数不对：" + count);
        }
        if (count > 0 && paletteSize == 0) {
            throw new DecoderException("创世神之杖飞行包有格子却没有调色板");
        }
        int[] cells = new int[count];
        for (int i = 0; i < count; i++) {
            int dx = buf.readUnsignedByte();
            int dy = buf.readUnsignedByte();
            int dz = buf.readUnsignedByte();
            int index = paletteSize > 1 ? buf.readUnsignedByte() : 0;
            if (index >= paletteSize) {
                throw new DecoderException("创世神之杖飞行包的调色板下标越界：" + index);
            }
            cells[i] = packCell(dx, dy, dz, index);
        }
        return new S2CBuilderFlightPacket(kind, casterId, jobId, leadTicks, base, palette, cells);
    }

    public static void handleClient(S2CBuilderFlightPacket packet) {
        BuilderFlightClient.handle(packet);
    }
}
