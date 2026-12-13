package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.entity.DividerFieldEntity;
import com.flameforge.essentialcraft5.entity.HologramEntity;
import com.flameforge.essentialcraft5.entity.OrbitalStrikeEntity;
import com.flameforge.essentialcraft5.gun.GunParts;
import com.flameforge.essentialcraft5.gun.GunStats;
import com.flameforge.essentialcraft5.gun.GunType;
import com.flameforge.essentialcraft5.gun.LensEffects;
import com.flameforge.essentialcraft5.gun.RayHitGate;
import com.flameforge.essentialcraft5.gun.RayShot;
import com.flameforge.essentialcraft5.item.DividerGunItem;
import com.flameforge.essentialcraft5.item.EmberInlayItem;
import com.flameforge.essentialcraft5.item.OrbitalRemoteItem;
import com.flameforge.essentialcraft5.item.SpikyShieldItem;
import com.flameforge.essentialcraft5.item.bauble.SpecialBaubleItem;
import com.flameforge.essentialcraft5.item.ember.EmberKind;
import com.flameforge.essentialcraft5.item.ember.ForgedSwordData;
import com.flameforge.essentialcraft5.item.ember.InlayEvents;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import com.flameforge.essentialcraft5.registry.ECEffects;
import com.flameforge.essentialcraft5.registry.ECEmberForge;
import com.flameforge.essentialcraft5.registry.ECHoloWeapons;
import com.flameforge.essentialcraft5.registry.ECHologram;
import com.flameforge.essentialcraft5.registry.ECItems;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.data.VanillaStackData;
import com.flameforge.essentialcraft5.event.damage.DamageStages;
import com.flameforge.essentialcraft5.event.damage.ECLivingHurtEvent;
import net.neoforged.neoforge.event.entity.player.AnvilRepairEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.registries.BuiltInRegistries;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

