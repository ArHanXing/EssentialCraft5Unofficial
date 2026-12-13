package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.entity.HologramEntity;
import com.flameforge.essentialcraft5.item.armor.ArmorParts;
import com.flameforge.essentialcraft5.item.bauble.BaubleCombatEvents;
import com.flameforge.essentialcraft5.item.bauble.BaubleEffects;
import com.flameforge.essentialcraft5.item.bauble.SpecialBaubleItem;
import com.flameforge.essentialcraft5.item.module.ArmorModules;
import com.flameforge.essentialcraft5.item.module.ModuleCache;
import com.flameforge.essentialcraft5.item.module.ModuleTicker;
import com.flameforge.essentialcraft5.item.module.ModuleType;
import com.flameforge.essentialcraft5.item.module.combat.AccumulatorEvents;
import com.flameforge.essentialcraft5.item.module.combat.PhaseAnchorEvents;
import com.flameforge.essentialcraft5.item.module.combat.ShredEvents;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.event.damage.DamageStages;
import com.flameforge.essentialcraft5.event.damage.ECLivingHurtEvent;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import com.flameforge.essentialcraft5.registry.ECCombatModules;
import com.flameforge.essentialcraft5.registry.ECComputer;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECEffects;
import com.flameforge.essentialcraft5.registry.ECGuns;
import com.flameforge.essentialcraft5.registry.ECHologram;
import com.flameforge.essentialcraft5.util.ECCombatTags;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

