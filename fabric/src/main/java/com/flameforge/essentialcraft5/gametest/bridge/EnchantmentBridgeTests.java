package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.entity.boss.seal.CalamitySeal;
import com.flameforge.essentialcraft5.gametest.ProtectionFrameworkTests;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;

import java.util.UUID;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class EnchantmentBridgeTests {
    private EnchantmentBridgeTests() {
    }

    @GameTest(template = "empty")
    public static void sealPreservesHiddenLevelsDuringWriteback(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper, UUID.randomUUID(), "seal-copy");
        var server = helper.getLevel().getServer();
        var boss = UUID.randomUUID();
        player.setGameMode(GameType.SURVIVAL);
        ECProtection.setOnlineOverride(player);
        try {
            ItemStack held = new ItemStack(Items.DIAMOND_SWORD);
            held.enchant(Enchantments.SHARPNESS, 4);
            held.enchant(Enchantments.VANISHING_CURSE, 1);
            player.getInventory().selected = 0;
            player.getInventory().items.set(0, held);
            ItemStack other = held.copy();
            helper.assertTrue(EnchantmentHelper.getDamageBonus(held, MobType.UNDEFINED) > 0, "封印前应有附魔效果");
            CalamitySeal.hold(player, boss, CalamitySeal.MAIN_HAND, CalamitySeal.now(server));
            CalamitySeal.settleForTest(server, CalamitySeal.now(server));
            helper.assertTrue(held.getEnchantmentLevel(Enchantments.SHARPNESS) == 0
                    && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SHARPNESS, held) == 0
                    && EnchantmentHelper.getDamageBonus(held, MobType.UNDEFINED) == 0, "直接查询与原版效果都要封住");
            helper.assertTrue(held.getAllEnchantments().size() == 1 && held.getEnchantmentTags().size() == 2
                    && other.getEnchantmentLevel(Enchantments.SHARPNESS) == 4, "不能更改原标签或封住旁边的副本");
            var visible = EnchantmentHelper.getEnchantments(held);
            helper.assertTrue(visible.size() == 1 && visible.get(Enchantments.VANISHING_CURSE) == 1, "诅咒仍应可见");
            EnchantmentHelper.setEnchantments(visible, held);
            CalamitySeal.release(boss, player.getUUID());
            CalamitySeal.settleForTest(server, CalamitySeal.now(server));
            helper.assertTrue(held.getEnchantmentLevel(Enchantments.SHARPNESS) == 4
                    && EnchantmentHelper.getDamageBonus(held, MobType.UNDEFINED) > 0, "写回不能抹掉被封印的等级");
        } finally {
            CalamitySeal.release(boss, player.getUUID());
            CalamitySeal.settleForTest(server, CalamitySeal.now(server));
            ECProtection.clearOnlineOverride(player.getUUID());
        }
        helper.succeed();
    }
}