// 二分枪那几条用 DividerGunItem.setTestBossOverride 把僵尸当首领：原版首领挂不上效果或探测不过去，拿它们测会空转通过。
// 配置一律用测试覆盖值，同一段同步代码里设、测、置回；凋灵在同一刻里删掉，它一 tick 就会放凋灵骷髅头打旁边的测试。
@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class WeaponMechanicsTests {

    private static final String EMPTY = "empty";
    private static final String EMPTY_LARGE = "empty_large";
    private static final int LONG_DELAY = 1000;
    private static final float EPS = 1.0E-3F;
    private static final RayShot.MatrixFxSink NO_FX = (target, intensity) -> {
    };

    private WeaponMechanicsTests() {
    }

    @GameTest(template = EMPTY)
    public static void lensChaosCorrodes(GameTestHelper helper) {
        ServerPlayer shooter = player(helper, "ec5-wm-lc", new Vec3(0.5D, 1D, 0.5D));
        Zombie zombie = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        Zombie plain = sturdyZombie(helper, new Vec3(1.5D, 1D, 3.5D));
        try {
            LensEffects.Config.setTestOverrides(60, 15, true);
            RayShot.Hit hit = RayShot.strike(shooter, zombie, lens("chaos"), NO_FX);
            RayShot.strike(shooter, plain, lens(null), NO_FX);
            helper.assertTrue(hit.damaged(), "这一下应打实");
            MobEffectInstance corrosion = zombie.getEffect(ECEffects.CORROSION);
            helper.assertTrue(corrosion != null && corrosion.getDuration() == 60, "混沌透镜应挂 60 刻腐蚀，实际 " + corrosion);
            helper.assertFalse(plain.hasEffect(ECEffects.CORROSION), "没装透镜的不该挂腐蚀");
        } finally {
            LensEffects.Config.setTestOverrides(null, null, null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void lensFrozenFreezes(GameTestHelper helper) {
        ServerPlayer shooter = player(helper, "ec5-wm-lf", new Vec3(0.5D, 1D, 0.5D));
        Zombie zombie = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        try {
            LensEffects.Config.setTestOverrides(60, 15, true);
            RayShot.strike(shooter, zombie, lens("frozen"), NO_FX);
            helper.assertTrue(zombie.getTicksFrozen() == 15, "一下应加 15 冰冻刻，实际 " + zombie.getTicksFrozen());
            int cap = zombie.getTicksRequiredToFreeze() + LensEffects.FREEZE_OVERFLOW;
            zombie.setTicksFrozen(cap - 5);
            zombie.invulnerableTime = 0;
            RayShot.strike(shooter, zombie, lens("frozen"), NO_FX);
            helper.assertTrue(zombie.getTicksFrozen() == cap, "冻得再深也只到 " + cap + "，实际 " + zombie.getTicksFrozen());
            helper.assertTrue(zombie.isFullyFrozen(), "冻满了应算冻僵");
        } finally {
            LensEffects.Config.setTestOverrides(null, null, null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void lensMagicDispels(GameTestHelper helper) {
        ServerPlayer shooter = player(helper, "ec5-wm-lm", new Vec3(0.5D, 1D, 0.5D));
        Zombie zombie = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        zombie.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 0));
        zombie.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 100, 0));
        try {
            LensEffects.Config.setTestOverrides(60, 15, true);
            RayShot.strike(shooter, zombie, lens("pure"), NO_FX);
            helper.assertFalse(zombie.hasEffect(MobEffects.MOVEMENT_SPEED), "剩余最长的迅捷应被剥掉");
            helper.assertTrue(zombie.hasEffect(MobEffects.DAMAGE_BOOST), "一下只剥一个，力量应还在");
            LensEffects.Config.setTestOverrides(60, 15, false);
            zombie.invulnerableTime = 0;
            RayShot.strike(shooter, zombie, lens("pure"), NO_FX);
            helper.assertTrue(zombie.hasEffect(MobEffects.DAMAGE_BOOST), "驱散关掉以后不剥");
        } finally {
            LensEffects.Config.setTestOverrides(null, null, null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void lensShadeDrains(GameTestHelper helper) {
        ServerPlayer shooter = player(helper, "ec5-wm-ls", new Vec3(0.5D, 1D, 0.5D));
        Zombie zombie = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        Zombie weak = sturdyZombie(helper, new Vec3(1.5D, 1D, 3.5D));
        try {
            LensEffects.Config.setTestOverrides(60, 15, true, 50D);
            shooter.setHealth(4F);
            RayShot.strike(shooter, zombie, lens(null), NO_FX);
            helper.assertTrue(shooter.getHealth() == 4F, "没装透镜不该回血，实际 " + shooter.getHealth());

            zombie.invulnerableTime = 0;
            float before = zombie.getHealth();
            RayShot.Hit hit = RayShot.strike(shooter, zombie, lens("shade"), NO_FX);
            float dealt = before - zombie.getHealth();
            helper.assertTrue(hit.damaged() && dealt > 0F, "这一下应打实");
            helper.assertTrue(Math.abs(shooter.getHealth() - (4F + dealt * 0.5F)) < EPS,
                    "应回 " + dealt + " × 50%，实际血量 " + shooter.getHealth());

            weak.setHealth(1F);
            float beforeKill = shooter.getHealth();
            RayShot.strike(shooter, weak, lens("shade"), NO_FX);
            helper.assertTrue(!weak.isAlive() && shooter.getHealth() > beforeKill, "打死目标的那一下也该回血");

            LensEffects.Config.setTestOverrides(60, 15, true, 0D);
            helper.assertFalse(LensEffects.active(LensEffects.SHADE), "吸取 0% 时暗影透镜应算没效果");
            float beforeOff = shooter.getHealth();
            zombie.invulnerableTime = 0;
            RayShot.strike(shooter, zombie, lens("shade"), NO_FX);
            helper.assertTrue(shooter.getHealth() == beforeOff, "吸取关掉不该回血");

            LensEffects.Config.setTestOverrides(60, 15, true, 50D);
            LensEffects.corrode(shooter, null, 100);
            float beforeCorroded = shooter.getHealth();
            zombie.invulnerableTime = 0;
            RayShot.strike(shooter, zombie, lens("shade"), NO_FX);
            helper.assertTrue(shooter.getHealth() == beforeCorroded, "射手挂着腐蚀回不了血，实际 " + shooter.getHealth());
        } finally {
            LensEffects.Config.setTestOverrides(null, null, null, null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void lensBlockedByAttackEvent(GameTestHelper helper) {
        ServerPlayer shooter = player(helper, "ec5-wm-la", new Vec3(0.5D, 1D, 0.5D));
        Zombie guarded = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        Zombie open = sturdyZombie(helper, new Vec3(1.5D, 1D, 3.5D));
        Runnable off = listen(EventPriority.NORMAL, LivingIncomingDamageEvent.class, event -> {
            if (event.getEntity() == guarded) {
                event.setCanceled(true);
            }
        });
        try {
            LensEffects.Config.setTestOverrides(60, 15, true);
            RayShot.strike(shooter, guarded, lens("chaos"), NO_FX);
            RayShot.strike(shooter, open, lens("chaos"), NO_FX);
        } finally {
            off.run();
            LensEffects.Config.setTestOverrides(null, null, null);
        }
        helper.assertTrue(full(guarded) && !guarded.hasEffect(ECEffects.CORROSION), "被拦下的不该掉血、不该挂腐蚀");
        helper.assertTrue(open.hasEffect(ECEffects.CORROSION), "没被拦的应挂腐蚀");
        helper.succeed();
    }

    // 混合端上 LivingHurtEvent 被取消后照样按 0 发 LivingDamageEvent，这里取消的同时手动发一个来模拟；这种不算打实
    @GameTest(template = EMPTY)
    public static void lensHybridCanceledHurt(GameTestHelper helper) {
        ServerPlayer shooter = player(helper, "ec5-wm-lh", new Vec3(0.5D, 1D, 0.5D));
        Zombie canceled = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        Zombie control = sturdyZombie(helper, new Vec3(1.5D, 1D, 3.5D));
        int[] fakeDamageEvents = {0};
        Runnable off = listen(EventPriority.NORMAL, ECLivingHurtEvent.class, event -> {
            if (event.getEntity() == canceled) {
                event.setCanceled(true);
                fakeDamageEvents[0]++;
                ECDamageTests.post(canceled, event.getSource(), 0F);
            }
        });
        try {
            RayHitGate.setHybridForTest(true);
            LensEffects.Config.setTestOverrides(60, 15, true);
            RayShot.strike(shooter, canceled, lens("chaos"), NO_FX);
            RayShot.strike(shooter, control, lens("chaos"), NO_FX);
        } finally {
            off.run();
            RayHitGate.setHybridForTest(null);
            LensEffects.Config.setTestOverrides(null, null, null);
        }
        helper.assertTrue(fakeDamageEvents[0] == 1, "模拟的 LivingDamageEvent(0) 应发过一次，实际 " + fakeDamageEvents[0]);
        helper.assertFalse(canceled.hasEffect(ECEffects.CORROSION), "LivingHurtEvent 被取消（混合端按 0 照发 LivingDamageEvent）时不该挂腐蚀");
        helper.assertTrue(control.hasEffect(ECEffects.CORROSION), "混合端上没人拦的应照常挂腐蚀");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void lensFreezeImmune(GameTestHelper helper) {
        ServerPlayer shooter = player(helper, "ec5-wm-li", new Vec3(0.5D, 1D, 0.5D));
        Stray stray = helper.spawnWithNoFreeWill(EntityType.STRAY, new Vec3(2.5D, 1D, 2.5D));
        Zombie booted = sturdyZombie(helper, new Vec3(1.5D, 1D, 3.5D));
        booted.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
        Zombie bare = sturdyZombie(helper, new Vec3(3.5D, 1D, 1.5D));
        try {
            LensEffects.Config.setTestOverrides(60, 15, true);
            RayShot.strike(shooter, stray, lens("frozen"), NO_FX);
            RayShot.strike(shooter, booted, lens("frozen"), NO_FX);
            RayShot.strike(shooter, bare, lens("frozen"), NO_FX);
        } finally {
            LensEffects.Config.setTestOverrides(null, null, null);
        }
        helper.assertTrue(stray.getTicksFrozen() == 0, "流浪者冻不上，实际 " + stray.getTicksFrozen());
        helper.assertTrue(booted.getTicksFrozen() == 0, "穿皮革靴子的冻不上，实际 " + booted.getTicksFrozen());
        helper.assertTrue(bare.getTicksFrozen() == 15, "光脚的应冻上 15 刻，实际 " + bare.getTicksFrozen());
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void lensDispelOrder(GameTestHelper helper) {
        ServerPlayer shooter = player(helper, "ec5-wm-lo", new Vec3(0.5D, 1D, 0.5D));
        Zombie zombie = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        zombie.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 100, 0));
        zombie.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, MobEffectInstance.INFINITE_DURATION, 0));
        zombie.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 0));
        zombie.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 2000, 0));
        try {
            LensEffects.Config.setTestOverrides(60, 15, true);
            RayShot.strike(shooter, zombie, lens("pure"), NO_FX);
            helper.assertTrue(!zombie.hasEffect(MobEffects.FIRE_RESISTANCE) && zombie.hasEffect(MobEffects.MOVEMENT_SPEED)
                    && zombie.hasEffect(MobEffects.DAMAGE_BOOST), "第一下应剥无限时长的抗火");
            zombie.invulnerableTime = 0;
            RayShot.strike(shooter, zombie, lens("pure"), NO_FX);
            helper.assertTrue(!zombie.hasEffect(MobEffects.MOVEMENT_SPEED) && zombie.hasEffect(MobEffects.DAMAGE_BOOST), "第二下应剥剩余最长的迅捷");
            zombie.invulnerableTime = 0;
            RayShot.strike(shooter, zombie, lens("pure"), NO_FX);
            helper.assertFalse(zombie.hasEffect(MobEffects.DAMAGE_BOOST), "第三下剥力量");
            zombie.invulnerableTime = 0;
            RayShot.strike(shooter, zombie, lens("pure"), NO_FX);
            helper.assertTrue(zombie.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "有害的缓慢一直不碰");
        } finally {
            LensEffects.Config.setTestOverrides(null, null, null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void lensCorrosionBlocksHeal(GameTestHelper helper) {
        ServerPlayer shooter = player(helper, "ec5-wm-lr", new Vec3(0.5D, 1D, 0.5D));
        Zombie corroded = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        Zombie control = sturdyZombie(helper, new Vec3(1.5D, 1D, 3.5D));
        try {
            LensEffects.Config.setTestOverrides(60, 15, true);
            RayShot.strike(shooter, corroded, lens("chaos"), NO_FX);
            RayShot.strike(shooter, control, lens(null), NO_FX);
        } finally {
            LensEffects.Config.setTestOverrides(null, null, null);
        }
        float corrodedBefore = corroded.getHealth();
        float controlBefore = control.getHealth();
        helper.assertTrue(corrodedBefore < corroded.getMaxHealth() && controlBefore < control.getMaxHealth(), "两只都应先掉了血");
        corroded.heal(10F);
        control.heal(10F);
        helper.assertTrue(corroded.getHealth() == corrodedBefore, "腐蚀期间不该回血，实际 " + corrodedBefore + " → " + corroded.getHealth());
        helper.assertTrue(Math.abs(control.getHealth() - (controlBefore + 10F)) < EPS, "没腐蚀的应回 10，实际 " + controlBefore + " → " + control.getHealth());
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void inlayRecipes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<EmberInlayItem.Pair> pairs = EmberInlayItem.craftablePairs();
        helper.assertTrue(pairs.size() == 14, "应有 14 对能做，实际 " + pairs.size());
        long count = level.getRecipeManager().getRecipeIds()
                .filter(id -> id.getNamespace().equals(EssentialCraft5.MODID) && id.getPath().startsWith("ember_inlay/")).count();
        helper.assertTrue(count == 14, "ember_inlay/ 下应有 14 条配方，实际 " + count);
        ItemStack paleGem = new ItemStack(BuiltInRegistries.ITEM.get(EssentialCraft5.id("pale_gem")));
        ItemStack alloy = new ItemStack(BuiltInRegistries.ITEM.get(EssentialCraft5.id("combined_magical_alloys")));
        for (EmberInlayItem.Pair pair : pairs) {
            ResourceLocation id = recipeId(pair);
            Optional<? extends Recipe<?>> recipe = level.getRecipeManager().byKey(id).map(RecipeHolder::value);
            helper.assertTrue(recipe.isPresent() && recipe.get().getType() == RecipeType.CRAFTING, "缺工作台配方 " + id);
            ItemStack result = recipe.get().getResultItem(level.registryAccess());
            helper.assertTrue(result.is(ECEmberForge.EMBER_INLAY.get()) && result.getCount() == 1, id + " 的产物应是 1 片余烬嵌片");
            helper.assertTrue(EmberInlayItem.embers(result).equals(Optional.of(pair)), id + " 的产物应记着 " + pair + "，实际 " + StackData.peek(result));
            NonNullList<Ingredient> ingredients = recipe.get().getIngredients();
            helper.assertTrue(ingredients.size() == 4, id + " 应有 4 个原料");
            for (ItemStack needed : List.of(new ItemStack(pair.first().item()), new ItemStack(pair.second().item()), paleGem, alloy)) {
                helper.assertTrue(ingredients.stream().anyMatch(ingredient -> ingredient.test(needed)), id + " 缺原料 " + needed);
            }
        }
        helper.assertTrue(pairs.contains(EmberInlayItem.Pair.of(EmberKind.DIVINE, EmberKind.MAGICAL))
                && pairs.contains(EmberInlayItem.Pair.of(EmberKind.DIVINE, EmberKind.FLAME)), "神圣 + 魔力 / 燃烧两对应能做");
        helper.assertFalse(pairs.contains(EmberInlayItem.Pair.of(EmberKind.CHAOS, EmberKind.COMMON)), "混沌 + 阴燃（伤害 + 反噬）不该能做");
        helper.assertFalse(pairs.contains(EmberInlayItem.Pair.of(EmberKind.ACIDIC, EmberKind.CHAOS)), "只加伤害的不该能做");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void inlayAnvilWeapons(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ec5-wm-ia", new Vec3(0.5D, 1D, 0.5D));
        EmberInlayItem.Pair pair = EmberInlayItem.Pair.of(EmberKind.COMMON, EmberKind.CORRUPTED);
        ItemStack inlay = inlay(pair);
        try {
            EmberInlayItem.Config.setTestOverrides(true, 50, 10);
            for (ItemStack weapon : List.of(new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_AXE), new ItemStack(Items.BOW))) {
                AnvilUpdateEvent event = anvil(weapon, inlay, null, player);
                ItemStack out = event.getOutput();
                helper.assertTrue(out.is(weapon.getItem()) && EmberInlayItem.inlayOf(out).equals(Optional.of(pair)),
                        weapon.getItem() + " 应给出嵌好的拷贝，实际 " + out + " " + StackData.peek(out));
                helper.assertTrue(event.getCost() == 10 && event.getMaterialCost() == 1, weapon.getItem() + " 应花 10 级、1 片，实际 "
                        + event.getCost() + " / " + event.getMaterialCost());
                helper.assertTrue(EmberInlayItem.inlayOf(weapon).isEmpty(), "原来那件不该被改");
            }
            // 手册「哪些武器能嵌」照 #forge:tools 写：锹、锄、盾牌、钓鱼竿也在里面
            for (ItemStack tool : List.of(new ItemStack(Items.IRON_SHOVEL), new ItemStack(Items.IRON_HOE), new ItemStack(Items.SHIELD),
                    new ItemStack(Items.FISHING_ROD))) {
                helper.assertTrue(EmberInlayItem.isInlayable(tool) && !anvil(tool, inlay, null, player).getOutput().isEmpty(),
                        tool.getItem() + " 应能嵌（#forge:tools）");
            }
            ItemStack renamed = anvil(new ItemStack(Items.IRON_SWORD), inlay, "ec5", player).getOutput();
            helper.assertTrue(VanillaStackData.hasCustomName(renamed) && renamed.getHoverName().getString().equals("ec5"), "改名照原版一起生效");

            ItemStack sword = new ItemStack(Items.IRON_SWORD);
            ItemStack out = anvil(sword, inlay, null, player).getOutput();
            NeoForge.EVENT_BUS.post(new AnvilRepairEvent(player, sword, inlay, out));
            AdvancementHolder step = player.server.getAdvancements().get(ECEmberForge.ADVANCEMENT_EMBER_INLAY);
            helper.assertTrue(step != null && player.getAdvancements().getOrStartProgress(step).isDone(), "取走嵌好的武器应发 guide/void_machines/ember_inlay");
        } finally {
            EmberInlayItem.Config.setTestOverrides(null, null, null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void inlayAnvilRejectsNonWeapons(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ec5-wm-in", new Vec3(0.5D, 1D, 0.5D));
        ItemStack inlay = inlay(EmberInlayItem.Pair.of(EmberKind.COMMON, EmberKind.CORRUPTED));
        try {
            EmberInlayItem.Config.setTestOverrides(true, 50, 10);
            helper.assertTrue(anvil(new ItemStack(Items.DIAMOND), inlay, null, player).getOutput().isEmpty(), "钻石不是武器，不该给");
            helper.assertTrue(anvil(new ItemStack(Items.IRON_SWORD, 2), inlay, null, player).getOutput().isEmpty(), "叠着的不该给（会整叠吃掉）");
            helper.assertTrue(anvil(new ItemStack(Items.IRON_SWORD), new ItemStack(ECEmberForge.EMBER_INLAY.get()), null, player).getOutput().isEmpty(),
                    "空白嵌片不该给");
            EmberInlayItem.Config.setTestOverrides(false, 50, 10);
            helper.assertTrue(anvil(new ItemStack(Items.IRON_SWORD), inlay, null, player).getOutput().isEmpty(), "功能关着不该给");
        } finally {
            EmberInlayItem.Config.setTestOverrides(null, null, null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void inlayAnvilRejectsForgedSword(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ec5-wm-if", new Vec3(0.5D, 1D, 0.5D));
        ItemStack inlay = inlay(EmberInlayItem.Pair.of(EmberKind.DIVINE, EmberKind.MAGICAL));
        ResourceLocation fire = ForgedSwordData.Element.FIRE.focus();
        ForgedSwordData data = new ForgedSwordData(List.of(EmberKind.ACIDIC.id(), EmberKind.CHAOS.id(), EmberKind.ACIDIC.id(), EmberKind.CHAOS.id()),
                List.of(fire, fire, fire, fire), ForgedSwordData.Element.FIRE, ForgedSwordData.Element.FIRE);
        try {
            EmberInlayItem.Config.setTestOverrides(true, 50, 10);
            helper.assertTrue(anvil(ECEmberForge.FORGED_ELEMENTAL_SWORD.get().forged(data), inlay, null, player).getOutput().isEmpty(), "锻好的余烬元素剑不该给");
            helper.assertTrue(anvil(new ItemStack(ECEmberForge.FORGED_ELEMENTAL_SWORD.get()), inlay, null, player).getOutput().isEmpty(), "没锻的余烬元素剑也不该给");
            helper.assertFalse(EmberInlayItem.isInlayable(new ItemStack(ECEmberForge.FORGED_ELEMENTAL_SWORD.get())), "余烬元素剑不算能嵌");
        } finally {
            EmberInlayItem.Config.setTestOverrides(null, null, null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void inlayAnvilRejectsBlacklist(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ec5-wm-ib", new Vec3(0.5D, 1D, 0.5D));
        ItemStack inlay = inlay(EmberInlayItem.Pair.of(EmberKind.ACIDIC, EmberKind.CORRUPTED));
        helper.assertTrue(BuiltInRegistries.ITEM.getTag(EmberInlayItem.INLAY_BLACKLIST).isPresent()
                && BuiltInRegistries.ITEM.getTag(EmberInlayItem.INLAYABLE).isPresent(), "inlay_blacklist / inlayable 两个标签应已登记");
        try {
            EmberInlayItem.Config.setTestOverrides(true, 50, 10);
            EmberInlayItem.setTestBlacklist(stack -> stack.is(Items.IRON_SWORD));
            helper.assertTrue(anvil(new ItemStack(Items.IRON_SWORD), inlay, null, player).getOutput().isEmpty(), "黑名单里的不该给");
            helper.assertFalse(anvil(new ItemStack(Items.GOLDEN_SWORD), inlay, null, player).getOutput().isEmpty(), "不在黑名单里的照给");
        } finally {
            EmberInlayItem.setTestBlacklist(null);
            EmberInlayItem.Config.setTestOverrides(null, null, null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void inlayTriggersOnHit(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ec5-wm-it", new Vec3(0.5D, 1D, 0.5D));
        ItemStack sword = inlaid(Items.IRON_SWORD, EmberKind.COMMON, EmberKind.CORRUPTED);
        ItemStack storage = storage(1000);
        player.getInventory().setItem(9, storage);
        Zombie zombie = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        Zombie control = sturdyZombie(helper, new Vec3(1.5D, 1D, 3.5D));
        try {
            EmberInlayItem.Config.setTestOverrides(true, 50, 10);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            control.hurt(player.damageSources().playerAttack(player), 2F);
            float controlLoss = control.getMaxHealth() - control.getHealth();
            helper.assertTrue(InlayEvents.pendingCount() == 0 && controlLoss > 0F, "没嵌刻的剑打一下：掉血、不记");
            player.setItemInHand(InteractionHand.MAIN_HAND, sword);
            float before = zombie.getHealth();
            boolean hurt = zombie.hurt(player.damageSources().playerAttack(player), 2F);
            helper.assertTrue(hurt && InlayEvents.pendingCount() >= 1, "这一下应打实、记下待结算");
            helper.assertFalse(zombie.hasEffect(MobEffects.WEAKNESS), "刻末结算之前还没有效果");
            InlayEvents.flush();
            helper.assertTrue(zombie.hasEffect(MobEffects.WEAKNESS), "结算后僵尸应虚弱");
            helper.assertTrue(mru(storage) == 950, "身上的储存应扣 50，剩 " + mru(storage));
            helper.assertTrue(Math.abs(before - zombie.getHealth() - controlLoss) < EPS,
                    "只给效果、不加伤害：应和对照一样掉 " + controlLoss + "，实际 " + (before - zombie.getHealth()));
            helper.assertFalse(control.hasEffect(MobEffects.WEAKNESS), "对照不该虚弱");
        } finally {
            EmberInlayItem.Config.setTestOverrides(null, null, null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void inlayNeedsMru(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ec5-wm-im", new Vec3(0.5D, 1D, 0.5D));
        player.setItemInHand(InteractionHand.MAIN_HAND, inlaid(Items.IRON_SWORD, EmberKind.COMMON, EmberKind.CORRUPTED));
        Zombie zombie = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        try {
            EmberInlayItem.Config.setTestOverrides(true, 50, 10);
            zombie.hurt(player.damageSources().playerAttack(player), 2F);
            InlayEvents.flush();
            helper.assertFalse(zombie.hasEffect(MobEffects.WEAKNESS), "扣不起 MRU 不该触发");
        } finally {
            EmberInlayItem.Config.setTestOverrides(null, null, null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void inlayBlockedHits(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ec5-wm-ix", new Vec3(0.5D, 1D, 0.5D));
        player.setItemInHand(InteractionHand.MAIN_HAND, inlaid(Items.IRON_SWORD, EmberKind.COMMON, EmberKind.CORRUPTED));
        ItemStack storage = storage(1000);
        player.getInventory().setItem(9, storage);
        Zombie guarded = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        Zombie late = sturdyZombie(helper, new Vec3(1.5D, 1D, 3.5D));
        Runnable offAttack = listen(EventPriority.NORMAL, LivingIncomingDamageEvent.class, event -> {
            if (event.getEntity() == guarded) {
                event.setCanceled(true);
            }
        });
        Runnable offDamage = listen(EventPriority.LOWEST, LivingDamageEvent.Pre.class, event -> {
            if (event.getEntity() == late) {
                DamageStages.setAfterAbsorption(event, 0F);
            }
        });
        int pendingAfterGuarded;
        int pendingAfterLate;
        try {
            EmberInlayItem.Config.setTestOverrides(true, 50, 10);
            InlayEvents.flush();
            guarded.hurt(player.damageSources().playerAttack(player), 2F);
            pendingAfterGuarded = InlayEvents.pendingCount();
            late.hurt(player.damageSources().playerAttack(player), 2F);
            pendingAfterLate = InlayEvents.pendingCount();
            InlayEvents.flush();
        } finally {
            offAttack.run();
            offDamage.run();
            EmberInlayItem.Config.setTestOverrides(null, null, null);
        }
        helper.assertTrue(pendingAfterGuarded == 0, "攻击被拦下不该记，实际 " + pendingAfterGuarded);
        helper.assertTrue(pendingAfterLate == 0, "伤害阶段被改成 0 的不该记，实际 " + pendingAfterLate);
        helper.assertFalse(guarded.hasEffect(MobEffects.WEAKNESS) || late.hasEffect(MobEffects.WEAKNESS), "两只都不该虚弱");
        helper.assertTrue(mru(storage) == 1000, "两下都不该扣 MRU，剩 " + mru(storage));
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void inlayReplaces(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ec5-wm-ir", new Vec3(0.5D, 1D, 0.5D));
        EmberInlayItem.Pair first = EmberInlayItem.Pair.of(EmberKind.COMMON, EmberKind.CORRUPTED);
        EmberInlayItem.Pair second = EmberInlayItem.Pair.of(EmberKind.DIVINE, EmberKind.FLAME);
        ItemStack sword = inlaid(Items.IRON_SWORD, EmberKind.COMMON, EmberKind.CORRUPTED);
        try {
            EmberInlayItem.Config.setTestOverrides(true, 50, 10);
            ItemStack out = anvil(sword, inlay(second), null, player).getOutput();
            helper.assertTrue(EmberInlayItem.inlayOf(out).equals(Optional.of(second)), "应换成神圣 + 燃烧，实际 " + StackData.peek(out));
            helper.assertTrue(anvil(sword, inlay(first), null, player).getOutput().isEmpty(), "嵌着同一对不该给");
        } finally {
            EmberInlayItem.Config.setTestOverrides(null, null, null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void inlayBowArrows(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ec5-wm-iw", new Vec3(0.5D, 1D, 0.5D));
        ItemStack storage = storage(1000);
        player.getInventory().setItem(9, storage);
        Zombie hit = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        Zombie other = sturdyZombie(helper, new Vec3(1.5D, 1D, 3.5D));
        Arrow arrow = new Arrow(helper.getLevel(), player, new ItemStack(Items.ARROW), null);
        try {
            EmberInlayItem.Config.setTestOverrides(true, 50, 10);
            player.setItemInHand(InteractionHand.MAIN_HAND, inlaid(Items.BOW, EmberKind.COMMON, EmberKind.CORRUPTED));
            hit.hurt(player.damageSources().arrow(arrow, player), 2F);
            InlayEvents.flush();
            player.setItemInHand(InteractionHand.MAIN_HAND, inlaid(Items.IRON_SWORD, EmberKind.COMMON, EmberKind.CORRUPTED));
            other.hurt(player.damageSources().arrow(arrow, player), 2F);
            InlayEvents.flush();
        } finally {
            arrow.discard();
            EmberInlayItem.Config.setTestOverrides(null, null, null);
        }
        helper.assertTrue(hit.hasEffect(MobEffects.WEAKNESS), "嵌刻的弓射出的箭打实应触发");
        helper.assertFalse(other.hasEffect(MobEffects.WEAKNESS), "主手不是弓弩时箭打中不算");
        helper.assertTrue(mru(storage) == 950, "只扣一次 50，剩 " + mru(storage));
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE)
    public static void inlayIgnoresNuChain(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ec5-wm-nu", new Vec3(5.5D, 1D, 5.5D));
        wearBauble(player, ECBaubles.NU_AMULET.get());
        ItemStack storage = storage(1000);
        player.getInventory().setItem(9, storage);
        player.setItemInHand(InteractionHand.MAIN_HAND, inlaid(Items.IRON_SWORD, EmberKind.COMMON, EmberKind.CORRUPTED));
        Zombie victim = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(6.5D, 1D, 5.5D));
        victim.setHealth(1F);
        Zombie left = sturdyZombie(helper, new Vec3(3.5D, 1D, 5.5D));
        Zombie right = sturdyZombie(helper, new Vec3(5.5D, 1D, 7.5D));
        int pending;
        int fired;
        try {
            EmberInlayItem.Config.setTestOverrides(true, 50, 10);
            InlayEvents.flush();
            victim.hurt(player.damageSources().playerAttack(player), 2F);
            pending = InlayEvents.pendingCount();
            fired = InlayEvents.flush();
        } finally {
            EmberInlayItem.Config.setTestOverrides(null, null, null);
        }
        helper.assertFalse(victim.isAlive(), "前提：这一下应打死它");
        helper.assertTrue(left.getHealth() < 200F && right.getHealth() < 200F,
                "前提：ν 的连锁应打到旁边两只，实际 " + left.getHealth() + " / " + right.getHealth());
        helper.assertTrue(pending == 1 && fired == 1, "只该记、只该结算打死的那一下，实际记 " + pending + "、结算 " + fired);
        helper.assertTrue(mru(storage) == 950, "只扣一次 50，剩 " + mru(storage));
        helper.assertFalse(left.hasEffect(MobEffects.WEAKNESS) || right.hasEffect(MobEffects.WEAKNESS), "连锁打到的不该虚弱");
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE)
    public static void inlayIgnoresSpikyShield(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ec5-wm-ip", new Vec3(5.5D, 1D, 5.5D));
        ItemStack storage = storage(1000);
        player.getInventory().setItem(9, storage);
        player.setItemInHand(InteractionHand.MAIN_HAND, inlaid(Items.IRON_SWORD, EmberKind.COMMON, EmberKind.CORRUPTED));
        Zombie first = sturdyZombie(helper, new Vec3(3.5D, 1D, 5.5D));
        Zombie second = sturdyZombie(helper, new Vec3(7.5D, 1D, 5.5D));
        int hit;
        int pendingAfterSpike;
        int mruAfterSpike;
        boolean weakAfterSpike;
        try {
            EmberInlayItem.Config.setTestOverrides(true, 50, 10);
            InlayEvents.flush();
            hit = SpikyShieldItem.spike(helper.getLevel(), player);
            pendingAfterSpike = InlayEvents.pendingCount();
            InlayEvents.flush();
            mruAfterSpike = mru(storage);
            weakAfterSpike = first.hasEffect(MobEffects.WEAKNESS) || second.hasEffect(MobEffects.WEAKNESS);

            first.invulnerableTime = 0;
            first.hurt(player.damageSources().playerAttack(player), 2F);
            InlayEvents.flush();
        } finally {
            EmberInlayItem.Config.setTestOverrides(null, null, null);
        }
        helper.assertTrue(hit >= 2 && first.getHealth() < 200F && second.getHealth() < 200F, "前提：尖刺应打中两只，实际 " + hit);
        helper.assertTrue(pendingAfterSpike == 0, "尖刺圆盾的伤害不该记，实际 " + pendingAfterSpike);
        helper.assertTrue(mruAfterSpike == 1000 && !weakAfterSpike, "尖刺圆盾的伤害不该扣 MRU、不该触发，剩 " + mruAfterSpike);
        helper.assertTrue(first.hasEffect(MobEffects.WEAKNESS) && mru(storage) == 950, "对照：剑直接打照常触发、扣 50，剩 " + mru(storage));
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void inlayOncePerTargetPerTick(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ec5-wm-io", new Vec3(0.5D, 1D, 0.5D));
        ItemStack storage = storage(1000);
        player.getInventory().setItem(9, storage);
        player.setItemInHand(InteractionHand.MAIN_HAND, inlaid(Items.IRON_SWORD, EmberKind.COMMON, EmberKind.CORRUPTED));
        Zombie twice = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        Zombie retry = sturdyZombie(helper, new Vec3(1.5D, 1D, 3.5D));
        DamageSource blocked = player.damageSources().playerAttack(player);
        Runnable off = listen(EventPriority.LOWEST, LivingDamageEvent.Pre.class, event -> {
            if (event.getSource() == blocked) {
                DamageStages.setAfterAbsorption(event, 0F);
            }
        });
        int pending;
        int fired;
        try {
            EmberInlayItem.Config.setTestOverrides(true, 50, 10);
            InlayEvents.flush();
            twice.hurt(player.damageSources().playerAttack(player), 2F);
            twice.invulnerableTime = 0;
            twice.hurt(player.damageSources().playerAttack(player), 2F);
            retry.hurt(blocked, 2F);
            retry.invulnerableTime = 0;
            retry.hurt(player.damageSources().playerAttack(player), 2F);
            pending = InlayEvents.pendingCount();
            fired = InlayEvents.flush();
        } finally {
            off.run();
            EmberInlayItem.Config.setTestOverrides(null, null, null);
        }
        helper.assertTrue(pending == 3, "打实的三下都该先记下，实际 " + pending);
        helper.assertTrue(fired == 2, "每只只该结算一次，实际 " + fired);
        helper.assertTrue(mru(storage) == 900, "两只各扣一次 50，剩 " + mru(storage));
        helper.assertTrue(twice.hasEffect(MobEffects.WEAKNESS) && retry.hasEffect(MobEffects.WEAKNESS), "两只都该虚弱（第二只靠第二下顶上）");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void inlayAbsorbedHitCounts(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ec5-wm-ib", new Vec3(0.5D, 1D, 0.5D));
        ItemStack storage = storage(1000);
        player.getInventory().setItem(9, storage);
        player.setItemInHand(InteractionHand.MAIN_HAND, inlaid(Items.IRON_SWORD, EmberKind.COMMON, EmberKind.CORRUPTED));
        Zombie zombie = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        ECDamageTests.allowAbsorption(zombie, 20F);
        float[] damage = {-1F};
        Runnable off = listen(EventPriority.LOWEST, LivingDamageEvent.Pre.class, event -> {
            if (event.getEntity() == zombie) {
                damage[0] = DamageStages.afterAbsorption(event);
            }
        });
        int pending;
        int fired;
        try {
            EmberInlayItem.Config.setTestOverrides(true, 50, 10);
            InlayEvents.flush();
            zombie.hurt(player.damageSources().playerAttack(player), 2F);
            pending = InlayEvents.pendingCount();
            fired = InlayEvents.flush();
        } finally {
            off.run();
            EmberInlayItem.Config.setTestOverrides(null, null, null);
        }
        helper.assertTrue(damage[0] == 0F, "前提：伤害阶段扣完吸收应是 0（被伤害吸收吃掉），实际 " + damage[0]);
        helper.assertTrue(zombie.getHealth() == 200F && zombie.getAbsorptionAmount() < 20F,
                "前提：生命不掉、伤害吸收少了，实际生命 " + zombie.getHealth() + "、吸收 " + zombie.getAbsorptionAmount());
        helper.assertTrue(pending == 1 && fired == 1, "被伤害吸收吃掉的一下应记下、结算，实际记 " + pending + "、结算 " + fired);
        helper.assertTrue(zombie.hasEffect(MobEffects.WEAKNESS) && mru(storage) == 950, "应虚弱、扣 50，剩 " + mru(storage));
        helper.succeed();
    }

    // 混合端事后照发的 LivingDamageEvent(0) 不能当成被伤害吸收吃掉
    @GameTest(template = EMPTY)
    public static void inlayCanceledHurtNotAbsorbed(GameTestHelper helper) {
        ServerPlayer player = player(helper, "ec5-wm-ic", new Vec3(0.5D, 1D, 0.5D));
        ItemStack storage = storage(1000);
        player.getInventory().setItem(9, storage);
        player.setItemInHand(InteractionHand.MAIN_HAND, inlaid(Items.IRON_SWORD, EmberKind.COMMON, EmberKind.CORRUPTED));
        Zombie zombie = sturdyZombie(helper, new Vec3(2.5D, 1D, 2.5D));
        ECDamageTests.allowAbsorption(zombie, 20F);
        DamageSource source = player.damageSources().playerAttack(player);
        Runnable off = listen(EventPriority.LOWEST, ECLivingHurtEvent.class, event -> {
            if (event.getSource() == source) {
                event.setCanceled(true);
            }
        });
        int pending;
        try {
            EmberInlayItem.Config.setTestOverrides(true, 50, 10);
            InlayEvents.flush();
            zombie.hurt(source, 2F);
            ECDamageTests.post(zombie, source, 0F);
            pending = InlayEvents.pendingCount();
            InlayEvents.flush();
        } finally {
            off.run();
            EmberInlayItem.Config.setTestOverrides(null, null, null);
        }
        helper.assertTrue(zombie.getAbsorptionAmount() == 20F, "前提：取消以后伤害吸收不该少，实际 " + zombie.getAbsorptionAmount());
        helper.assertTrue(pending == 0, "LivingHurtEvent 被取消的一下不该记，实际 " + pending);
        helper.assertFalse(zombie.hasEffect(MobEffects.WEAKNESS), "不该虚弱");
        helper.assertTrue(mru(storage) == 1000, "不该扣 MRU，剩 " + mru(storage));
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE)
    public static void dividerBossModeBisects(GameTestHelper helper) {
        ServerPlayer shooter = player(helper, "ec5-wm-db", new Vec3(1.5D, 1D, 1.5D));
        Zombie boss = sturdyZombie(helper, new Vec3(5.5D, 1D, 5.5D));
        try {
            DividerGunItem.setTestBossOverride(type -> type == EntityType.ZOMBIE);
            ECHoloWeapons.Config.setTestOverrides(withBossMode(0));
            helper.assertFalse(DividerGunItem.isBossModeTarget(boss) || DividerGunItem.isTarget(boss), "时长 0：当成首领的僵尸哪种目标都不是");
            gunField(helper, shooter).detonate();
            helper.assertTrue(full(boss) && !boss.hasEffect(ECEffects.BISECTED), "时长 0：首领不受影响");

            ECHoloWeapons.Config.setTestOverrides(withBossMode(200));
            helper.assertTrue(DividerGunItem.isBossModeTarget(boss) && !DividerGunItem.isTarget(boss), "默认：首领走首领模式、不算减半目标");
            gunField(helper, shooter).detonate();
            MobEffectInstance bisected = boss.getEffect(ECEffects.BISECTED);
            helper.assertTrue(bisected != null && bisected.getDuration() == 200, "应挂 200 刻二分，实际 " + bisected);
            helper.assertTrue(full(boss), "生命不减半，实际 " + boss.getHealth());
            helper.assertFalse(boss.hasEffect(MobEffects.WEAKNESS) || boss.hasEffect(MobEffects.BLINDNESS), "首领模式不挂减半那几种效果");
        } finally {
            ECHoloWeapons.Config.setTestOverrides(null);
            DividerGunItem.setTestBossOverride(null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE)
    public static void dividerBisectedHalvesDamage(GameTestHelper helper) {
        ServerPlayer shooter = player(helper, "ec5-wm-dh", new Vec3(1.5D, 1D, 1.5D));
        ServerPlayer before = player(helper, "ec5-wm-dh1", new Vec3(2.5D, 1D, 1.5D));
        ServerPlayer after = player(helper, "ec5-wm-dh2", new Vec3(3.5D, 1D, 1.5D));
        Zombie boss = sturdyZombie(helper, new Vec3(5.5D, 1D, 5.5D));
        float plainLoss;
        float halvedLoss;
        try {
            DividerGunItem.setTestBossOverride(type -> type == EntityType.ZOMBIE);
            ECHoloWeapons.Config.setTestOverrides(withBossMode(200));
            before.hurt(before.damageSources().mobAttack(boss), 8F);
            plainLoss = before.getMaxHealth() - before.getHealth();
            gunField(helper, shooter).detonate();
            helper.assertTrue(boss.hasEffect(ECEffects.BISECTED), "首领应先挂上二分");
            after.hurt(after.damageSources().mobAttack(boss), 8F);
            halvedLoss = after.getMaxHealth() - after.getHealth();
        } finally {
            ECHoloWeapons.Config.setTestOverrides(null);
            DividerGunItem.setTestBossOverride(null);
        }
        helper.assertTrue(plainLoss > 0F, "对照那一下应掉血（难度不是和平），实际 " + plainLoss);
        helper.assertTrue(Math.abs(halvedLoss - plainLoss / 2F) < EPS, "带二分时伤害应减半：" + plainLoss + " → " + halvedLoss);
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE)
    public static void dividerBossModeProbeDenied(GameTestHelper helper) {
        ServerPlayer shooter = player(helper, "ec5-wm-dp", new Vec3(1.5D, 1D, 1.5D));
        Zombie boss = sturdyZombie(helper, new Vec3(5.5D, 1D, 5.5D));
        Runnable off = listen(EventPriority.NORMAL, LivingIncomingDamageEvent.class, event -> {
            if (event.getEntity() == boss) {
                event.setCanceled(true);
            }
        });
        try {
            DividerGunItem.setTestBossOverride(type -> type == EntityType.ZOMBIE);
            ECHoloWeapons.Config.setTestOverrides(withBossMode(200));
            helper.assertTrue(DividerGunItem.isBossModeTarget(boss), "前提：僵尸被当成首领模式的对象");
            gunField(helper, shooter).detonate();
            helper.assertFalse(boss.hasEffect(ECEffects.BISECTED), "探测被拦下时不该挂二分");
        } finally {
            off.run();
            ECHoloWeapons.Config.setTestOverrides(null);
            DividerGunItem.setTestBossOverride(null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE)
    public static void dividerBossModeWitherImmune(GameTestHelper helper) {
        ServerPlayer shooter = player(helper, "ec5-wm-dw", new Vec3(1.5D, 1D, 1.5D));
        WitherBoss wither = helper.spawnWithNoFreeWill(EntityType.WITHER, new Vec3(5.5D, 1D, 5.5D));
        int[] probed = new int[1];
        Runnable off = listen(EventPriority.LOWEST, ECLivingHurtEvent.class, event -> {
            if (event.getEntity() == wither) {
                probed[0]++;
            }
        });
        try {
            ECHoloWeapons.Config.setTestOverrides(withBossMode(200));
            helper.assertTrue(DividerGunItem.isBossModeTarget(wither) && !DividerGunItem.isTarget(wither), "前提：凋灵是首领模式的对象");
            gunField(helper, shooter).detonate();
            helper.assertTrue(probed[0] == 1, "前提：探测应放行（LivingHurtEvent 到了一次），实际 " + probed[0]);
            helper.assertFalse(wither.hasEffect(ECEffects.BISECTED), "凋灵对状态效果免疫，不该挂上二分");
            helper.assertTrue(full(wither) && wither.getActiveEffects().isEmpty(), "凋灵不该受影响，生命 " + wither.getHealth() + "、效果 " + wither.getActiveEffects());
        } finally {
            off.run();
            ECHoloWeapons.Config.setTestOverrides(null);
            wither.discard();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE)
    public static void dividerHologramImmune(GameTestHelper helper) {
        ServerPlayer shooter = player(helper, "ec5-wm-dg", new Vec3(1.5D, 1D, 1.5D));
        HologramEntity hologram = ECHologram.HOLOGRAM.get().create(helper.getLevel());
        if (hologram == null) {
            throw new IllegalStateException("全息投影没造出来");
        }
        Vec3 center = helper.absoluteVec(new Vec3(5.5D, 1D, 5.5D));
        hologram.moveTo(center.x, center.y, center.z, 0F, 0F);
        try {
            ECHoloWeapons.Config.setTestOverrides(withBossMode(200));
            helper.assertTrue(hologram.getType().is(ECHoloWeapons.DIVIDER_IMMUNE), "全息投影应在 divider_immune 里");
            helper.assertFalse(DividerGunItem.isBossModeTarget(hologram) || DividerGunItem.isTarget(hologram), "全息投影不是任何一种目标");
            float health = hologram.getHealth();
            gunField(helper, shooter).detonate(List.of(hologram));
            helper.assertTrue(hologram.getHealth() == health && hologram.getActiveEffects().isEmpty(), "全息投影不该受影响");
        } finally {
            ECHoloWeapons.Config.setTestOverrides(null);
            hologram.discard();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE, timeoutTicks = 100)
    public static void orbitalLockFollows(GameTestHelper helper) {
        ServerPlayer user = player(helper, "ec5-wm-of", new Vec3(0.5D, 1D, 0.5D));
        Zombie zombie = sturdyZombie(helper, new Vec3(3.5D, 1D, 3.5D));
        zombie.setNoAi(true);
        OrbitalStrikeEntity strike = OrbitalStrikeEntity.spawn(helper.getLevel(), zombie.position(), 0F, 0F, 40, user, living -> false, zombie);
        if (strike == null) {
            throw new IllegalStateException("打击没放下");
        }
        double y = strike.getY();
        double[] frozenAt = new double[1];
        helper.runAfterDelay(5, () -> zombie.setPos(zombie.getX() + 1D, zombie.getY(), zombie.getZ()));
        helper.runAfterDelay(10, () -> helper.assertTrue(Math.abs(strike.getX() - zombie.getX()) < EPS && Math.abs(strike.getZ() - zombie.getZ()) < EPS,
                "打击点应跟到僵尸脚下：" + strike.position() + " / " + zombie.position()));
        helper.runAfterDelay(15, () -> zombie.setPos(zombie.getX(), zombie.getY(), zombie.getZ() + 1D));
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(Math.abs(strike.getZ() - zombie.getZ()) < EPS && strike.follow() == zombie, "第二次挪动也应跟上");
            helper.assertTrue(strike.getY() == y, "高度不变");
            frozenAt[0] = strike.getX();
        });
        helper.runAfterDelay(32, () -> zombie.setPos(zombie.getX() + 2D, zombie.getY(), zombie.getZ()));
        helper.runAfterDelay(36, () -> {
            helper.assertTrue(strike.follow() == null, "落下前 10 刻应定住、不再跟");
            helper.assertTrue(strike.getX() == frozenAt[0] && zombie.getX() - strike.getX() > 1.5D,
                    "定住以后僵尸再走不跟：打击 " + strike.position() + " / 僵尸 " + zombie.position());
            strike.discard();
            zombie.discard();
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE, timeoutTicks = 100)
    public static void orbitalLockTargetRemoved(GameTestHelper helper) {
        ServerPlayer user = player(helper, "ec5-wm-or", new Vec3(0.5D, 1D, 0.5D));
        Zombie zombie = sturdyZombie(helper, new Vec3(3.5D, 1D, 3.5D));
        zombie.setNoAi(true);
        OrbitalStrikeEntity strike = OrbitalStrikeEntity.spawn(helper.getLevel(), zombie.position(), 0F, 0F, 40, user, living -> false, zombie);
        if (strike == null) {
            throw new IllegalStateException("打击没放下");
        }
        Vec3[] last = new Vec3[1];
        helper.runAfterDelay(5, () -> zombie.setPos(zombie.getX() + 1.5D, zombie.getY(), zombie.getZ() + 0.5D));
        helper.runAfterDelay(9, () -> {
            last[0] = zombie.position();
            zombie.discard();
        });
        helper.runAfterDelay(14, () -> {
            helper.assertTrue(strike.follow() == null, "目标没了应放开");
            helper.assertTrue(Math.abs(strike.getX() - last[0].x) < EPS && Math.abs(strike.getZ() - last[0].z) < EPS,
                    "应停在最后跟到的位置 " + last[0] + "，实际 " + strike.position());
            helper.assertFalse(strike.isRemoved(), "打击照常倒数（还没到点）");
            strike.discard();
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void orbitalRemoteLockOrGround(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        helper.setBlock(new BlockPos(5, 2, 8), Blocks.STONE);
        ServerPlayer user = player(helper, "ec5-wm-ol", new Vec3(5.5D, 1D, 1.5D));
        user.setYRot(0F);
        user.setXRot(0F);
        user.setYHeadRot(0F);
        Zombie zombie = sturdyZombie(helper, new Vec3(5.5D, 1D, 4.5D));
        zombie.setNoAi(true);
        ItemStack remote = new ItemStack(ECHoloWeapons.ORBITAL_REMOTE.get());
        ECCapabilities.mruItem(remote).ifPresent(handler -> handler.setMRU(OrbitalRemoteItem.CAPACITY));
        user.setItemInHand(InteractionHand.MAIN_HAND, remote);
        AABB box = new AABB(helper.absoluteVec(Vec3.ZERO), helper.absoluteVec(new Vec3(11D, 6D, 11D))).inflate(2D);
        try {
            ECHoloWeapons.Config.setTestOverrides(new ECHoloWeapons.Config.Values(0, 128D, 1D, 0, 5000, false,
                    ECHoloWeapons.Config.DEFAULT_BOSS_MODE_TICKS, 32D));
            helper.assertTrue(OrbitalRemoteItem.lockTargetFor(user) == zombie, "准星对着僵尸应锁定它");
            helper.assertTrue(remote.use(level, user, InteractionHand.MAIN_HAND).getResult() == InteractionResult.CONSUME, "锁定时应放下打击");
            OrbitalStrikeEntity locked = only(helper, level, box, user, null);
            helper.assertTrue(locked.follow() == zombie && locked.position().distanceToSqr(zombie.position()) < EPS, "应放在僵尸脚下、跟着它");

            ECHoloWeapons.Config.setTestOverrides(new ECHoloWeapons.Config.Values(0, 128D, 1D, 0, 5000, false,
                    ECHoloWeapons.Config.DEFAULT_BOSS_MODE_TICKS, 0D));
            helper.assertTrue(OrbitalRemoteItem.lockTargetFor(user) == null, "锁定距离 0：不锁定");
            helper.assertTrue(remote.use(level, user, InteractionHand.MAIN_HAND).getResult() == InteractionResult.CONSUME, "不锁定时照旧打方块");
            OrbitalStrikeEntity ground = only(helper, level, box, user, locked);
            helper.assertTrue(ground.follow() == null, "不锁定时不跟");

            ECHoloWeapons.Config.setTestOverrides(new ECHoloWeapons.Config.Values(0, 128D, 1D, 0, 5000, false,
                    ECHoloWeapons.Config.DEFAULT_BOSS_MODE_TICKS, 32D));
            zombie.discard();
            helper.assertTrue(OrbitalRemoteItem.lockTargetFor(user) == null, "没对准生物时不锁定");
            helper.assertTrue(remote.use(level, user, InteractionHand.MAIN_HAND).getResult() == InteractionResult.CONSUME, "对着石头应放下打击");
            Set<OrbitalStrikeEntity> seen = new HashSet<>(List.of(locked, ground));
            OrbitalStrikeEntity onStone = level.getEntitiesOfClass(OrbitalStrikeEntity.class, box, strike -> strike.attacker() == user && !seen.contains(strike))
                    .stream().findFirst().orElseThrow(() -> new IllegalStateException("对着石头没放下打击"));
            Vec3 top = helper.absoluteVec(new Vec3(5.5D, 3D, 8.5D));
            helper.assertTrue(onStone.follow() == null && onStone.position().distanceToSqr(top) < EPS, "应落在石头顶面正中、不跟，实际 " + onStone.position());
        } finally {
            ECHoloWeapons.Config.setTestOverrides(null);
            level.getEntitiesOfClass(OrbitalStrikeEntity.class, box, strike -> strike.attacker() == user).forEach(OrbitalStrikeEntity::discard);
            zombie.discard();
            helper.setBlock(new BlockPos(5, 2, 8), Blocks.AIR);
        }
        helper.succeed();
    }

    private static ServerPlayer player(GameTestHelper helper, String name, Vec3 relativeFeet) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper, UUID.randomUUID(), name);
        for (int i = 0; i <= 60; i++) {
            player.tick();
        }
        player.setGameMode(GameType.SURVIVAL);
        Vec3 at = helper.absoluteVec(relativeFeet);
        player.moveTo(at.x, at.y, at.z, 0F, 0F);
        player.setYHeadRot(0F);
        player.setHealth(player.getMaxHealth());
        return player;
    }

    private static Zombie sturdyZombie(GameTestHelper helper, Vec3 relative) {
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, relative);
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200D);
        zombie.setHealth(200F);
        return zombie;
    }

    private static GunStats lens(String lensId) {
        return GunStats.of(GunType.PISTOL, GunParts.uniform("mru").withLens(lensId));
    }

    private static ItemStack inlay(EmberInlayItem.Pair pair) {
        return ECEmberForge.EMBER_INLAY.get().create(pair);
    }

    private static ItemStack inlaid(net.minecraft.world.item.Item item, EmberKind a, EmberKind b) {
        ItemStack stack = new ItemStack(item);
        EmberInlayItem.setInlay(stack, EmberInlayItem.Pair.of(a, b));
        return stack;
    }

    private static ResourceLocation recipeId(EmberInlayItem.Pair pair) {
        String a = pair.first().id().getPath().replace("_ember", "");
        String b = pair.second().id().getPath().replace("_ember", "");
        return EssentialCraft5.id("ember_inlay/" + a + "_" + b);
    }

    private static AnvilUpdateEvent anvil(ItemStack left, ItemStack right, String name, ServerPlayer player) {
        AnvilUpdateEvent event = new AnvilUpdateEvent(left, right, name, 0, player);
        NeoForge.EVENT_BUS.post(event);
        return event;
    }

    private static void wearBauble(ServerPlayer player, SpecialBaubleItem bauble) {
        ICuriosItemHandler inventory = CuriosApi.getCuriosInventory(player)
                .orElseThrow(() -> new IllegalStateException("玩家没有 Curios 饰品栏"));
        ICurioStacksHandler handler = inventory.getCurios().get(bauble.slot());
        if (handler == null || handler.getSlots() < 1) {
            throw new IllegalStateException("玩家没有 Curios 槽位 " + bauble.slot());
        }
        handler.getStacks().setStackInSlot(0, new ItemStack(bauble));
        CuriosCompat.invalidate(player);
    }

    private static ItemStack storage(int mru) {
        ItemStack stack = new ItemStack(ECItems.DARK_SOUL_MATTER.get());
        ECCapabilities.mruItem(stack).ifPresent(handler -> handler.setMRU(mru));
        return stack;
    }

    private static int mru(ItemStack stack) {
        return ECCapabilities.mruItem(stack).map(handler -> handler.getMRU()).orElse(-1);
    }

    private static ECHoloWeapons.Config.Values withBossMode(int ticks) {
        ECHoloWeapons.Config.Values d = ECHoloWeapons.Config.DEFAULTS;
        return new ECHoloWeapons.Config.Values(d.mruPerStrike(), d.damage(), d.playerDamageMultiplier(), d.cooldownTicks(), d.mruPerShot(),
                false, ticks, d.lockRange());
    }

    private static DividerFieldEntity gunField(GameTestHelper helper, LivingEntity shooter) {
        DividerFieldEntity field = DividerGunItem.spawnField(helper.getLevel(), helper.absoluteVec(new Vec3(5.5D, 1D, 5.5D)), LONG_DELAY, shooter);
        if (field == null) {
            throw new IllegalStateException("二分场没生成出来");
        }
        return field;
    }

    private static OrbitalStrikeEntity only(GameTestHelper helper, ServerLevel level, AABB box, ServerPlayer user, OrbitalStrikeEntity except) {
        List<OrbitalStrikeEntity> found = level.getEntitiesOfClass(OrbitalStrikeEntity.class, box, strike -> strike.attacker() == user && strike != except);
        helper.assertTrue(found.size() == 1, "应新放下 1 记打击，实际 " + found.size());
        return found.get(0);
    }

    private static boolean full(LivingEntity living) {
        return living.getHealth() == living.getMaxHealth();
    }

    private static <E extends Event> Runnable listen(EventPriority priority, Class<E> type, Consumer<E> listener) {
        NeoForge.EVENT_BUS.addListener(priority, false, type, listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }
}
