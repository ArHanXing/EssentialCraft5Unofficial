package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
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
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

// 两个版本的协议号一样，包的序号也必须和 1.20.1 一样
@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class NetworkPacketOrderTests {

    private static final String EMPTY = "empty";

    // 1.20.1 协议 14 的序号 0～26
    private static final List<Class<?>> ORDER_14 = List.of(
            S2CPlayerDataPacket.class,
            C2SWingsPacket.class,
            S2CWingsStopPacket.class,
            S2CMatrixCodexPacket.class,
            S2CMatrixStatusPacket.class,
            S2CBossFxPacket.class,
            S2CBossWarningPacket.class,
            S2CGearFxPacket.class,
            S2CGunBeamPacket.class,
            S2CGunMatrixHitPacket.class,
            S2CLeyScanPacket.class,
            S2CHoannaEventPacket.class,
            S2CHoannaJoltPacket.class,
            C2SBuilderActionPacket.class,
            S2CBuilderStatusPacket.class,
            S2CBuilderPanelPacket.class,
            S2CBuilderHoldingsPacket.class,
            S2CBuilderFlightPacket.class,
            S2CVerdictJudgmentPacket.class,
            C2SComputerArmorPacket.class,
            S2CBoardFlyingPacket.class,
            S2CCurioSealPacket.class,
            S2CCurioSealSlotPacket.class,
            C2SComputerTerminalPacket.class,
            S2CComputerTerminalPacket.class,
            S2CCalamitySealPacket.class,
            S2CConfigResyncPacket.class);

    private NetworkPacketOrderTests() {
    }

    @GameTest(template = EMPTY)
    public static void networkPacketOrderMatches120(GameTestHelper helper) {
        helper.assertTrue("14".equals(ECNetwork.PROTOCOL), "协议号应是 14，实际 " + ECNetwork.PROTOCOL);
        List<Class<?>> order = ECNetwork.packetOrder();
        helper.assertTrue(order.size() == ORDER_14.size(), "应有 " + ORDER_14.size() + " 个包，实际 " + order.size() + "：" + order);
        for (int i = 0; i < ORDER_14.size(); i++) {
            Class<?> expected = ORDER_14.get(i);
            helper.assertTrue(ECNetwork.packetId(expected) == i,
                    expected.getSimpleName() + " 的序号应是 " + i + "，实际 " + ECNetwork.packetId(expected));
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void networkCurioSealSlotItemRoundTrip(GameTestHelper helper) {
        for (ItemStack stack : List.of(ItemStack.EMPTY, new ItemStack(Items.DIAMOND, 3))) {
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
            try {
                S2CCurioSealSlotPacket packet = new S2CCurioSealSlotPacket(7, "ring", 1, stack);
                S2CCurioSealSlotPacket.encode(packet, buf);
                S2CCurioSealSlotPacket back = S2CCurioSealSlotPacket.decode(buf);
                helper.assertTrue(back.entityId() == 7 && "ring".equals(back.curioId()) && back.slot() == 1
                        && ItemStack.matches(back.stack(), stack), "来回应不变：" + stack + " → " + back.stack());
            } finally {
                buf.release();
            }
        }
        FriendlyByteBuf plain = new FriendlyByteBuf(Unpooled.buffer());
        try {
            S2CCurioSealSlotPacket.encode(new S2CCurioSealSlotPacket(1, "ring", 0, ItemStack.EMPTY), plain);
            helper.fail("普通缓冲应报错");
        } catch (IllegalArgumentException expected) {
            helper.succeed();
        } finally {
            plain.release();
        }
    }
}
