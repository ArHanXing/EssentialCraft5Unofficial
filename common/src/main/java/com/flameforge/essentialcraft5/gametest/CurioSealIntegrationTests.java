package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.compat.curio.CurioSeal;
import com.flameforge.essentialcraft5.item.ComputerSealField;
import com.flameforge.essentialcraft5.network.C2SComputerTerminalPacket;
import com.flameforge.essentialcraft5.network.S2CComputerTerminalPacket;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

// 进度和标签是静态数据（标签由 tools/tags 生成），要先跑 runData
@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class CurioSealIntegrationTests {

    private static final String EMPTY = "empty";
    private static final String BATCH = "curio_seal_integration";

    private CurioSealIntegrationTests() {
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void sealFieldAdvancementExists(GameTestHelper helper) {
        AdvancementHolder advancement = helper.getLevel().getServer().getAdvancements().get(ComputerSealField.GUIDE_SEAL_FIELD);
        helper.assertTrue(advancement != null, "应有进度 " + ComputerSealField.GUIDE_SEAL_FIELD);
        helper.assertTrue(advancement.value().display().isEmpty(), "手册进度不显示（没有 display）");
        helper.assertTrue(advancement.value().parent().isEmpty(), "手册进度没有父进度，实际 "
                + advancement.value().parent().map(Object::toString).orElse("-"));
        helper.assertTrue(advancement.value().criteria().keySet().equals(java.util.Set.of("awarded_by_code")),
                "只有 awarded_by_code 一个条件，实际 " + advancement.value().criteria().keySet());
        helper.succeed();
    }

    // 全是可选条目，没装对应模组时是空的；空标签也要有，数据包才能追加
    @GameTest(template = EMPTY, batch = BATCH)
    public static void sealExemptTagExists(GameTestHelper helper) {
        boolean present = BuiltInRegistries.ITEM.getTag(CurioSeal.EXEMPT).isPresent();
        helper.assertTrue(present, "应有物品标签 " + CurioSeal.EXEMPT.location());
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void sealExemptTagListsSlotGivers(GameTestHelper helper) {
        java.util.Set<String> expected = java.util.Set.of(
                "enigmaticlegacy:cursed_ring", "enigmaticlegacy:enchanter_pearl", "enigmaticlegacy:enigmatic_eye",
                "enigmaticlegacy:insignia", "enigmaticlegacy:cosmic_scroll",
                "enigmaticaddons:adventure_charm", "enigmaticaddons:despair_insignia", "enigmaticaddons:forger_gem",
                "l2hostility:infinity_glove", "l2hostility:oddeyes_glasses", "l2hostility:triple_strip_cape",
                "relics:leather_belt", "relics:hunter_belt", "relics:drowned_belt",
                "cataclysm:belt_of_beginner", "cataclysm:belt_of_monstrosity",
                "celestial_artifacts:catastrophe_scroll", "celestial_artifacts:precious_necklace", "celestial_artifacts:precious_bracelet");
        java.util.Set<String> found = new java.util.HashSet<>();
        boolean allOptional = true;
        try (java.io.InputStream stream = CurioSealIntegrationTests.class.getResourceAsStream("/data/essentialcraft5/tags/item/curio_seal_exempt.json")) {
            helper.assertTrue(stream != null, "找不到 curio_seal_exempt.json（要先跑 runData）");
            com.google.gson.JsonObject root = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for (com.google.gson.JsonElement element : root.getAsJsonArray("values")) {
                if (!element.isJsonObject()) {
                    allOptional = false;
                    continue;
                }
                com.google.gson.JsonObject entry = element.getAsJsonObject();
                found.add(entry.get("id").getAsString());
                allOptional &= entry.has("required") && !entry.get("required").getAsBoolean();
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        helper.assertTrue(found.equals(expected), "豁免标签的默认条目不对，多出 " + diff(found, expected) + "，缺 " + diff(expected, found));
        helper.assertTrue(allOptional, "别的模组的条目都得是 required:false");
        helper.succeed();
    }

    private static java.util.Set<String> diff(java.util.Set<String> a, java.util.Set<String> b) {
        java.util.Set<String> result = new java.util.TreeSet<>(a);
        result.removeAll(b);
        return result;
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void terminalPacketDropsUnknownAction(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper, UUID.randomUUID(), "ec5-term-unk");
        List<S2CComputerTerminalPacket> sent = ComputerSealField.captureTerminalForTest(player.getUUID());
        try {
            // 2、3 是模块开关和拆下（见 ModulePlatformTests），这里只放没定义的值
            for (byte action : new byte[]{4, 7, 127, -1}) {
                ComputerSealField.handleTerminalPacket(player, new C2SComputerTerminalPacket(action, (byte) 3, (byte) 9));
            }
            helper.assertFalse(ComputerSealField.isOn(player), "未知动作不应打开封禁场");
            helper.assertTrue(sent.isEmpty(), "未知动作不应回终端数据，实际 " + sent.size() + " 个包");
        } finally {
            ComputerSealField.forgetForTest(player);
        }
        helper.succeed();
    }
}