// 正式环境只靠本刻末自动结算，别的测试在 hurt 之后直接调 flush；这条路由 accumulatorAccruesAtTickEnd 等三条不手动调的守着。
// 配置覆盖值在同一段同步代码里设、测、置回；跨刻的两条（累加器作废、破甲到期）不改配置，按当时的配置值等
@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class CombatModuleTests {

    private static final String EMPTY = "empty";
    private static final String LARGE = "empty_large";
    /** 末影人随机瞬移 {@code EnderMan.teleport()} */
    private static final String ENDERMAN_RANDOM_TELEPORT = "teleport";
    private static final float DUMMY_HEALTH = 1000F;

    private CombatModuleTests() {
    }

    private static ServerPlayer suited(GameTestHelper helper, String name, Vec3 relative, int chestMru, ModuleType... modules) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper, UUID.randomUUID(), name);
        for (int i = 0; i <= 60; i++) {
            player.tick();
        }
        Vec3 at = helper.absoluteVec(relative);
        player.moveTo(at.x, at.y, at.z, 0F, 0F);
        for (ArmorItem.Type type : ArmorParts.player()) {
            ItemStack stack = new ItemStack(ECComputer.armor().get(type.ordinal()).get());
            for (ModuleType module : modules) {
                if (module.parts().iterator().next() == type) {
                    stack = ArmorModules.install(stack, module);
                    if (stack.isEmpty()) {
                        throw new IllegalStateException("装不上 " + module + " 到 " + type);
                    }
                }
            }
            player.setItemSlot(type.getSlot(), stack);
        }
        setChestMru(player, chestMru);
        player.setHealth(player.getMaxHealth());
        return player;
    }

    private static ServerPlayer plain(GameTestHelper helper, String name, Vec3 relative) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper, UUID.randomUUID(), name);
        for (int i = 0; i <= 60; i++) {
            player.tick();
        }
        Vec3 at = helper.absoluteVec(relative);
        player.moveTo(at.x, at.y, at.z, 0F, 0F);
        player.setHealth(player.getMaxHealth());
        return player;
    }

    private static void setChestMru(ServerPlayer player, int mru) {
        ECCapabilities.mruItem(player.getItemBySlot(EquipmentSlot.CHEST)).ifPresent(handler -> handler.setMRU(mru));
    }

    private static void chargeSuit(ServerPlayer player, int mru) {
        for (ArmorItem.Type type : ArmorParts.player()) {
            ECCapabilities.mruItem(player.getItemBySlot(type.getSlot())).ifPresent(handler -> handler.setMRU(mru));
        }
    }

    private static ServerPlayer shieldBearer(GameTestHelper helper, String name, Vec3 relative, float yaw, boolean[] blocking) {
        ServerLevel level = helper.getLevel();
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        ServerPlayer player = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault()) {
            @Override
            public boolean isBlocking() {
                return blocking[0];
            }
        };
        new OfflineListener(level.getServer(), player,
                CommonListenerCookie.createInitial(profile, false));
        for (int i = 0; i <= 60; i++) {
            player.tick();
        }
        Vec3 at = helper.absoluteVec(relative);
        player.moveTo(at.x, at.y, at.z, yaw, 0F);
        player.setYHeadRot(yaw);
        player.setHealth(player.getMaxHealth());
        return player;
    }

    private static Consumer<LivingDamageEvent.Post> countThorns(LivingEntity victim, LivingEntity from, int[] counter) {
        return event -> {
            if (event.getEntity() == victim && event.getSource().is(DamageTypes.THORNS) && event.getSource().getEntity() == from) {
                counter[0]++;
            }
        };
    }

    private static int chestMru(ServerPlayer player) {
        return ECCapabilities.mruItem(player.getItemBySlot(EquipmentSlot.CHEST)).map(handler -> handler.getMRU()).orElse(-1);
    }

    private static void cleanup(ServerPlayer... players) {
        for (ServerPlayer player : players) {
            AccumulatorEvents.forgetForTest(player);
            ModuleTicker.forgetForTest(player);
            ModuleCache.invalidate(player);
            ECCombatTags.forget(player.getUUID());
            player.getAdvancements().stopListening();
        }
    }

    private static Pig dummy(GameTestHelper helper, BlockPos pos) {
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, pos);
        AttributeInstance health = pig.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(DUMMY_HEALTH);
        }
        pig.setHealth(DUMMY_HEALTH);
        return pig;
    }

    private static float lost(LivingEntity entity) {
        return DUMMY_HEALTH - entity.getHealth();
    }

    private static Holder<Enchantment> enchantment(GameTestHelper helper, ResourceKey<Enchantment> key) {
        return helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    private static DamageSource ray(ServerPlayer shooter) {
        return new DamageSource(ECDamageTypes.holder(shooter.level(), ECGuns.MRU_RAY), null, shooter);
    }

    private static DamageSource melee(ServerPlayer player) {
        return player.damageSources().playerAttack(player);
    }

    private static boolean land(LivingEntity target, DamageSource source, float amount) {
        target.invulnerableTime = 0;
        return target.hurt(source, amount);
    }

    private static boolean hasShred(LivingEntity entity) {
        return entity.hasEffect(ECEffects.ARMOR_SHRED);
    }

    private static int shredLevel(LivingEntity entity) {
        MobEffectInstance effect = entity.getEffect(ECEffects.ARMOR_SHRED);
        return effect == null ? 0 : effect.getAmplifier() + 1;
    }

    private static boolean anchored(LivingEntity entity) {
        return entity.hasEffect(ECEffects.ANCHORED);
    }

    private static void setArmor(LivingEntity entity, double armor, double toughness) {
        AttributeInstance a = entity.getAttribute(Attributes.ARMOR);
        AttributeInstance t = entity.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (a != null) {
            a.setBaseValue(armor);
        }
        if (t != null) {
            t.setBaseValue(toughness);
        }
    }

    @GameTest(template = EMPTY)
    public static void accumulatorDoublesRapidFire(GameTestHelper helper) {
        ServerPlayer gunner = suited(helper, "acc-gat-a", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.ACCUMULATOR);
        ServerPlayer control = suited(helper, "acc-gat-b", new Vec3(4.5D, 1D, 0.5D), 0);
        Pig boosted = dummy(helper, new BlockPos(1, 1, 3));
        Pig normal = dummy(helper, new BlockPos(3, 1, 3));
        try {
            AccumulatorEvents.flush();
            for (int t = 0; t < 100; t++) {
                boosted.hurt(ray(gunner), 2F);
                normal.hurt(ray(control), 2F);
                AccumulatorEvents.flush();
                boosted.invulnerableTime = Math.max(0, boosted.invulnerableTime - 1);
                normal.invulnerableTime = Math.max(0, normal.invulnerableTime - 1);
            }
            helper.assertTrue(lost(normal) == 20F, "对照：没开累加器 100 刻只有 10 发算数，应掉 20，实际 " + lost(normal));
            helper.assertTrue(lost(boosted) == 38F, "开着累加器：第一发 2 + 后面 9 发各 4 = 38，实际 " + lost(boosted));
            float ratio = lost(boosted) / lost(normal);
            helper.assertTrue(ratio >= 1.8F && ratio <= 2.0F, "有效伤害应约翻倍，实际 ×" + ratio);
        } finally {
            cleanup(gunner, control);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void accumulatorCapsAtMaxRatio(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "acc-cap", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.ACCUMULATOR);
        Pig full = dummy(helper, new BlockPos(1, 1, 3));
        Pig half = dummy(helper, new BlockPos(3, 1, 3));
        try {
            for (Pig pig : List.of(full, half)) {
                land(pig, melee(player), 4F);
                for (int i = 0; i < 3; i++) {
                    pig.hurt(melee(player), 4F);
                    AccumulatorEvents.flush();
                }
                helper.assertTrue(AccumulatorEvents.balance(player, pig) == 12F, "前提：被吞掉的三下记了 12，实际 " + AccumulatorEvents.balance(player, pig));
            }
            float before = lost(full);
            land(full, melee(player), 4F);
            AccumulatorEvents.flush();
            helper.assertTrue(lost(full) - before == 8F, "max_ratio 1.0：4 + min(12, 4) = 8，实际 " + (lost(full) - before));
            helper.assertTrue(AccumulatorEvents.balance(player, full) == 0F, "结算以后这笔账清掉（多的作废）");

            AccumulatorEvents.Config.setTestOverrides(new AccumulatorEvents.Config.Values(0.5D, 40, 32));
            try {
                before = lost(half);
                land(half, melee(player), 4F);
                AccumulatorEvents.flush();
                helper.assertTrue(lost(half) - before == 6F, "max_ratio 0.5：4 + min(12, 2) = 6，实际 " + (lost(half) - before));
            } finally {
                AccumulatorEvents.Config.setTestOverrides(null);
            }
        } finally {
            cleanup(player);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public static void accumulatorForgetsAfterIdle(GameTestHelper helper) {
        int forget = AccumulatorEvents.Config.values().forgetTicks();
        if (forget + 20 > 400) {
            helper.fail("forget_ticks 是 " + forget + "，这条测试只等得了 380 刻（默认 40）");
            return;
        }
        ServerPlayer player = suited(helper, "acc-forget", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.ACCUMULATOR);
        Pig pig = dummy(helper, new BlockPos(2, 1, 3));
        land(pig, melee(player), 4F);
        pig.hurt(melee(player), 4F);
        AccumulatorEvents.flush();
        if (AccumulatorEvents.balance(player, pig) != 4F) {
            cleanup(player);
            helper.fail("前提：被吞掉的一下记了 4，实际 " + AccumulatorEvents.balance(player, pig));
            return;
        }
        helper.runAfterDelay(Math.max(1, forget - 5), () -> {
            if (AccumulatorEvents.balance(player, pig) != 4F) {
                cleanup(player);
                helper.fail("到期前（" + (forget - 5) + " 刻）账还应在，实际 " + AccumulatorEvents.balance(player, pig));
            }
        });
        helper.runAfterDelay(forget + 2, () -> {
            try {
                helper.assertTrue(AccumulatorEvents.balance(player, pig) == 0F, "过了 " + forget + " 刻账应作废，实际 " + AccumulatorEvents.balance(player, pig));
                float before = pig.getHealth();
                land(pig, melee(player), 4F);
                AccumulatorEvents.flush();
                helper.assertTrue(before - pig.getHealth() == 4F, "作废以后这一下只打 4，实际 " + (before - pig.getHealth()));
            } finally {
                cleanup(player);
            }
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public static void accumulatorIdleWithZeta(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "acc-zeta", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.ACCUMULATOR);
        Pig withZeta = dummy(helper, new BlockPos(1, 1, 3));
        Pig withoutZeta = dummy(helper, new BlockPos(3, 1, 3));
        SpecialBaubleItem zeta = ECBaubles.ZETA_AMULET.get();
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            cleanup(player);
            helper.fail("玩家没有 EC5 玩家数据");
            return;
        }
        try {
            CuriosApi.getCuriosInventory(player).orElseThrow().setEquippedCurio(zeta.slot(), 0, new ItemStack(zeta));
            CuriosCompat.invalidate(player);
            data.setUBMRU(10_000);
            land(withZeta, melee(player), 4F);
            withZeta.hurt(melee(player), 4F);
            AccumulatorEvents.flush();
            helper.assertTrue(lost(withZeta) == 8F, "前提：戴着 ζ 两下都打实（8），实际 " + lost(withZeta));
            helper.assertTrue(AccumulatorEvents.balance(player, withZeta) == 0F, "戴着 ζ 没有被吞掉的，不记账，实际 " + AccumulatorEvents.balance(player, withZeta));

            CuriosApi.getCuriosInventory(player).orElseThrow().setEquippedCurio(zeta.slot(), 0, ItemStack.EMPTY);
            CuriosCompat.invalidate(player);
            land(withoutZeta, melee(player), 4F);
            withoutZeta.hurt(melee(player), 4F);
            AccumulatorEvents.flush();
            helper.assertTrue(lost(withoutZeta) == 4F, "对照：摘掉 ζ 后紧跟的一下被受击无敌吞掉，实际掉 " + lost(withoutZeta));
            helper.assertTrue(AccumulatorEvents.balance(player, withoutZeta) == 4F, "对照：被吞掉的那一下记账 4，实际 " + AccumulatorEvents.balance(player, withoutZeta));
        } finally {
            CuriosApi.getCuriosInventory(player).ifPresent(handler -> handler.setEquippedCurio(zeta.slot(), 0, ItemStack.EMPTY));
            CuriosCompat.invalidate(player);
            cleanup(player);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void accumulatorRespectsHologramCap(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        double cap = ECHologram.Config.values().maxDamagePerHit();
        if (!(cap > 0D)) {
            helper.fail("前提：全息投影默认有单次封顶，实际 " + cap);
            return;
        }
        HologramEntity boss = ECHologram.HOLOGRAM.get().create(level);
        if (boss == null) {
            helper.fail("建不出全息投影");
            return;
        }
        Vec3 at = helper.absoluteVec(new Vec3(2.5D, 1D, 2.5D));
        boss.moveTo(at.x, at.y, at.z, 0F, 0F);
        boss.setNoAi(true);
        boss.applyConfiguredHealth();
        level.addFreshEntity(boss);
        ServerPlayer player = suited(helper, "acc-holo", new Vec3(4.5D, 1D, 4.5D), 0, ECCombatModules.ACCUMULATOR);
        float hit = (float) (cap * 0.75D);
        try {
            boss.setTestState(HologramEntity.REST, 0, 100, null);
            float full = boss.getHealth();
            land(boss, melee(player), hit);
            helper.assertTrue(full - boss.getHealth() == hit, "前提：第一下打实 " + hit + "，实际 " + (full - boss.getHealth()));
            boss.hurt(melee(player), hit);
            AccumulatorEvents.flush();
            helper.assertTrue(AccumulatorEvents.balance(player, boss) == hit, "前提：被吞掉的一下记账 " + hit + "，实际 " + AccumulatorEvents.balance(player, boss));
            float before = boss.getHealth();
            land(boss, melee(player), hit);
            AccumulatorEvents.flush();
            helper.assertTrue(before - boss.getHealth() == (float) cap,
                    "并进去 " + (hit * 2) + "，最终应只掉单次封顶 " + cap + "，实际 " + (before - boss.getHealth()));
            helper.assertTrue(AccumulatorEvents.balance(player, boss) == 0F, "打实以后账清掉");
        } finally {
            boss.discard();
            cleanup(player);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void accumulatorSkipsBypassCooldown(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "acc-bypass", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.ACCUMULATOR);
        Pig pig = dummy(helper, new BlockPos(2, 1, 3));
        // 原版没有伤害类型在 bypasses_cooldown 标签里（数据包才加），这里让一个近战伤害源自己认这个标签
        DamageSource bypass = new DamageSource(player.damageSources().playerAttack(player).typeHolder(), player, player) {
            @Override
            public boolean is(TagKey<DamageType> tag) {
                return tag == DamageTypeTags.BYPASSES_COOLDOWN || super.is(tag);
            }
        };
        try {
            land(pig, melee(player), 4F);
            float before = lost(pig);
            pig.hurt(bypass, 4F);
            AccumulatorEvents.flush();
            helper.assertTrue(lost(pig) - before == 4F, "前提：bypasses_cooldown 的一下在受击无敌里照样打实，实际 " + (lost(pig) - before));
            helper.assertTrue(AccumulatorEvents.balance(player, pig) == 0F, "bypasses_cooldown 的不记账，实际 " + AccumulatorEvents.balance(player, pig));
            pig.hurt(melee(player), 4F);
            AccumulatorEvents.flush();
            helper.assertTrue(AccumulatorEvents.balance(player, pig) == 4F, "对照：普通的一下被吞掉照记 4，实际 " + AccumulatorEvents.balance(player, pig));
        } finally {
            cleanup(player);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void accumulatorMeleeUsesHitInput(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "acc-melee", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.ACCUMULATOR);
        Pig big = dummy(helper, new BlockPos(1, 1, 3));
        Pig small = dummy(helper, new BlockPos(3, 1, 3));
        try {
            land(big, melee(player), 5F);
            big.hurt(melee(player), 3F);
            AccumulatorEvents.flush();
            helper.assertTrue(AccumulatorEvents.balance(player, big) == 3F, "前提：被吞掉的 3 记账，实际 " + AccumulatorEvents.balance(player, big));
            big.hurt(melee(player), 7F);
            AccumulatorEvents.flush();
            helper.assertTrue(lost(big) == 7F && AccumulatorEvents.balance(player, big) == 3F,
                    "受击无敌里比上一下重的只打出差额（共 7），不记也不结算，实际掉 " + lost(big) + "、账 " + AccumulatorEvents.balance(player, big));
            float before = lost(big);
            land(big, melee(player), 5F);
            AccumulatorEvents.flush();
            helper.assertTrue(lost(big) - before == 8F, "攒了 3、这一下 5：5 + 3 = 8，实际 " + (lost(big) - before));

            land(small, melee(player), 2F);
            for (int i = 0; i < 3; i++) {
                small.hurt(melee(player), 2F);
            }
            AccumulatorEvents.flush();
            before = lost(small);
            land(small, melee(player), 2F);
            AccumulatorEvents.flush();
            helper.assertTrue(lost(small) - before == 4F, "攒了 6、这一下 2：2 + min(6, 2) = 4，实际 " + (lost(small) - before));
        } finally {
            cleanup(player);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void accumulatorBlockedAttackKeepsBalance(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "acc-block", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.ACCUMULATOR);
        Pig pig = dummy(helper, new BlockPos(2, 1, 3));
        boolean[] blocking = {false};
        Consumer<LivingIncomingDamageEvent> lateBlock = event -> {
            if (blocking[0] && event.getEntity() == pig) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingIncomingDamageEvent.class, lateBlock);
        try {
            land(pig, melee(player), 4F);
            pig.hurt(melee(player), 4F);
            AccumulatorEvents.flush();
            helper.assertTrue(AccumulatorEvents.balance(player, pig) == 4F, "前提：记账 4，实际 " + AccumulatorEvents.balance(player, pig));

            blocking[0] = true;
            pig.invulnerableTime = 20;
            pig.hurt(melee(player), 4F);
            AccumulatorEvents.flush();
            helper.assertTrue(AccumulatorEvents.balance(player, pig) == 4F, "受击无敌里被拦下的那一下不记账，实际 " + AccumulatorEvents.balance(player, pig));
            float before = lost(pig);
            land(pig, melee(player), 4F);
            AccumulatorEvents.flush();
            helper.assertTrue(lost(pig) == before, "前提：被拦下的一下没掉血");
            helper.assertTrue(AccumulatorEvents.balance(player, pig) == 4F, "被拦下的不结算，账留着，实际 " + AccumulatorEvents.balance(player, pig));

            blocking[0] = false;
            land(pig, melee(player), 4F);
            AccumulatorEvents.flush();
            helper.assertTrue(lost(pig) - before == 8F, "放行以后的下一下照常结算：4 + 4 = 8，实际 " + (lost(pig) - before));
        } finally {
            NeoForge.EVENT_BUS.unregister(lateBlock);
            cleanup(player);
        }
        helper.succeed();
    }

    // 有的混合端判整下吞掉的门槛是受击无敌时长的一半、插件能改，这里用排在累加器后面的监听器清掉无敌帧模拟
    @GameTest(template = EMPTY)
    public static void accumulatorDropsAccrualThatLanded(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "acc-landed", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.ACCUMULATOR);
        Pig pig = dummy(helper, new BlockPos(2, 1, 3));
        boolean[] clearing = {false};
        Consumer<LivingIncomingDamageEvent> clearCooldown = event -> {
            if (clearing[0] && event.getEntity() == pig) {
                pig.invulnerableTime = 0;
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingIncomingDamageEvent.class, clearCooldown);
        try {
            land(pig, melee(player), 4F);
            pig.hurt(melee(player), 4F);
            AccumulatorEvents.flush();
            helper.assertTrue(AccumulatorEvents.balance(player, pig) == 4F, "前提：被吞掉的一下记账 4，实际 " + AccumulatorEvents.balance(player, pig));

            float before = lost(pig);
            clearing[0] = true;
            pig.invulnerableTime = 12;
            pig.hurt(melee(player), 4F);
            AccumulatorEvents.flush();
            helper.assertTrue(lost(pig) - before == 4F, "前提：受击无敌在累加器之后被清掉，这一下打实了 4，实际 " + (lost(pig) - before));
            helper.assertTrue(AccumulatorEvents.balance(player, pig) == 4F,
                    "打实了的那一下不记账（账没变成 8）、也不结算（账没被清掉），实际 " + AccumulatorEvents.balance(player, pig));
        } finally {
            NeoForge.EVENT_BUS.unregister(clearCooldown);
            cleanup(player);
        }
        helper.succeed();
    }

    // 混合端在 LivingHurtEvent 之后才格挡，按它的顺序手动发：攻击 → 受伤 → LivingShieldBlockEvent → LivingDamageEvent(0)
    @GameTest(template = EMPTY)
    public static void accumulatorSkipsShieldBlock(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer attacker = suited(helper, "acc-shield-a", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.ACCUMULATOR);
        boolean[] blocking = {false};
        ServerPlayer bearer = shieldBearer(helper, "acc-shield-b", new Vec3(2.5D, 1D, 0.5D), 90F, blocking);
        boolean pvp = server.isPvpAllowed();
        try {
            server.setPvpAllowed(true);
            land(bearer, melee(attacker), 4F);
            bearer.hurt(melee(attacker), 4F);
            AccumulatorEvents.flush();
            helper.assertTrue(AccumulatorEvents.balance(attacker, bearer) == 4F, "前提：没举盾时被吞掉的一下记账 4，实际 " + AccumulatorEvents.balance(attacker, bearer));

            blocking[0] = true;
            bearer.setHealth(bearer.getMaxHealth());
            land(bearer, melee(attacker), 4F);
            AccumulatorEvents.flush();
            helper.assertTrue(bearer.getHealth() == bearer.getMaxHealth(), "前提：纯 Forge 上盾牌整下挡掉、没掉血，实际 " + bearer.getHealth());
            helper.assertTrue(AccumulatorEvents.balance(attacker, bearer) == 4F, "纯 Forge：举盾挡掉的一下不结算，账留着，实际 " + AccumulatorEvents.balance(attacker, bearer));

            DamageSource shielded = melee(attacker);
            bearer.invulnerableTime = 0;
            ECDamageTests.incoming(bearer, shielded, 4F);
            ECLivingHurtEvent hurt = ECDamageTests.hurt(bearer, shielded, 4F);
            NeoForge.EVENT_BUS.post(new LivingShieldBlockEvent(bearer, new DamageContainer(shielded, hurt.getAmount()), true));
            ECDamageTests.post(bearer, shielded, 0F);
            AccumulatorEvents.flush();
            helper.assertTrue(hurt.getAmount() == 4F, "混合端的顺序：举盾挡得住的一下不并进补伤，实际 " + hurt.getAmount());
            helper.assertTrue(AccumulatorEvents.balance(attacker, bearer) == 4F,
                    "混合端的顺序：盾牌整下挡掉以后的 LivingDamageEvent(0) 不清账，实际 " + AccumulatorEvents.balance(attacker, bearer));
        } finally {
            server.setPvpAllowed(pvp);
            cleanup(attacker, bearer);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void accumulatorAccruesAtTickEnd(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "acc-tick", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.ACCUMULATOR);
        Pig pig = dummy(helper, new BlockPos(2, 1, 3));
        land(pig, melee(player), 4F);
        pig.invulnerableTime = 15;
        pig.hurt(melee(player), 4F);
        if (lost(pig) != 4F || AccumulatorEvents.balance(player, pig) != 0F) {
            cleanup(player);
            helper.fail("前提：第二下被吞掉、本刻末之前还没入账，实际掉 " + lost(pig) + "、账 " + AccumulatorEvents.balance(player, pig));
            return;
        }
        helper.runAfterDelay(1, () -> {
            try {
                helper.assertTrue(AccumulatorEvents.balance(player, pig) == 4F, "本刻末自动入账 4，实际 " + AccumulatorEvents.balance(player, pig));
            } finally {
                cleanup(player);
            }
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public static void shredThreeHitsCutArmor(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "shred-three", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.SHRED);
        Pig pig = dummy(helper, new BlockPos(2, 1, 3));
        setArmor(pig, 10D, 4D);
        try {
            ShredEvents.flush();
            for (int i = 0; i < 3; i++) {
                land(pig, melee(player), 1F);
                ShredEvents.flush();
            }
            helper.assertTrue(shredLevel(pig) == 3, "三下应是破甲 III，实际 " + shredLevel(pig));
            helper.assertTrue(pig.getAttributeValue(Attributes.ARMOR) == 4D && pig.getAttributeValue(Attributes.ARMOR_TOUGHNESS) == 1D,
                    "护甲应 10 → 4、韧性 4 → 1，实际 " + pig.getAttributeValue(Attributes.ARMOR) + " / " + pig.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        } finally {
            cleanup(player);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void shredCapsAtMaxLevel(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "shred-cap", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.SHRED);
        Pig five = dummy(helper, new BlockPos(1, 1, 3));
        Pig three = dummy(helper, new BlockPos(3, 1, 3));
        Pig sameTick = dummy(helper, new BlockPos(2, 1, 1));
        setArmor(five, 20D, 0D);
        try {
            ShredEvents.flush();
            for (int i = 0; i < 7; i++) {
                land(five, melee(player), 1F);
                ShredEvents.flush();
            }
            helper.assertTrue(shredLevel(five) == 5 && five.getAttributeValue(Attributes.ARMOR) == 10D,
                    "七下应封顶 V 级、护甲 20 → 10，实际 " + shredLevel(five) + " 级 / " + five.getAttributeValue(Attributes.ARMOR));

            ShredEvents.Config.Values d = ShredEvents.Config.DEFAULTS;
            ShredEvents.Config.setTestOverrides(new ShredEvents.Config.Values(d.armorPerLevel(), d.toughnessPerLevel(), 3, d.durationTicks()));
            try {
                for (int i = 0; i < 5; i++) {
                    land(three, melee(player), 1F);
                    ShredEvents.flush();
                }
            } finally {
                ShredEvents.Config.setTestOverrides(null);
            }
            helper.assertTrue(shredLevel(three) == 3, "max_level 3 时应停在 III，实际 " + shredLevel(three));

            for (int i = 0; i < 3; i++) {
                land(sameTick, melee(player), 1F);
            }
            ShredEvents.flush();
            helper.assertTrue(shredLevel(sameTick) == 1, "同一刻对同一只的几下只叠一层，实际 " + shredLevel(sameTick));
        } finally {
            cleanup(player);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public static void shredWearsOff(GameTestHelper helper) {
        int duration = ShredEvents.Config.values().durationTicks();
        if (duration + 20 > 300) {
            helper.fail("duration_ticks 是 " + duration + "，这条测试只等得了 280 刻（默认 100）");
            return;
        }
        ServerPlayer player = suited(helper, "shred-off", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.SHRED);
        Pig pig = dummy(helper, new BlockPos(2, 1, 3));
        setArmor(pig, 10D, 0D);
        ShredEvents.flush();
        land(pig, melee(player), 1F);
        ShredEvents.flush();
        land(pig, melee(player), 1F);
        ShredEvents.flush();
        cleanup(player);
        if (shredLevel(pig) != 2) {
            helper.fail("前提：两下叠到破甲 II，实际 " + shredLevel(pig));
            return;
        }
        helper.runAfterDelay(Math.max(1, duration - 10), () -> helper.assertTrue(shredLevel(pig) == 2,
                "到期前（" + (duration - 10) + " 刻）还应是破甲 II，实际 " + shredLevel(pig)));
        helper.runAfterDelay(duration + 5, () -> {
            helper.assertFalse(hasShred(pig), duration + " 刻没再叠应全部消失");
            helper.assertTrue(pig.getAttributeValue(Attributes.ARMOR) == 10D, "护甲应复原到 10，实际 " + pig.getAttributeValue(Attributes.ARMOR));
            helper.succeed();
        });
    }

    @GameTest(template = LARGE)
    public static void shredOnlyLandedHits(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "shred-land", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.SHRED);
        Pig attackBlocked = dummy(helper, new BlockPos(2, 1, 2));
        Pig hurtCanceled = dummy(helper, new BlockPos(4, 1, 2));
        Pig damageCanceled = dummy(helper, new BlockPos(6, 1, 2));
        Pig zeroDamage = dummy(helper, new BlockPos(8, 1, 2));
        Pig absorbed = dummy(helper, new BlockPos(2, 1, 6));
        Pig normal = dummy(helper, new BlockPos(4, 1, 6));
        Consumer<LivingIncomingDamageEvent> blockAttack = event -> {
            if (event.getEntity() == attackBlocked) {
                event.setCanceled(true);
            }
        };
        Consumer<ECLivingHurtEvent> cancelHurt = event -> {
            if (event.getEntity() == hurtCanceled) {
                event.setCanceled(true);
            }
        };
        Consumer<LivingDamageEvent.Pre> lateCancelDamage = event -> {
            if (event.getEntity() == damageCanceled) {
                DamageStages.setAfterAbsorption(event, 0F);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingIncomingDamageEvent.class, blockAttack);
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ECLivingHurtEvent.class, cancelHurt);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDamageEvent.Pre.class, lateCancelDamage);
        try {
            ShredEvents.flush();
            land(attackBlocked, melee(player), 2F);
            land(hurtCanceled, melee(player), 2F);
            land(damageCanceled, melee(player), 2F);
            // 破甲在 Post 上登记，伤害阶段被压成 0 的那一下到 Post 时已经没掉血，当场就不登记
            helper.assertTrue(ShredEvents.pendingCount() == 0, "前提：三下都没打实，没有等本刻末结算的，实际 " + ShredEvents.pendingCount());
            // 混合端：别的模组取消原伤害、举盾整下挡掉时插件放行后照发 LivingDamageEvent(0)
            ECDamageTests.post(zeroDamage, melee(player), 0F);
            ECDamageTests.allowAbsorption(absorbed, 10F);
            land(absorbed, melee(player), 4F);
            helper.assertTrue(absorbed.getAbsorptionAmount() == 6F && lost(absorbed) == 0F, "前提：黄心整下吃掉了这一下");
            land(normal, melee(player), 2F);
            ShredEvents.flush();
            helper.assertFalse(hasShred(attackBlocked), "攻击被拦的不叠");
            helper.assertFalse(hasShred(hurtCanceled), "受伤事件被取消的不叠");
            helper.assertFalse(hasShred(damageCanceled), "伤害事件被排在后面的监听器取消的不叠");
            helper.assertFalse(hasShred(zeroDamage), "混合端按 0 发来的 LivingDamageEvent 不叠");
            helper.assertTrue(hasShred(absorbed), "吃掉了伤害吸收的算打实，叠一层");
            helper.assertTrue(hasShred(normal), "照常打中的叠一层");
        } finally {
            NeoForge.EVENT_BUS.unregister(blockAttack);
            NeoForge.EVENT_BUS.unregister(cancelHurt);
            NeoForge.EVENT_BUS.unregister(lateCancelDamage);
            cleanup(player);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void shredSkipsImmune(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "shred-immune", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.SHRED);
        ServerPlayer without = suited(helper, "shred-none", new Vec3(4.5D, 1D, 0.5D), 0);
        Pig immune = dummy(helper, new BlockPos(1, 1, 3));
        Pig open = dummy(helper, new BlockPos(3, 1, 3));
        Pig untouched = dummy(helper, new BlockPos(2, 1, 1));
        setArmor(immune, 10D, 0D);
        Consumer<MobEffectEvent.Applicable> deny = event -> {
            if (event.getEntity() == immune && event.getEffectInstance().is(ECEffects.ARMOR_SHRED)) {
                event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, MobEffectEvent.Applicable.class, deny);
        try {
            ShredEvents.flush();
            land(immune, melee(player), 1F);
            land(open, melee(player), 1F);
            land(untouched, melee(without), 1F);
            ShredEvents.flush();
            helper.assertFalse(hasShred(immune), "免疫的不吃破甲");
            helper.assertTrue(immune.getAttributeValue(Attributes.ARMOR) == 10D, "免疫的护甲不变，实际 " + immune.getAttributeValue(Attributes.ARMOR));
            helper.assertTrue(hasShred(open), "对照：没免疫的吃破甲");
            helper.assertFalse(hasShred(untouched), "没装削减模块的玩家打不出破甲");
        } finally {
            NeoForge.EVENT_BUS.unregister(deny);
            cleanup(player, without);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void shredStacksAtTickEnd(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "shred-tick", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.SHRED);
        Pig pig = dummy(helper, new BlockPos(2, 1, 3));
        land(pig, melee(player), 1F);
        if (lost(pig) != 1F || hasShred(pig)) {
            cleanup(player);
            helper.fail("前提：打实了一下、本刻末之前还没叠，实际掉 " + lost(pig) + "、破甲 " + shredLevel(pig));
            return;
        }
        helper.runAfterDelay(1, () -> {
            try {
                helper.assertTrue(shredLevel(pig) == 1, "本刻末自动叠上破甲 I，实际 " + shredLevel(pig));
            } finally {
                cleanup(player);
            }
            helper.succeed();
        });
    }

    // 照 Mob.doHurtTarget 打中以后调 doPostAttackEffects；荆棘按几率触发，重复到触发为止
    @GameTest(template = EMPTY)
    public static void shredSkipsThorns(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "shred-thorns", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.SHRED);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 1, 1));
        player.getItemBySlot(EquipmentSlot.CHEST).enchant(enchantment(helper, Enchantments.THORNS), 3);
        try {
            helper.assertTrue(helper.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getTag(ECDamageTypes.REFLECTED).isPresent(),
                    "伤害类型标签 essentialcraft5:reflected 应已加载");
            ShredEvents.flush();
            float before = zombie.getHealth();
            player.hurt(zombie.damageSources().mobAttack(zombie), 4F);
            helper.assertTrue(zombie.getHealth() < before, "前提：宅男全套的反伤打到了僵尸");
            ShredEvents.flush();
            helper.assertFalse(hasShred(zombie), "宅男全套的反伤不叠破甲");

            boolean triggered = false;
            for (int i = 0; i < 64 && !triggered; i++) {
                zombie.invulnerableTime = 0;
                float hp = zombie.getHealth();
                EnchantmentHelper.doPostAttackEffects(helper.getLevel(), player, zombie.damageSources().mobAttack(zombie));
                triggered = zombie.getHealth() < hp;
            }
            helper.assertTrue(triggered, "前提：荆棘打回了僵尸");
            ShredEvents.flush();
            helper.assertFalse(hasShred(zombie), "荆棘打回去的伤害不叠破甲");

            land(zombie, melee(player), 1F);
            ShredEvents.flush();
            helper.assertTrue(hasShred(zombie), "对照：自己打实的一下照叠");
        } finally {
            cleanup(player);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void shredSkipsSigmaReflect(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "shred-sigma", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.SHRED);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 1, 1));
        SpecialBaubleItem sigma = ECBaubles.SIGMA_RING.get();
        try {
            CuriosApi.getCuriosInventory(player).orElseThrow().setEquippedCurio(sigma.slot(), 0, new ItemStack(sigma));
            CuriosCompat.invalidate(player);
            BaubleCombatEvents.setSigmaRollForTest(0F);
            BaubleCombatEvents.flushSigma();
            ShredEvents.flush();
            player.hurt(zombie.damageSources().mobAttack(zombie), 4F);
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "前提：σ 必中，自己免伤");
            ShredEvents.flush();
            helper.assertFalse(hasShred(zombie), "前提：σ 结算之前僵尸没有破甲");
            zombie.invulnerableTime = 0;
            float before = zombie.getHealth();
            helper.assertTrue(BaubleCombatEvents.flushSigma() == 1 && zombie.getHealth() < before, "前提：σ 在结算时把这一下反给了僵尸");
            ShredEvents.flush();
            helper.assertFalse(hasShred(zombie), "σ 的反弹不叠破甲");
        } finally {
            BaubleCombatEvents.setSigmaRollForTest(null);
            CuriosApi.getCuriosInventory(player).ifPresent(handler -> handler.setEquippedCurio(sigma.slot(), 0, ItemStack.EMPTY));
            CuriosCompat.invalidate(player);
            cleanup(player);
        }
        helper.succeed();
    }

    // 不直接调 nuChain：它会打到隔壁测试结构里的怪
    @GameTest(template = EMPTY)
    public static void shredCountsNuChain(GameTestHelper helper) {
        ServerPlayer player = suited(helper, "shred-nu", new Vec3(0.5D, 1D, 0.5D), 0, ECCombatModules.SHRED);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 1, 1));
        try {
            ShredEvents.flush();
            zombie.invulnerableTime = 0;
            boolean hit = BaubleEffects.asBaubleDamage(() -> zombie.hurt(player.damageSources().playerAttack(player), BaubleEffects.NU_DAMAGE));
            helper.assertTrue(hit, "前提：ν 的连锁打中了僵尸");
            ShredEvents.flush();
            helper.assertTrue(hasShred(zombie), "ν 的连锁照叠一层");
        } finally {
            cleanup(player);
        }
        helper.succeed();
    }

    /** 先付这一秒的电费（相位锚每秒耗电，付成了才生效） */
    private static ServerPlayer anchorOwner(GameTestHelper helper, String name, Vec3 relative, int chestMru) {
        ServerPlayer owner = suited(helper, name, relative, chestMru, ECCombatModules.PHASE_ANCHOR);
        ModuleTicker.pay(owner);
        return owner;
    }

    // 测试只扫自己结构里的东西：默认 16 格会扫到隔壁测试的生物
    private static int tickWithin(ServerPlayer owner, int radius, int effectTicks) {
        PhaseAnchorEvents.Config.Values d = PhaseAnchorEvents.Config.values();
        PhaseAnchorEvents.Config.setTestOverrides(new PhaseAnchorEvents.Config.Values(radius, d.mruPerSecond(), d.affectPlayers(), d.combatTicks(),
                effectTicks > 0 ? effectTicks : d.effectTicks()));
        try {
            return PhaseAnchorEvents.tick(owner);
        } finally {
            PhaseAnchorEvents.Config.setTestOverrides(null);
        }
    }

    @GameTest(template = LARGE)
    public static void anchorStopsEndermanTeleport(GameTestHelper helper) {
        ServerPlayer owner = anchorOwner(helper, "anc-ender", new Vec3(3.5D, 1D, 3.5D), 100_000);
        EnderMan near = helper.spawnWithNoFreeWill(EntityType.ENDERMAN, new BlockPos(4, 1, 4));
        EnderMan far = helper.spawnWithNoFreeWill(EntityType.ENDERMAN, new BlockPos(9, 1, 9));
        try {
            int count = tickWithin(owner, 2, 0);
            helper.assertTrue(count == 1 && anchored(near) && !anchored(far), "半径 2：只锚住近的那只，实际 " + count + " 只、近 " + anchored(near) + "、远 " + anchored(far));
            Method teleport = ObfuscationReflectionHelper.findMethod(EnderMan.class, ENDERMAN_RANDOM_TELEPORT);
            Vec3 before = near.position();
            for (int i = 0; i < 32; i++) {
                teleport.invoke(near);
            }
            helper.assertTrue(near.position().equals(before), "锚住的末影人瞬移不走，实际 " + before + " → " + near.position());
        } catch (ReflectiveOperationException e) {
            helper.fail("调不到末影人的随机瞬移：" + e);
            return;
        } finally {
            cleanup(owner);
        }
        helper.succeed();
    }

    @GameTest(template = LARGE)
    public static void anchorStopsShulkerTeleport(GameTestHelper helper) {
        ServerPlayer owner = anchorOwner(helper, "anc-shulker", new Vec3(3.5D, 1D, 3.5D), 100_000);
        Shulker near = helper.spawnWithNoFreeWill(EntityType.SHULKER, new BlockPos(4, 1, 5));
        Shulker far = helper.spawnWithNoFreeWill(EntityType.SHULKER, new BlockPos(9, 1, 9));
        try {
            tickWithin(owner, 3, 60);
            MobEffectInstance effect = near.getEffect(ECEffects.ANCHORED);
            helper.assertTrue(effect != null && effect.getDuration() == 60 && effect.showIcon(), "近的潜影贝挂 60 刻带图标的锚定，实际 " + effect);
            Vec3 to = near.position().add(0D, 3D, 0D);
            helper.assertTrue(EventHooks.onEnderTeleport(near, to.x, to.y, to.z).isCanceled(), "锚住的潜影贝换位置被拦");
            helper.assertFalse(anchored(far), "范围外的潜影贝不锚");
            helper.assertFalse(EventHooks.onEnderTeleport(far, to.x, to.y, to.z).isCanceled(), "范围外的潜影贝照常换位置");
        } finally {
            cleanup(owner);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void anchorSkipsImmuneAndSpared(GameTestHelper helper) {
        ServerPlayer owner = anchorOwner(helper, "anc-immune", new Vec3(2.5D, 1D, 2.5D), 100_000);
        Zombie immune = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 1, 3));
        EnderMan named = helper.spawnWithNoFreeWill(EntityType.ENDERMAN, new BlockPos(3, 1, 3));
        named.setCustomName(Component.literal("Ender"));
        EnderMan plainEnder = helper.spawnWithNoFreeWill(EntityType.ENDERMAN, new BlockPos(3, 1, 1));
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(1, 1, 1));
        try {
            helper.assertTrue(BuiltInRegistries.ENTITY_TYPE.getTag(ECCombatModules.ANCHOR_IMMUNE).isPresent(), "实体标签 anchor_immune 应已加载");
            PhaseAnchorEvents.setImmuneForTest(Set.of(EntityType.ZOMBIE));
            try {
                tickWithin(owner, 2, 0);
            } finally {
                PhaseAnchorEvents.setImmuneForTest(Set.of());
            }
            helper.assertFalse(anchored(immune), "anchor_immune 里的不锚");
            helper.assertFalse(anchored(named), "起了名字的不锚（isSpared）");
            helper.assertFalse(anchored(pig), "不是敌对生物的不锚");
            helper.assertTrue(anchored(plainEnder), "对照：普通的末影人锚住");
        } finally {
            cleanup(owner);
        }
        helper.succeed();
    }

    private static boolean pearlBlocked(GameTestHelper helper, ServerPlayer other) {
        ThrownEnderpearl pearl = new ThrownEnderpearl(helper.getLevel(), other);
        Vec3 to = other.position().add(2D, 0D, 0D);
        BlockHitResult hit = new BlockHitResult(to, Direction.UP, BlockPos.containing(to), false);
        boolean canceled = EventHooks.onEnderPearlLand(other, to.x, to.y, to.z, pearl, 5F, hit).isCanceled();
        pearl.discard();
        return canceled;
    }

    @GameTest(template = EMPTY)
    public static void anchorSkipsPlayersWithoutMutualCombat(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer owner = anchorOwner(helper, "anc-pv-own", new Vec3(0.5D, 1D, 0.5D), 100_000);
        ServerPlayer other = plain(helper, "anc-pv-oth", new Vec3(2.5D, 1D, 2.5D));
        boolean pvp = server.isPvpAllowed();
        try {
            server.setPvpAllowed(true);
            int now = server.getTickCount();
            helper.assertTrue(PhaseAnchorEvents.anchor(owner, List.of(other), now) == 0 && !anchored(other), "没交过手的玩家不锚");
            helper.assertFalse(pearlBlocked(helper, other), "没交过手的玩家扔珍珠照常");
            land(other, melee(owner), 1F);
            helper.assertTrue(ECCombatTags.lastLanded(owner.getUUID(), other.getUUID()) >= 0, "前提：主人打过对方一下");
            helper.assertTrue(PhaseAnchorEvents.anchor(owner, List.of(other), now) == 0 && !anchored(other), "只有主人动过手不算互相交过手，不锚");
            helper.assertFalse(pearlBlocked(helper, other), "只有一方动过手，珍珠照常");
        } finally {
            server.setPvpAllowed(pvp);
            cleanup(owner, other);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void anchorPlayersAfterMutualCombat(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer owner = anchorOwner(helper, "anc-mu-own", new Vec3(0.5D, 1D, 0.5D), 100_000);
        ServerPlayer other = plain(helper, "anc-mu-oth", new Vec3(2.5D, 1D, 2.5D));
        boolean pvp = server.isPvpAllowed();
        try {
            server.setPvpAllowed(true);
            land(other, melee(owner), 1F);
            land(owner, melee(other), 1F);
            ECCombatTags.flushPending();
            int now = server.getTickCount();
            helper.assertTrue(ECCombatTags.inMutualCombat(owner, other, now, PhaseAnchorEvents.Config.values().combatTicks()), "前提：双方都打过对方");

            PhaseAnchorEvents.Config.Values d = PhaseAnchorEvents.Config.DEFAULTS;
            PhaseAnchorEvents.Config.setTestOverrides(new PhaseAnchorEvents.Config.Values(d.radius(), d.mruPerSecond(), false, d.combatTicks(), d.effectTicks()));
            try {
                helper.assertTrue(PhaseAnchorEvents.anchor(owner, List.of(other), now) == 0, "affect_players 关掉时不锚玩家");
            } finally {
                PhaseAnchorEvents.Config.setTestOverrides(null);
            }
            server.setPvpAllowed(false);
            helper.assertTrue(PhaseAnchorEvents.anchor(owner, List.of(other), now) == 0 && !anchored(other), "PvP 关掉（打不了对方）时不锚");
            server.setPvpAllowed(true);

            helper.assertTrue(PhaseAnchorEvents.anchor(owner, List.of(other), now) == 1 && anchored(other), "互相交过手：对方挂上锚定");
            helper.assertTrue(pearlBlocked(helper, other), "锚住的玩家珍珠被拦");

            int window = PhaseAnchorEvents.Config.values().combatTicks();
            ECCombatTags.forget(owner.getUUID());
            ECCombatTags.record(owner.getUUID(), other.getUUID(), now - window - 1);
            ECCombatTags.record(other.getUUID(), owner.getUUID(), now - window - 1);
            other.removeEffect(ECEffects.ANCHORED);
            helper.assertTrue(PhaseAnchorEvents.anchor(owner, List.of(other), now) == 0 && !anchored(other), "过了 " + window + " 刻不再锚");
            helper.assertFalse(pearlBlocked(helper, other), "过了窗口珍珠放开");
        } finally {
            server.setPvpAllowed(pvp);
            cleanup(owner, other);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void anchorIgnoresSuitReflect(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer owner = anchorOwner(helper, "anc-refl-own", new Vec3(0.5D, 1D, 0.5D), 100_000);
        ServerPlayer other = suited(helper, "anc-refl-oth", new Vec3(2.5D, 1D, 2.5D), 0);
        chargeSuit(other, 1_000_000);
        int[] reflected = {0};
        Consumer<LivingDamageEvent.Post> watch = countThorns(owner, other, reflected);
        boolean pvp = server.isPvpAllowed();
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingDamageEvent.Post.class, watch);
        try {
            server.setPvpAllowed(true);
            land(other, melee(owner), 4F);
            ECCombatTags.flushPending();
            helper.assertTrue(reflected[0] > 0, "前提：对方的套装以他的名义反伤了主人");
            int now = server.getTickCount();
            helper.assertTrue(ECCombatTags.lastLanded(owner.getUUID(), other.getUUID()) >= 0, "前提：主人那一下算打过对方");
            helper.assertTrue(ECCombatTags.lastLanded(other.getUUID(), owner.getUUID()) < 0, "反伤不算对方打过主人");
            helper.assertFalse(ECCombatTags.inMutualCombat(owner, other, now, PhaseAnchorEvents.Config.values().combatTicks()), "不算互相交过手");
            helper.assertTrue(PhaseAnchorEvents.anchor(owner, List.of(other), now) == 0 && !anchored(other), "反伤凑不满「互相交过手」，不锚");
            helper.assertFalse(pearlBlocked(helper, other), "珍珠照常");
        } finally {
            NeoForge.EVENT_BUS.unregister(watch);
            server.setPvpAllowed(pvp);
            cleanup(owner, other);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void anchorIgnoresThorns(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer owner = anchorOwner(helper, "anc-thorn-own", new Vec3(0.5D, 1D, 0.5D), 100_000);
        ServerPlayer other = plain(helper, "anc-thorn-oth", new Vec3(2.5D, 1D, 2.5D));
        ItemStack chest = new ItemStack(Items.DIAMOND_CHESTPLATE);
        chest.enchant(enchantment(helper, Enchantments.THORNS), 3);
        other.setItemSlot(EquipmentSlot.CHEST, chest);
        int[] thorns = {0};
        Consumer<LivingDamageEvent.Post> watch = countThorns(owner, other, thorns);
        boolean pvp = server.isPvpAllowed();
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingDamageEvent.Post.class, watch);
        try {
            server.setPvpAllowed(true);
            for (int i = 0; i < 64 && thorns[0] == 0; i++) {
                other.setHealth(other.getMaxHealth());
                owner.setHealth(owner.getMaxHealth());
                owner.invulnerableTime = 0;
                if (land(other, melee(owner), 1F)) {
                    EnchantmentHelper.doPostAttackEffects(helper.getLevel(), other, owner.damageSources().playerAttack(owner));
                }
            }
            ECCombatTags.flushPending();
            helper.assertTrue(thorns[0] > 0, "前提：荆棘以对方的名义打回了主人");
            int now = server.getTickCount();
            helper.assertTrue(ECCombatTags.lastLanded(owner.getUUID(), other.getUUID()) >= 0, "前提：主人打过对方");
            helper.assertTrue(ECCombatTags.lastLanded(other.getUUID(), owner.getUUID()) < 0, "荆棘不算对方打过主人");
            helper.assertFalse(ECCombatTags.inMutualCombat(owner, other, now, PhaseAnchorEvents.Config.values().combatTicks()), "不算互相交过手");
            helper.assertTrue(PhaseAnchorEvents.anchor(owner, List.of(other), now) == 0 && !anchored(other), "不锚");
            helper.assertFalse(pearlBlocked(helper, other), "珍珠照常");
        } finally {
            NeoForge.EVENT_BUS.unregister(watch);
            server.setPvpAllowed(pvp);
            cleanup(owner, other);
        }
        helper.succeed();
    }

    // 测试玩家不进世界、不走真 tick，这里把 tickCount 摆到相位上、手动往事件总线发 PlayerTickEvent
    @GameTest(template = EMPTY)
    public static void anchorRunsFromPlayerTick(GameTestHelper helper) {
        ServerPlayer owner = anchorOwner(helper, "anc-tick", new Vec3(2.5D, 1D, 2.5D), 100_000);
        EnderMan ender = helper.spawnWithNoFreeWill(EntityType.ENDERMAN, new BlockPos(2, 1, 3));
        int base = PhaseAnchorEvents.INTERVAL * 10;
        PhaseAnchorEvents.Config.Values d = PhaseAnchorEvents.Config.values();
        try {
            PhaseAnchorEvents.Config.setTestOverrides(new PhaseAnchorEvents.Config.Values(2, d.mruPerSecond(), d.affectPlayers(), d.combatTicks(), d.effectTicks()));
            try {
                owner.tickCount = base + Math.floorMod(PhaseAnchorEvents.PHASE + 1 - owner.getId(), PhaseAnchorEvents.INTERVAL);
                NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(owner));
                helper.assertFalse(anchored(ender), "不在相位上的那一刻不扫");
                owner.tickCount = base + Math.floorMod(PhaseAnchorEvents.PHASE - owner.getId(), PhaseAnchorEvents.INTERVAL);
                NeoForge.EVENT_BUS.post(new PlayerTickEvent.Pre(owner));
                helper.assertFalse(anchored(ender), "刻开头（START）不扫");
                NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(owner));
            } finally {
                PhaseAnchorEvents.Config.setTestOverrides(null);
            }
            helper.assertTrue(anchored(ender), "在相位上的刻末尾扫一次，范围内的末影人挂上锚定");
        } finally {
            cleanup(owner);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void anchorNeedsPower(GameTestHelper helper) {
        ServerPlayer owner = suited(helper, "anc-power", new Vec3(2.5D, 1D, 2.5D), 0, ECCombatModules.PHASE_ANCHOR);
        EnderMan ender = helper.spawnWithNoFreeWill(EntityType.ENDERMAN, new BlockPos(2, 1, 3));
        try {
            helper.assertTrue(ModuleTicker.pay(owner) == 0, "前提：没电付不起");
            helper.assertTrue(tickWithin(owner, 2, 0) == 0 && !anchored(ender), "缺电时不锚");
            int cost = PhaseAnchorEvents.Config.values().mruPerSecond();
            setChestMru(owner, 10_000);
            helper.assertTrue(ModuleTicker.pay(owner) == cost && chestMru(owner) == 10_000 - cost, "补上电：这一秒扣 " + cost + "，实际剩 " + chestMru(owner));
            helper.assertTrue(tickWithin(owner, 2, 0) == 1 && anchored(ender), "付了电费照锚");
        } finally {
            cleanup(owner);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void anchorOffWhenSwitchedOff(GameTestHelper helper) {
        ServerPlayer owner = suited(helper, "anc-off", new Vec3(2.5D, 1D, 2.5D), 10_000, ECCombatModules.PHASE_ANCHOR);
        EnderMan ender = helper.spawnWithNoFreeWill(EntityType.ENDERMAN, new BlockPos(2, 1, 3));
        try {
            ItemStack legs = owner.getItemBySlot(EquipmentSlot.LEGS);
            helper.assertTrue(ArmorModules.setOn(legs, 0, false), "前提：关掉护腿上的相位锚");
            ModuleCache.invalidate(owner);
            helper.assertTrue(ModuleTicker.pay(owner) == 0 && chestMru(owner) == 10_000, "关着的模块不扣电");
            helper.assertTrue(tickWithin(owner, 2, 0) == 0 && !anchored(ender), "关着的模块不锚");

            ArmorModules.setOn(legs, 0, true);
            owner.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            ModuleCache.invalidate(owner);
            ModuleTicker.pay(owner);
            helper.assertTrue(tickWithin(owner, 2, 0) == 0 && !anchored(ender), "没穿齐四件不锚");
        } finally {
            cleanup(owner);
        }
        helper.succeed();
    }
}
