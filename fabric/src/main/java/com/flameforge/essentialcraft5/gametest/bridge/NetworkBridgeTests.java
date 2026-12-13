package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.network.C2SBuilderActionPacket;
import com.flameforge.essentialcraft5.network.C2SComputerArmorPacket;
import com.flameforge.essentialcraft5.network.C2SComputerTerminalPacket;
import com.flameforge.essentialcraft5.network.C2SWingsPacket;
import com.flameforge.essentialcraft5.network.ECNetwork;
import com.flameforge.essentialcraft5.network.S2CBoardFlyingPacket;
import com.flameforge.essentialcraft5.network.S2CBossFxPacket;
import com.flameforge.essentialcraft5.network.S2CBossWarningPacket;
import com.flameforge.essentialcraft5.network.S2CBuilderFlightPacket;
import com.flameforge.essentialcraft5.network.S2CBuilderHoldingsPacket;
import com.flameforge.essentialcraft5.network.S2CBuilderPanelPacket;
import com.flameforge.essentialcraft5.network.S2CBuilderStatusPacket;
import com.flameforge.essentialcraft5.network.S2CCalamitySealPacket;
import com.flameforge.essentialcraft5.network.S2CComputerTerminalPacket;
import com.flameforge.essentialcraft5.network.S2CConfigResyncPacket;
import com.flameforge.essentialcraft5.network.S2CCurioSealPacket;
import com.flameforge.essentialcraft5.network.S2CCurioSealSlotPacket;
import com.flameforge.essentialcraft5.network.S2CGearFxPacket;
import com.flameforge.essentialcraft5.network.S2CGunBeamPacket;
import com.flameforge.essentialcraft5.network.S2CGunMatrixHitPacket;
import com.flameforge.essentialcraft5.network.S2CHoannaEventPacket;
import com.flameforge.essentialcraft5.network.S2CHoannaJoltPacket;
import com.flameforge.essentialcraft5.network.S2CLeyScanPacket;
import com.flameforge.essentialcraft5.network.S2CMatrixCodexPacket;
import com.flameforge.essentialcraft5.network.S2CMatrixStatusPacket;
import com.flameforge.essentialcraft5.network.S2CPlayerDataPacket;
import com.flameforge.essentialcraft5.network.S2CVerdictJudgmentPacket;
import com.flameforge.essentialcraft5.network.S2CWingsStopPacket;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.BiConsumer;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class NetworkBridgeTests {
    private NetworkBridgeTests() {
    }

    @GameTest(template = "empty")
    public static void protocolFourteenFrames(GameTestHelper helper) {
        helper.assertTrue("14".equals(ECNetwork.PROTOCOL), "协议号应为 14");
        helper.assertTrue(ECNetwork.packetOrder().size() == 27, "协议 14 应有 27 条消息");
        verify(helper, 0, false, new S2CPlayerDataPacket(new CompoundTag()), S2CPlayerDataPacket::encode);
        verify(helper, 1, true, new C2SWingsPacket(true), C2SWingsPacket::encode);
        verify(helper, 2, false, new S2CWingsStopPacket(), S2CWingsStopPacket::encode);
        verify(helper, 3, false, new S2CMatrixCodexPacket(true, List.of("a"), List.of("b")), S2CMatrixCodexPacket::encode);
        verify(helper, 4, false, new S2CMatrixStatusPacket(new CompoundTag()), S2CMatrixStatusPacket::encode);
        verify(helper, 5, false, new S2CBossFxPacket(1, 301, 0.5F, 2F), S2CBossFxPacket::encode);
        verify(helper, 6, false, new S2CBossWarningPacket(0, 2, 3, 4D, 5D, 6D, 7F, 8F, 0F, 0F, 1F, 20, 2, 0xff8000, 0x804020, 0), S2CBossWarningPacket::encode);
        verify(helper, 7, false, new S2CGearFxPacket(0, 7, 3D, 4D, 5D, 0.5F), S2CGearFxPacket::encode);
        verify(helper, 8, false, new S2CGunBeamPacket(1, Vec3.ZERO, new Vec3(2, 3, 4), 10), S2CGunBeamPacket::encode);
        verify(helper, 9, false, new S2CGunMatrixHitPacket(2, 3), S2CGunMatrixHitPacket::encode);
        verify(helper, 10, false, new S2CLeyScanPacket(4, 20, 32, true), S2CLeyScanPacket::encode);
        verify(helper, 11, false, S2CHoannaEventPacket.none(), S2CHoannaEventPacket::encode);
        verify(helper, 12, false, new S2CHoannaJoltPacket(1), S2CHoannaJoltPacket::encode);
        verify(helper, 13, true, C2SBuilderActionPacket.aim(0, new BlockPos(3, 4, 5), Direction.UP), C2SBuilderActionPacket::encode);
        verify(helper, 14, false, new S2CBuilderStatusPacket(0, 1L, 2L, 3L, 4, 8, 0, 10, 1), S2CBuilderStatusPacket::encode);
        verify(helper, 15, false, new S2CBuilderPanelPacket(0, 1, 2, 3, 4, 5, 6, false, List.of(), false, true, List.of()), S2CBuilderPanelPacket::encode);
        verify(helper, 16, false, new S2CBuilderHoldingsPacket(List.of(), List.of()), S2CBuilderHoldingsPacket::encode);
        verify(helper, 17, false, new S2CBuilderFlightPacket(2, 3, 4, 5, 6L, new int[0], new int[0]), S2CBuilderFlightPacket::encode);
        verify(helper, 18, false, new S2CVerdictJudgmentPacket(2, 4F, new int[]{1, 2}), S2CVerdictJudgmentPacket::encode);
        verify(helper, 19, true, new C2SComputerArmorPacket((byte) 1), C2SComputerArmorPacket::encode);
        verify(helper, 20, false, new S2CBoardFlyingPacket(300, true), S2CBoardFlyingPacket::encode);
        verify(helper, 21, false, new S2CCurioSealPacket(2, true, List.of("ring"), 0), S2CCurioSealPacket::encode);
        verify(helper, 22, false, new S2CCurioSealSlotPacket(4, "ring", 1, new ItemStack(Items.DIAMOND, 2)), S2CCurioSealSlotPacket::encode);
        verify(helper, 23, true, new C2SComputerTerminalPacket((byte) 1, (byte) 0, (byte) 1, "example"), C2SComputerTerminalPacket::encode);
        verify(helper, 24, false, S2CComputerTerminalPacket.state(S2CComputerTerminalPacket.FieldState.OFF, (byte) 0, 1, 2L, 0), S2CComputerTerminalPacket::encode);
        verify(helper, 25, false, new S2CCalamitySealPacket(1), S2CCalamitySealPacket::encode);
        verify(helper, 26, false, new S2CConfigResyncPacket("essentialcraft5-server.toml", new byte[]{1, 3, 5}), S2CConfigResyncPacket::encode);
        helper.succeed();
    }

    private static <T> void verify(GameTestHelper helper, int id, boolean toServer, T packet, BiConsumer<T, FriendlyByteBuf> encoder) {
        helper.assertTrue(ECNetwork.packetId(packet.getClass()) == id, "消息类型不对 " + id);
        var envelope = new ECNetwork.Envelope(id, packet);
        helper.assertTrue(envelope.type() == (toServer ? ECNetwork.C2S : ECNetwork.S2C), "方向不对 " + id);
        var codec = codec(toServer);
        var access = helper.getLevel().registryAccess();
        var wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        var expected = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        try {
            expected.writeByte(id);
            encoder.accept(packet, expected);
            codec.encode(wire, envelope);
            helper.assertTrue(expected.equals(wire), "序号或包体不一致 " + id);
            var back = codec.decode(wire);
            helper.assertTrue(back.id() == id && back.packet().getClass() == packet.getClass() && !wire.isReadable(),
                    "解码结果不一致 " + id);
        } finally {
            wire.release();
            expected.release();
        }
    }

    @SuppressWarnings("unchecked")
    private static StreamCodec<RegistryFriendlyByteBuf, ECNetwork.Envelope> codec(boolean toServer) {
        try {
            var method = ECNetwork.class.getDeclaredMethod("codec", boolean.class);
            method.setAccessible(true);
            return (StreamCodec<RegistryFriendlyByteBuf, ECNetwork.Envelope>) method.invoke(null, toServer);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }
}
