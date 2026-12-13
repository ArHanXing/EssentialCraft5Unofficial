package com.flameforge.essentialcraft5.shim.network;

import net.minecraft.network.FriendlyByteBuf;

public final class ProtocolCheckTest {
    public static void main(String[] args) {
        if (ProtocolCheck.accepts(false, null, "14"::equals)
                || ProtocolCheck.accepts(true, null, "14"::equals)) {
            throw new AssertionError("不能接受未安装模组或缺失的回复");
        }
        FriendlyByteBuf buffer = ProtocolCheck.reply("14");
        try {
            if (!ProtocolCheck.accepts(true, buffer, "14"::equals) || buffer.isReadable()) {
                throw new AssertionError("正确版本应通过");
            }
            if (ProtocolCheck.accepts(true, buffer, "14"::equals)) {
                throw new AssertionError("不能接受空回复");
            }
            buffer.clear();
            buffer.writeUtf("13");
            if (ProtocolCheck.accepts(true, buffer, "14"::equals)) {
                throw new AssertionError("旧版本不能登录");
            }
            buffer.clear();
            buffer.writeUtf("14");
            buffer.writeByte(0);
            if (ProtocolCheck.accepts(true, buffer, "14"::equals)) {
                throw new AssertionError("不能接受尾部数据");
            }
            buffer.clear();
            buffer.writeVarInt(10000);
            if (ProtocolCheck.accepts(true, buffer, "14"::equals)) {
                throw new AssertionError("不能接受超长版本");
            }
            buffer.clear();
            buffer.writeByte(0x80);
            if (ProtocolCheck.accepts(true, buffer, "14"::equals)) {
                throw new AssertionError("不能接受截断的长度");
            }
            buffer.clear();
            buffer.writeBytes(new byte[]{-1, -1, -1, -1, -1, -1});
            if (ProtocolCheck.accepts(true, buffer, "14"::equals)) {
                throw new AssertionError("不能接受损坏的长度");
            }
        } finally {
            buffer.release();
        }
    }
}
