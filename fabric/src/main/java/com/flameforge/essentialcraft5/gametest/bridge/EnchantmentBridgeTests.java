package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.entity.boss.seal.CalamitySeal;
import com.flameforge.essentialcraft5.gametest.ProtectionFrameworkTests;
import com.flameforge.essentialcraft5.registry.ECDigger;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.GameType;

import java.util.UUID;
import java.util.stream.Stream;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class EnchantmentBridgeTests {
    private EnchantmentBridgeTests() {
    }

    @GameTest(template = "empty")
    public static void diggingToolRejectsDurabilityOnTableAndAnvil(GameTestHelper helper) {
        var lookup = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var efficiency = lookup.getOrThrow(Enchantments.EFFICIENCY);
        var durability = lookup.getOrThrow(Enchantments.UNBREAKING);
        ItemStack tool = new ItemStack(ECDigger.MAGICAL_DIGGER.get());
        var choices = EnchantmentHelper.getAvailableEnchantmentResults(10, tool, Stream.of(efficiency, durability));
        helper.assertTrue(choices.size() == 1 && choices.getFirst().enchantment.is(Enchantments.EFFICIENCY),
                "附魔台应保留效率、排除耐久");
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper, UUID.randomUUID(), "anvil-check");
        player.setGameMode(GameType.SURVIVAL);
        var menu = new AnvilMenu(0, player.getInventory());
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        var effects = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        effects.set(durability, 1);
        EnchantmentHelper.setEnchantments(book, effects.toImmutable());
        menu.getSlot(0).set(tool);
        menu.getSlot(1).set(book);
        menu.createResult();
        helper.assertTrue(menu.getSlot(2).getItem().isEmpty(), "铁砧不能给无耐久工具附加耐久");
        menu.getSlot(0).set(new ItemStack(Items.DIAMOND_PICKAXE));
        menu.createResult();
        helper.assertTrue(menu.getSlot(2).getItem().getEnchantmentLevel(durability) == 1, "不能影响原版镐子的附魔");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sealPreservesHiddenLevelsDuringWriteback(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper, UUID.randomUUID(), "seal-copy");
        var level = helper.getLevel();
        var server = level.getServer();
        var lookup = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var sharpness = lookup.getOrThrow(Enchantments.SHARPNESS);
        var vanishing = lookup.getOrThrow(Enchantments.VANISHING_CURSE);
        var boss = UUID.randomUUID();
        player.setGameMode(GameType.SURVIVAL);
        ECProtection.setOnlineOverride(player);
        try {
            ItemStack held = new ItemStack(Items.DIAMOND_SWORD);
            held.enchant(sharpness, 4);
            held.enchant(vanishing, 1);
            player.getInventory().selected = 0;
            player.getInventory().items.set(0, held);
            ItemStack other = held.copy();
            helper.assertTrue(EnchantmentHelper.modifyDamage(level, held, player, player.damageSources().playerAttack(player), 0F) > 0, "封印前应有附魔效果");
            CalamitySeal.hold(player, boss, CalamitySeal.MAIN_HAND, CalamitySeal.now(server));
            CalamitySeal.settleForTest(server, CalamitySeal.now(server));
            helper.assertTrue(held.getEnchantmentLevel(sharpness) == 0
                    && EnchantmentHelper.getItemEnchantmentLevel(sharpness, held) == 0
                    && EnchantmentHelper.modifyDamage(level, held, player, player.damageSources().playerAttack(player), 0F) == 0, "直接查询与原版效果都要封住");
            helper.assertTrue(held.getAllEnchantments(lookup).size() == 1 && held.getTagEnchantments().size() == 2
                    && other.getEnchantmentLevel(sharpness) == 4, "不能更改原标签或封住旁边的副本");
            helper.assertTrue(!EnchantmentHelper.hasTag(held, EnchantmentTags.NON_TREASURE)
                    && EnchantmentHelper.hasTag(held, EnchantmentTags.CURSE), "标签查询只应看到仍生效的附魔");
            var visible = EnchantmentHelper.getEnchantmentsForCrafting(held);
            helper.assertTrue(visible.size() == 1 && visible.getLevel(vanishing) == 1, "诅咒仍应可见");
            EnchantmentHelper.setEnchantments(held, visible);
            CalamitySeal.release(boss, player.getUUID());
            CalamitySeal.settleForTest(server, CalamitySeal.now(server));
            helper.assertTrue(held.getEnchantmentLevel(sharpness) == 4
                    && EnchantmentHelper.modifyDamage(level, held, player, player.damageSources().playerAttack(player), 0F) > 0, "写回不能抹掉被封印的等级");
        } finally {
            CalamitySeal.release(boss, player.getUUID());
            CalamitySeal.settleForTest(server, CalamitySeal.now(server));
            ECProtection.clearOnlineOverride(player.getUUID());
        }
        helper.succeed();
    }
}
