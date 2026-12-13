package com.flameforge.essentialcraft5.gametest.bridge;

import java.util.ArrayList;
import java.util.List;

import com.flameforge.essentialcraft5.gametest.ProtectionFrameworkTests;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingDeathEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingDropsEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingExperienceDropEvent;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

@GameTestHolder(ShimLoading.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LivingLootBridgeTests {
    private LivingLootBridgeTests() {
    }

    private static Husk equipped(GameTestHelper helper) {
        Husk husk = helper.spawn(EntityType.HUSK, 2, 1, 2);
        husk.setNoAi(true);
        husk.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND));
        husk.setGuaranteedDrop(EquipmentSlot.MAINHAND);
        return husk;
    }

    private static int experience(GameTestHelper helper, LivingEntity victim) {
        return helper.getLevel().getEntitiesOfClass(ExperienceOrb.class, victim.getBoundingBox().inflate(1D))
                .stream().mapToInt(ExperienceOrb::getValue).sum();
    }

    @GameTest(template = "empty")
    public static void fabricLivingDeathCancelled(GameTestHelper helper) {
        Husk husk = equipped(helper);
        DamageSource source = husk.damageSources().generic();
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(husk, LivingDeathEvent.class, event -> {
                helper.assertTrue(event.getSource() == source, "致死伤害来源不符");
                event.getEntity().setHealth(3F);
                event.setCanceled(true);
            });
            listeners.on(husk, LivingDropsEvent.class, event -> {});
            husk.hurt(source, 100F);
            listeners.expect(helper, LivingDeathEvent.class);
            helper.assertTrue(husk.isAlive() && husk.getHealth() == 3F, "取消死亡后没有活下来");
            helper.assertTrue(husk.getMainHandItem().is(Items.DIAMOND), "取消死亡丢了装备");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingPlayerDeathCancelled(GameTestHelper helper) {
        for (Player player : List.of(helper.makeMockSurvivalPlayer(), ProtectionFrameworkTests.realPlayer(helper))) {
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND));
            try (LivingListeners listeners = new LivingListeners()) {
                listeners.on(player, LivingDeathEvent.class, event -> {
                    player.setHealth(1F);
                    event.setCanceled(true);
                });
                listeners.on(player, LivingDropsEvent.class, event -> {});
                player.setHealth(0F);
                player.die(player.damageSources().generic());
                listeners.expect(helper, LivingDeathEvent.class);
                helper.assertTrue(player.isAlive() && player.getMainHandItem().is(Items.DIAMOND), "取消玩家死亡仍清空背包");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingReplaceDrops(GameTestHelper helper) {
        Husk husk = equipped(helper);
        Player player = helper.makeMockSurvivalPlayer();
        ItemStack tool = new ItemStack(Items.DIAMOND_SWORD);
        tool.enchant(Enchantments.MOB_LOOTING, 2);
        player.setItemSlot(EquipmentSlot.MAINHAND, tool);
        DamageSource source = player.damageSources().playerAttack(player);
        List<ItemEntity> originals = new ArrayList<>();
        ItemEntity extra = new ItemEntity(helper.getLevel(), husk.getX(), husk.getY(), husk.getZ(), new ItemStack(Items.EMERALD));
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(husk, LivingDeathEvent.class, event -> {});
            listeners.on(husk, LivingExperienceDropEvent.class, event -> {
                helper.assertTrue(event.getAttackingPlayer() == player, "经验归属不符");
                helper.assertTrue(event.getOriginalExperience() > 0, "尸壳应有基础经验");
                event.setDroppedExperience(7);
            });
            listeners.on(husk, LivingDropsEvent.class, event -> {
                helper.assertTrue(event.getSource() == source && event.isRecentlyHit(), "掉落没有保留玩家击杀信息");
                helper.assertTrue(event.getLootingLevel() == 2, "抢夺等级不符");
                originals.addAll(event.getDrops());
                helper.assertTrue(originals.stream().anyMatch(item -> item.getItem().is(Items.DIAMOND)), "缺少必掉装备");
                event.getDrops().clear();
                event.getDrops().add(extra);
            });
            husk.hurt(source, 100F);
            listeners.expect(helper, LivingDeathEvent.class, LivingExperienceDropEvent.class, LivingDropsEvent.class);
            helper.assertTrue(experience(helper, husk) == 7, "经验没有改成七点");
            helper.assertTrue(originals.stream().noneMatch(item -> helper.getLevel().getEntity(item.getUUID()) != null),
                    "已删除的原掉落物仍在世界里");
            helper.assertTrue(helper.getLevel().getEntity(extra.getUUID()) == extra, "新增的掉落物没有进入世界");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingCancelDrops(GameTestHelper helper) {
        Husk husk = equipped(helper);
        Player player = helper.makeMockSurvivalPlayer();
        List<ItemEntity> drops = new ArrayList<>();
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(husk, LivingExperienceDropEvent.class, event -> event.setCanceled(true));
            listeners.on(husk, LivingDropsEvent.class, event -> {
                drops.addAll(event.getDrops());
                event.setCanceled(true);
            });
            husk.hurt(player.damageSources().playerAttack(player), 100F);
            listeners.expect(helper, LivingExperienceDropEvent.class, LivingDropsEvent.class);
            helper.assertTrue(experience(helper, husk) == 0, "取消经验仍生成了经验球");
            helper.assertTrue(!drops.isEmpty() && drops.stream().allMatch(item -> helper.getLevel().getEntity(item.getUUID()) == null),
                    "取消掉落仍生成了物品");
        }
        ItemEntity later = husk.spawnAtLocation(Items.EMERALD);
        helper.assertTrue(later != null && helper.getLevel().getEntity(later.getUUID()) == later, "掉落取消后仍在截取物品");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricLivingPlayerInventoryDrops(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND));
        List<ItemEntity> drops = new ArrayList<>();
        try (LivingListeners listeners = new LivingListeners()) {
            listeners.on(player, LivingDeathEvent.class, event -> {});
            listeners.on(player, LivingDropsEvent.class, event -> {
                drops.addAll(event.getDrops());
                event.setCanceled(true);
            });
            player.setHealth(0F);
            player.die(player.damageSources().generic());
            listeners.expect(helper, LivingDeathEvent.class, LivingDropsEvent.class);
            helper.assertTrue(drops.stream().filter(item -> item.getItem().is(Items.DIAMOND)).count() == 1,
                    "背包中的钻石应只收集一次");
            helper.assertTrue(drops.stream().allMatch(item -> helper.getLevel().getEntity(item.getUUID()) == null),
                    "背包物品绕过了取消判定");
        }
        helper.succeed();
    }
}
