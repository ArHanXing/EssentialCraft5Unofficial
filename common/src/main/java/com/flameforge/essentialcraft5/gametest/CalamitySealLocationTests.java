package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.boss.seal.CalamitySeal;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Method;
import java.util.UUID;

import static com.flameforge.essentialcraft5.gametest.CalamityHeartTests.EPS;
import static com.flameforge.essentialcraft5.gametest.CalamityHeartTests.LARGE;
import static com.flameforge.essentialcraft5.gametest.CalamityHeartTests.STAND;

// 效率这类附魔的属性只在换装备、走到新方块时重算，封印落下、解开时要自己摘、自己挂回去。
// 封印状态是全局的，每条用自己的首领 UUID 和玩家，用 settleForTest 结算。
@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class CalamitySealLocationTests {

    static final String BATCH = "ec5_calamity_seal_location";

    private CalamitySealLocationTests() {
    }

    private static void settle(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        CalamitySeal.settleForTest(server, CalamitySeal.now(server));
    }

    // 测试玩家不走服务端的玩家刻，原版每刻比对装备的 detectEquipmentUpdates 只能手动调
    private static void detectEquipment(ServerPlayer player) {
        try {
            Method method = LivingEntity.class.getDeclaredMethod("detectEquipmentUpdates");
            method.setAccessible(true);
            method.invoke(player);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static double mining(ServerPlayer player) {
        return player.getAttributeValue(Attributes.MINING_EFFICIENCY);
    }

    // 挖掘效率 26 = 5² + 1
    @GameTest(template = LARGE, batch = BATCH, timeoutTicks = 100)
    public static void calamitySealStopsMiningEfficiency(GameTestHelper helper) {
        helper.startSequence().thenExecute(() -> {
            ServerLevel level = helper.getLevel();
            ServerPlayer player = CalamityHeartTests.player(helper, "seal-mining", STAND, GameType.SURVIVAL);
            UUID boss = UUID.randomUUID();
            try {
                Holder<Enchantment> efficiency = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.EFFICIENCY);
                Holder<Enchantment> vanishing = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.VANISHING_CURSE);
                ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
                pick.enchant(efficiency, 5);
                pick.enchant(vanishing, 1);
                ItemStack spare = new ItemStack(Items.IRON_PICKAXE);
                spare.enchant(efficiency, 5);
                player.getInventory().selected = 0;
                player.getInventory().items.set(0, pick);
                player.getInventory().items.set(1, spare);
                detectEquipment(player);
                helper.assertTrue(Math.abs(mining(player) - 26D) < EPS, "封印前挖掘效率 26，实际 " + mining(player));

                CalamitySeal.hold(player, boss, CalamitySeal.MAIN_HAND, CalamitySeal.now(level.getServer()));
                settle(helper);
                helper.assertTrue(Math.abs(mining(player)) < EPS, "主手封住后挖掘效率 0，实际 " + mining(player));
                helper.assertTrue(pick.getEnchantmentLevel(efficiency) == 0 && pick.getEnchantmentLevel(vanishing) == 1, "效率封住、诅咒照常");

                // 封着时换主手：原版换装备那一下会给新镐挂上属性，结算时要再摘掉
                player.getInventory().selected = 1;
                detectEquipment(player);
                settle(helper);
                helper.assertTrue(Math.abs(mining(player)) < EPS, "封着时换上来的镐也摘掉，实际 " + mining(player));

                CalamitySeal.release(boss, player.getUUID());
                settle(helper);
                helper.assertTrue(Math.abs(mining(player) - 26D) < EPS, "解开后挖掘效率回到 26，实际 " + mining(player));
                helper.assertTrue(spare.getEnchantmentLevel(efficiency) == 5, "解开后等级照常");
            } finally {
                CalamitySeal.release(boss, player.getUUID());
                ECProtection.clearOnlineOverride(player.getUUID());
            }
        }).thenSucceed();
    }
}
