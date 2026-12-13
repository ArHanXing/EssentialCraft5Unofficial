package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.api.MRUResistance;
import com.flameforge.essentialcraft5.entity.ArmorDestroyerEntity;
import com.flameforge.essentialcraft5.gun.RayHitGate;
import com.flameforge.essentialcraft5.item.ComputerArmorItem;
import com.flameforge.essentialcraft5.item.MHSArmorEvents;
import com.flameforge.essentialcraft5.item.MHSArmorItem;
import com.flameforge.essentialcraft5.item.MRUStaffItem;
import com.flameforge.essentialcraft5.item.VoidArmorItem;
import com.flameforge.essentialcraft5.item.armor.ArmorCharge;
import com.flameforge.essentialcraft5.item.armor.ArmorParts;
import com.flameforge.essentialcraft5.item.armor.ArmorTakeoffClamp;
import com.flameforge.essentialcraft5.item.armor.ConfiguredArmorStats;
import com.flameforge.essentialcraft5.item.armor.IMRUShieldArmor;
import com.flameforge.essentialcraft5.item.armor.MRUShield;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementConfig;
import com.flameforge.essentialcraft5.recipe.AttunementAscensionRecipe;
import com.flameforge.essentialcraft5.registry.ECAttunement;
import com.flameforge.essentialcraft5.registry.ECComputer;
import com.flameforge.essentialcraft5.registry.ECCreative;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECEmberForge;
import com.flameforge.essentialcraft5.registry.ECGear;
import com.flameforge.essentialcraft5.registry.ECInquisitorium;
import com.flameforge.essentialcraft5.registry.ECVoidArmor;
import com.flameforge.essentialcraft5.registry.ECWindGear;
import com.flameforge.essentialcraft5.event.damage.ECLivingHurtEvent;
import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

// 模拟玩家不 tick，原版换装时加修饰符那一步用 applyModifiers 手动做；伤害经 Player.hurt 走真的事件链
@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class MHSArmorTests {

    private static final String EMPTY = "empty";
    private static final float EPS = 1.0E-3F;
    private static final ArmorItem.Type[] TYPES = ArmorParts.player();

    private MHSArmorTests() {
    }

    private static MHSArmorItem item(ArmorItem.Type type) {
        return switch (type) {
            case HELMET -> ECGear.MHS_HELMET.get();
            case CHESTPLATE -> ECGear.MHS_CHESTPLATE.get();
            case LEGGINGS -> ECGear.MHS_LEGGINGS.get();
            case BOOTS -> ECGear.MHS_BOOTS.get();
            case BODY -> throw new IllegalArgumentException(type.name());
        };
    }

    private static Item item(String path) {
        Item item = BuiltInRegistries.ITEM.get(EssentialCraft5.id(path));
        if (item == null) {
            throw new IllegalStateException("没有物品 " + path);
        }
        return item;
    }

    private static Player mock(GameTestHelper helper, double x, double z) {
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        Vec3 at = helper.absoluteVec(new Vec3(x, 1D, z));
        player.moveTo(at.x, at.y, at.z, 0F, 0F);
        return player;
    }

    private static ItemStack piece(ArmorItem.Type type, int stage, int mru) {
        ItemStack stack = new ItemStack(item(type));
        if (stage > 0) {
            Attunement.set(stack, stage, 0);
        }
        ECCapabilities.mruItem(stack).ifPresent(handler -> handler.setMRU(mru));
        return stack;
    }

    private static ItemStack[] wear(Player player, int stage) {
        ItemStack[] stacks = new ItemStack[4];
        for (ArmorItem.Type type : TYPES) {
            stacks[type.ordinal()] = piece(type, stage, Integer.MAX_VALUE);
            player.setItemSlot(type.getSlot(), stacks[type.ordinal()]);
        }
        return stacks;
    }

    private static void applyModifiers(Player player, ItemStack... stacks) {
        for (ItemStack stack : stacks) {
            if (stack.getItem() instanceof ArmorItem armor) {
                player.getAttributes().addTransientAttributeModifiers(modifiers(stack, armor.getEquipmentSlot()));
            }
        }
    }

    private static int mru(ItemStack stack) {
        return MRUStaffItem.storedMRU(stack);
    }

    private static int max(ItemStack stack) {
        return ECCapabilities.mruItem(stack).map(IMRUHandlerItem::getMaxMRU).orElse(-1);
    }

    private static Multimap<Holder<Attribute>, AttributeModifier> modifiers(ItemStack stack, EquipmentSlot slot) {
        Multimap<Holder<Attribute>, AttributeModifier> map = LinkedHashMultimap.create();
        stack.forEachModifier(slot, map::put);
        return map;
    }

    private static double sum(ItemStack stack, EquipmentSlot slot, Holder<Attribute> attribute) {
        return modifiers(stack, slot).get(attribute).stream().mapToDouble(AttributeModifier::amount).sum();
    }

    /** Player.hurt 按难度缩放怪物打来的伤害（简单 min(x/2+1, x)、困难 ×1.5）：要让事件里看到 wanted，传进去的数 */
    private static float rawFor(GameTestHelper helper, float wanted) {
        Difficulty difficulty = helper.getLevel().getDifficulty();
        helper.assertTrue(difficulty != Difficulty.PEACEFUL, "测试前提：不是和平难度（和平时怪物打玩家是 0）");
        return switch (difficulty) {
            case EASY -> wanted <= 2F ? wanted : (wanted - 1F) * 2F;
            case HARD -> wanted * 2F / 3F;
            default -> wanted;
        };
    }

    private static DamageSource source(GameTestHelper helper, ResourceKey<DamageType> type, Entity attacker) {
        return new DamageSource(helper.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), attacker);
    }

    private static Zombie zombie(GameTestHelper helper) {
        return helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 1, 1));
    }

    // 回满血再打：模拟玩家没有护甲修饰符时几下就会打死，死了以后 hurt 直接返回
    private static void hit(Player victim, DamageSource source, float amount) {
        victim.setHealth(victim.getMaxHealth());
        victim.invulnerableTime = 0;
        victim.hurt(source, amount);
    }

    /** 模拟混合端插件拦下这名玩家挨的打：护盾（LOW）算完以后在 LivingHurtEvent 最后取消，LivingDamageEvent 不会来 */
    private static final class PluginGate implements Consumer<ECLivingHurtEvent> {
        private final Player target;

        PluginGate(Player target) {
            this.target = target;
        }

        @Override
        public void accept(ECLivingHurtEvent event) {
            if (event.getEntity() == target) {
                event.setCanceled(true);
            }
        }
    }

    private static void hitBlockedByPlugin(Player victim, DamageSource source, float amount) {
        PluginGate gate = new PluginGate(victim);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, ECLivingHurtEvent.class, gate);
        try {
            hit(victim, source, amount);
        } finally {
            NeoForge.EVENT_BUS.unregister(gate);
        }
    }

    private static final class DamageCounter implements Consumer<LivingDamageEvent.Post> {
        private final Player target;
        int count;
        float last = -1F;

        DamageCounter(Player target) {
            this.target = target;
        }

        @Override
        public void accept(LivingDamageEvent.Post event) {
            if (event.getEntity() == target) {
                count++;
                last = event.getNewDamage();
            }
        }
    }

    private static float damageSeen(Player victim, DamageSource source, float amount) {
        DamageCounter counter = new DamageCounter(victim);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDamageEvent.Post.class, counter);
        try {
            hit(victim, source, amount);
        } finally {
            NeoForge.EVENT_BUS.unregister(counter);
        }
        return counter.last;
    }

    private static void runConfig(ECGear.MHSConfig.Values values, Runnable body) {
        ECGear.MHSConfig.setTestOverrides(values);
        try {
            body.run();
        } finally {
            ECGear.MHSConfig.setTestOverrides(null);
        }
    }

    private static boolean hasKey(List<Component> lines, String key) {
        return argsOf(lines, key) != null;
    }

    private static Object[] argsOf(List<Component> lines, String key) {
        for (Component line : lines) {
            if (line.getContents() instanceof TranslatableContents translatable && key.equals(translatable.getKey())) {
                return translatable.getArgs();
            }
        }
        return null;
    }

    private static int haste(Player player) {
        MobEffectInstance effect = player.getEffect(MobEffects.DIG_SPEED);
        return effect == null ? 0 : effect.getDuration();
    }

    @GameTest(template = EMPTY)
    public static void mhsAttributesFromConfig(GameTestHelper helper) {
        double[] armor = {3D, 8D, 6D, 3D};
        for (ArmorItem.Type type : TYPES) {
            ItemStack stack = new ItemStack(item(type));
            EquipmentSlot slot = type.getSlot();
            helper.assertTrue(sum(stack, slot, Attributes.ARMOR) == armor[type.ordinal()] && sum(stack, slot, Attributes.ARMOR_TOUGHNESS) == 2D
                            && sum(stack, slot, Attributes.MAX_HEALTH) == 2D && sum(stack, slot, Attributes.KNOCKBACK_RESISTANCE) == 0D,
                    type + " 的属性应是护甲 " + armor[type.ordinal()] + "、韧性 2、生命 2");
            ItemStack diamond = new ItemStack(switch (type) {
                case HELMET -> Items.DIAMOND_HELMET;
                case CHESTPLATE -> Items.DIAMOND_CHESTPLATE;
                case LEGGINGS -> Items.DIAMOND_LEGGINGS;
                case BOOTS -> Items.DIAMOND_BOOTS;
                case BODY -> throw new IllegalArgumentException(type.name());
            });
            AttributeModifier ours = modifiers(stack, slot).get(Attributes.ARMOR).iterator().next();
            AttributeModifier vanilla = modifiers(diamond, slot).get(Attributes.ARMOR).iterator().next();
            helper.assertTrue(ours.id().equals(vanilla.id()), type + " 护甲修饰符应用原版同部位的 id");
            helper.assertTrue(modifiers(stack, slot).get(Attributes.MAX_HEALTH).iterator().next().id().equals(MHSArmorItem.healthModifierId(type))
                    && !MHSArmorItem.healthModifierId(type).equals(VoidArmorItem.healthModifierId(type))
                    && !MHSArmorItem.healthModifierId(type).equals(ComputerArmorItem.healthModifierId(type))
                    && MHSArmorItem.healthModifierId(type).equals(ConfiguredArmorStats.healthModifierId(type, MHSArmorItem.STATS_KEY)),
                    type + " 生命修饰符 id 按套装名固定、和别的套装不重");
        }
        Player player = mock(helper, 1.5D, 1.5D);
        ItemStack[] stacks = wear(player, 0);
        applyModifiers(player, stacks);
        helper.assertTrue(player.getMaxHealth() == 28F && player.getArmorValue() == 20
                && player.getAttributeValue(Attributes.ARMOR_TOUGHNESS) == 8D, "全套：生命 28、护甲 20、韧性 8，实际 "
                + player.getMaxHealth() + " / " + player.getArmorValue() + " / " + player.getAttributeValue(Attributes.ARMOR_TOUGHNESS));

        ItemStack chest = new ItemStack(item(ArmorItem.Type.CHESTPLATE));
        runConfig(ECGear.MHSConfig.DEFAULTS.toBuilder().stats(1D, 9D, 4D, 1D, 0D, 0D, 0D).build(), () -> {
            helper.assertTrue(sum(chest, EquipmentSlot.CHEST, Attributes.ARMOR) == 9D, "配置改了护甲跟着变");
            helper.assertTrue(modifiers(chest, EquipmentSlot.CHEST).get(Attributes.ARMOR_TOUGHNESS).size() == 1
                            && modifiers(chest, EquipmentSlot.CHEST).get(Attributes.MAX_HEALTH).size() == 1
                            && sum(chest, EquipmentSlot.CHEST, Attributes.ARMOR_TOUGHNESS) == 0D && sum(chest, EquipmentSlot.CHEST, Attributes.MAX_HEALTH) == 0D,
                    "韧性、生命配成 0 时修饰符照样在、数额 0");
        });
        helper.assertTrue(sum(chest, EquipmentSlot.CHEST, Attributes.ARMOR) == 8D, "覆盖值去掉后回到默认");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void mhsCapacityFollowsStage(GameTestHelper helper) {
        ItemStack fresh = new ItemStack(item(ArmorItem.Type.HELMET));
        IMRUHandlerItem handler = ECCapabilities.mruItem(fresh).orElse(null);
        helper.assertTrue(handler != null && handler.getMRU() == 0 && handler.getMaxMRU() == 2000 && !handler.isStorage(),
                "新的一件 0 / 2000 MRU、不是储存物品");
        handler.setMRU(5000);
        helper.assertTrue(handler.getMRU() == 2000, "存不下的按容量截，实际 " + handler.getMRU());
        helper.assertTrue(handler.addMRU(500, true) == 500 && handler.getMRU() == 2000, "满了以后再加全退回来");
        Attunement.set(fresh, 1, 0);
        helper.assertTrue(handler.getMaxMRU() == 4000 && handler.addMRU(3000, true) == 1000 && handler.getMRU() == 4000, "改成 1 阶，容量立刻 4 000");
        Attunement.set(fresh, 1, Attunement.need(ECAttunement.MHS_ARMOR, 1));
        ItemStack ascended = Attunement.ascended(fresh);
        helper.assertTrue(Attunement.stage(ascended) == 2 && max(ascended) == 8000 && mru(ascended) == 4000, "升到 2 阶：容量 8 000、电留着，实际 "
                + mru(ascended) + " / " + max(ascended));
        helper.assertTrue(handler.extractMRU(1500, true) == 1500 && handler.getMRU() == 2500, "取电照常");

        ItemStack full = MRUStaffItem.full(item(ArmorItem.Type.CHESTPLATE));
        helper.assertTrue(mru(full) == 2000 && ((MHSArmorItem) full.getItem()).creativeVariants().size() == 2, "创造栏空、满两份，满的是 2 000");

        Player player = mock(helper, 1.5D, 1.5D);
        ItemStack[] stacks = wear(player, 0);
        Zombie zombie = zombie(helper);
        runConfig(ECGear.MHSConfig.DEFAULTS.toBuilder().maxMru(List.of(0)).build(), () -> {
            helper.assertTrue(max(stacks[1]) == 0 && mru(stacks[1]) == 0, "max_mru 填 0：容量 0、读出来 0");
            float seen = damageSeen(player, player.damageSources().mobAttack(zombie), rawFor(helper, 20F));
            helper.assertTrue(Math.abs(seen - 20F) < EPS, "没电的四件不挡，实际 " + seen);
        });
        runConfig(ECGear.MHSConfig.DEFAULTS.toBuilder().maxMru(List.of(500)).build(), () ->
                helper.assertTrue(max(ascended) == 500 && ECGear.MHSConfig.maxMru(5) == 500, "列表只有一项时各阶都按它"));
        helper.assertTrue(mru(stacks[1]) == 2000, "覆盖值去掉后存量回来（NBT 里没被截）");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void mhsResistanceByStage(GameTestHelper helper) {
        for (int stage = 0; stage <= 2; stage++) {
            ItemStack stack = piece(ArmorItem.Type.LEGGINGS, stage, 0);
            float want = stage >= MHSArmorItem.DISCHARGE_STAGE ? 0.5F : 0.25F;
            helper.assertTrue(MRUResistance.resistance(stack, MRUResistance.Type.MRU_CORRUPTION) == want
                            && MRUResistance.resistance(stack, MRUResistance.Type.CORRUPTION_RADIATION) == 0.125F
                            && MRUResistance.resistance(stack, MRUResistance.Type.HOANNA_RADIATION) == 0.10F,
                    stage + " 阶抗性不对");
        }
        Player player = mock(helper, 1.5D, 1.5D);
        wear(player, 2);
        helper.assertTrue(Math.abs(MRUResistance.vulnerability(player, MRUResistance.Type.MRU_CORRUPTION) - 0.5F) < EPS, "全套 2 阶 MRU 腐化易伤 0.5");
        wear(player, 0);
        helper.assertTrue(Math.abs(MRUResistance.vulnerability(player, MRUResistance.Type.MRU_CORRUPTION) - 0.75F) < EPS, "全套 0 阶照旧 0.75");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void mhsShieldStageZero(GameTestHelper helper) {
        Zombie zombie = zombie(helper);
        Player player = mock(helper, 1.5D, 1.5D);
        ItemStack[] stacks = wear(player, 0);
        float seen = damageSeen(player, player.damageSources().mobAttack(zombie), rawFor(helper, 20F));
        helper.assertTrue(Math.abs(seen - 15F) < EPS, "挡 5/20，应剩 15，实际 " + seen);
        int[] cost = {100, 200, 100, 100};
        for (ArmorItem.Type type : TYPES) {
            helper.assertTrue(mru(stacks[type.ordinal()]) == 2000 - cost[type.ordinal()], type + " 应扣 " + cost[type.ordinal()] + "，实际 "
                    + (2000 - mru(stacks[type.ordinal()])));
        }
        float lava = damageSeen(player, player.damageSources().lava(), 10F);
        helper.assertTrue(Math.abs(lava - 7.5F) < EPS, "岩浆（元素）也挡 25%，实际 " + lava);
        int chestBefore = mru(stacks[1]);
        float spell = damageSeen(player, source(helper, DamageTypes.INDIRECT_MAGIC, zombie), rawFor(helper, 8F));
        helper.assertTrue(Math.abs(spell - 8F) < EPS && mru(stacks[1]) == chestBefore, "魔法不挡、不扣，实际 " + spell);
        IMRUShieldArmor.Coverage melee = item(ArmorItem.Type.CHESTPLATE).coverage(stacks[1], player.damageSources().mobAttack(zombie));
        helper.assertTrue(melee != null && melee.share() == 2D && melee.priceMultiplier() == 1D && !melee.extended(), "胸甲 0 阶：2 份、原价，实际 " + melee);

        Player bare = mock(helper, 3.5D, 1.5D);
        for (ArmorItem.Type type : TYPES) {
            bare.setItemSlot(type.getSlot(), piece(type, 0, type == ArmorItem.Type.CHESTPLATE ? 2000 : 0));
        }
        float partial = damageSeen(bare, bare.damageSources().mobAttack(zombie), rawFor(helper, 20F));
        helper.assertTrue(Math.abs(partial - 18F) < EPS, "只有胸甲有电：挡 2/20，应剩 18，实际 " + partial);
        for (ArmorItem.Type type : TYPES) {
            bare.setItemSlot(type.getSlot(), piece(type, 0, 0));
        }
        float none = damageSeen(bare, bare.damageSources().mobAttack(zombie), rawFor(helper, 20F));
        helper.assertTrue(Math.abs(none - 20F) < EPS, "都没电不挡，实际 " + none);
        helper.succeed();
    }

    // 0 阶全套剩 15，过护甲 20 / 韧性 8 后 5.25；2 阶全套剩 11，护甲 28 / 韧性 16 顶到减 80%，2.2。
    // 2 阶四件共扣 900 × 0.9 = 810：1 阶起单价 −10%（shield_discount）
    @GameTest(template = EMPTY)
    public static void mhsShieldBeforeArmor(GameTestHelper helper) {
        Zombie zombie = zombie(helper);
        float[] want = {5.25F, 2.2F};
        int[] stages = {0, 2};
        for (int i = 0; i < 2; i++) {
            Player player = mock(helper, 1.5D + 2D * i, 1.5D);
            ItemStack[] stacks = wear(player, stages[i]);
            applyModifiers(player, stacks);
            player.setHealth(player.getMaxHealth());
            float before = player.getHealth();
            int[] mruBefore = new int[4];
            for (int k = 0; k < 4; k++) {
                mruBefore[k] = mru(stacks[k]);
            }
            hit(player, player.damageSources().mobAttack(zombie), rawFor(helper, 20F));
            float lost = before - player.getHealth();
            helper.assertTrue(Math.abs(lost - want[i]) < 0.01F, stages[i] + " 阶：实伤应是 " + want[i] + "，实际 " + lost);
            if (stages[i] == 2) {
                int spent = 0;
                for (int k = 0; k < 4; k++) {
                    spent += mruBefore[k] - mru(stacks[k]);
                }
                helper.assertTrue(spent == 810, "2 阶 20 点一下共扣 900 × 0.9 = 810，实际 " + spent);
            }
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void mhsDischargeFromStageTwo(GameTestHelper helper) {
        Zombie zombie = zombie(helper);
        Player first = mock(helper, 1.5D, 1.5D);
        ItemStack[] one = wear(first, 1);
        float seenOne = damageSeen(first, source(helper, ECDamageTypes.MRU_DISCHARGE, zombie), 20F);
        helper.assertTrue(Math.abs(seenOne - 20F) < EPS && mru(one[1]) == 4000, "1 阶不挡放电，实际 " + seenOne);

        Player second = mock(helper, 3.5D, 1.5D);
        ItemStack[] two = wear(second, 2);
        IMRUShieldArmor.Coverage coverage = item(ArmorItem.Type.CHESTPLATE).coverage(two[1], source(helper, ECDamageTypes.MRU_DISCHARGE, zombie));
        helper.assertTrue(coverage != null && coverage.share() == 4D && Math.abs(coverage.priceMultiplier() - 0.9D) < EPS && coverage.extended(),
                "2 阶胸甲挡放电：4 份、单价 ×0.9、新覆盖面，实际 " + coverage);
        float seenTwo = damageSeen(second, source(helper, ECDamageTypes.MRU_DISCHARGE, zombie), 20F);
        helper.assertTrue(Math.abs(seenTwo - 11F) < EPS, "2 阶挡 45%，应剩 11，实际 " + seenTwo);
        int[] cost = {180, 360, 180, 90};
        for (ArmorItem.Type type : TYPES) {
            helper.assertTrue(mru(two[type.ordinal()]) == 8000 - cost[type.ordinal()], type + " 放电应扣 " + cost[type.ordinal()] + "，实际 "
                    + (8000 - mru(two[type.ordinal()])));
        }
        float lone = damageSeen(second, ECDamageTypes.mruDischarge(helper.getLevel()), 4F);
        helper.assertTrue(Math.abs(lone - 4F) < EPS, "没有攻击者的放电不挡，实际 " + lone);
        Player other = mock(helper, 5.5D, 1.5D);
        float pvp = damageSeen(second, source(helper, ECDamageTypes.MRU_DISCHARGE, other), 4F);
        helper.assertTrue(Math.abs(pvp - 4F) < EPS && MRUShield.coverageFor(second, two[1], source(helper, ECDamageTypes.MRU_DISCHARGE, other)) == null,
                "玩家打来的放电不挡，实际 " + pvp);

        Player rich = mock(helper, 1.5D, 3.5D);
        rich.getInventory().setItem(9, new ItemStack(ECCreative.INFINITE_MRU_CRYSTAL.get()));
        ItemStack[] crystal = wear(rich, 2);
        damageSeen(rich, rich.damageSources().mobAttack(zombie), rawFor(helper, 20F));
        helper.assertTrue(mru(crystal[1]) == 8000, "近战由无尽晶体付，盔甲不动");
        damageSeen(rich, source(helper, ECDamageTypes.MRU_DISCHARGE, zombie), 20F);
        helper.assertTrue(mru(crystal[1]) == 8000 - 360, "放电从胸甲自己扣 360，实际 " + (8000 - mru(crystal[1])));
        runConfig(ECGear.MHSConfig.DEFAULTS.toBuilder().dischargePriceMultiplier(2.5D).build(), () -> {
            IMRUShieldArmor.Coverage scaled = item(ArmorItem.Type.CHESTPLATE).coverage(two[1], source(helper, ECDamageTypes.MRU_DISCHARGE, zombie));
            helper.assertTrue(scaled != null && Math.abs(scaled.priceMultiplier() - 2.25D) < EPS, "放电单价倍数读配置（2.5 × 阶折扣 0.9），实际 " + scaled);
        });
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void mhsAfterflowFullSetStageOne(GameTestHelper helper) {
        Zombie zombie = zombie(helper);
        Player player = mock(helper, 1.5D, 1.5D);
        try {
            wear(player, 1);
            hit(player, player.damageSources().mobAttack(zombie), rawFor(helper, 6F));
            MobEffectInstance effect = player.getEffect(MobEffects.DIG_SPEED);
            helper.assertTrue(effect != null && effect.getDuration() == 40 && effect.getAmplifier() == MHSArmorEvents.AFTERFLOW_AMPLIFIER,
                    "挡下一下给 40 刻急迫 I，实际 " + effect);
            player.removeEffect(MobEffects.DIG_SPEED);
            hit(player, player.damageSources().mobAttack(zombie), rawFor(helper, 6F));
            helper.assertTrue(haste(player) == 0, "冷却里不再给");
            MHSArmorEvents.setAfterflowForTest(player, 200);
            hit(player, player.damageSources().mobAttack(zombie), rawFor(helper, 6F));
            helper.assertTrue(haste(player) == 40, "冷却走完再给，实际 " + haste(player));
        } finally {
            MHSArmorEvents.setAfterflowForTest(player, null);
        }

        Player stageZero = mock(helper, 3.5D, 1.5D);
        wear(stageZero, 0);
        hit(stageZero, stageZero.damageSources().mobAttack(zombie), rawFor(helper, 6F));
        helper.assertTrue(haste(stageZero) == 0, "全套 0 阶没有余流");

        Player mixed = mock(helper, 5.5D, 1.5D);
        wear(mixed, 1);
        ItemStack voidChest = new ItemStack(ECVoidArmor.VOID_CHESTPLATE.get());
        ECCapabilities.mruItem(voidChest).ifPresent(handler -> handler.setMRU(handler.getMaxMRU()));
        mixed.setItemSlot(EquipmentSlot.CHEST, voidChest);
        hit(mixed, mixed.damageSources().mobAttack(zombie), rawFor(helper, 6F));
        helper.assertTrue(haste(mixed) == 0, "混穿不给");

        Player empty = mock(helper, 1.5D, 3.5D);
        for (ArmorItem.Type type : TYPES) {
            empty.setItemSlot(type.getSlot(), piece(type, 1, 0));
        }
        hit(empty, empty.damageSources().mobAttack(zombie), rawFor(helper, 6F));
        helper.assertTrue(haste(empty) == 0, "没电护盾没挡，不给");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void mhsAfterflowPvpAndZero(GameTestHelper helper) {
        Zombie zombie = zombie(helper);
        Player victim = mock(helper, 1.5D, 1.5D);
        Player other = mock(helper, 3.5D, 1.5D);
        try {
            wear(victim, 1);
            hit(victim, victim.damageSources().playerAttack(other), 6F);
            helper.assertTrue(haste(victim) == 20, "玩家打来的：40 × 0.5 = 20 刻，实际 " + haste(victim));

            victim.removeEffect(MobEffects.DIG_SPEED);
            MHSArmorEvents.setAfterflowForTest(victim, null);
            AttunementConfig.setTestPvpEffectScale(0D);
            try {
                hit(victim, victim.damageSources().playerAttack(other), 6F);
                helper.assertTrue(haste(victim) == 0, "对玩家倍数 0：不给");
            } finally {
                AttunementConfig.clearTestOverrides();
            }
            hit(victim, victim.damageSources().mobAttack(zombie), rawFor(helper, 6F));
            helper.assertTrue(haste(victim) == 40, "倍数 0 那下没记冷却，怪物这一下照给 40 刻，实际 " + haste(victim));

            victim.removeEffect(MobEffects.DIG_SPEED);
            MHSArmorEvents.setAfterflowForTest(victim, null);
            runConfig(ECGear.MHSConfig.DEFAULTS.toBuilder().afterflow(0, 200).build(), () -> {
                hit(victim, victim.damageSources().mobAttack(zombie), rawFor(helper, 6F));
                helper.assertTrue(haste(victim) == 0, "afterflow_ticks 填 0：不给");
            });
            hit(victim, victim.damageSources().mobAttack(zombie), rawFor(helper, 6F));
            helper.assertTrue(haste(victim) == 40, "填 0 那下也没记冷却");
        } finally {
            MHSArmorEvents.setAfterflowForTest(victim, null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void mhsAfterflowHybridWaitsForDamage(GameTestHelper helper) {
        Zombie zombie = zombie(helper);
        Player victim = mock(helper, 1.5D, 1.5D);
        Player blocked = mock(helper, 3.5D, 1.5D);
        Player passed = mock(helper, 5.5D, 1.5D);
        ItemStack[] stacks = wear(victim, 1);
        ItemStack[] kept = wear(blocked, 1);
        ItemStack[] paid = wear(passed, 1);
        RayHitGate.setHybridForTest(true);
        try {
            // 插件还没表态：先在 LivingHurtEvent 最后拦住，再手动发 LivingDamageEvent 当作放行
            DamageSource melee = victim.damageSources().mobAttack(zombie);
            hitBlockedByPlugin(victim, melee, rawFor(helper, 20F));
            List<MRUShield.Charge> charges = MRUShield.pendingCharges(victim, melee);
            helper.assertTrue(charges.size() == 4 && mru(stacks[1]) == 4000 && haste(victim) == 0, "放行前：记了四笔、没扣、没给余流，实际 " + charges);
            ECDamageTests.post(victim, melee, 0F);
            // 1 阶单价 −10%：胸甲 300 → 270
            helper.assertTrue(mru(stacks[1]) == 4000 - 270 && haste(victim) == 40, "放行后胸甲扣 270、给余流，实际 "
                    + (4000 - mru(stacks[1])) + " / " + haste(victim));
            helper.assertTrue(MRUShield.pendingCharges(victim, melee).isEmpty(), "放行后记录清掉");

            DamageSource stopped = blocked.damageSources().mobAttack(zombie);
            hitBlockedByPlugin(blocked, stopped, rawFor(helper, 20F));
            helper.assertTrue(MRUShield.hasPending(blocked, stopped) && mru(kept[1]) == 4000 && haste(blocked) == 0, "拦下时不扣电、不给余流");

            DamageSource through = passed.damageSources().mobAttack(zombie);
            hit(passed, through, rawFor(helper, 20F));
            helper.assertTrue(mru(paid[1]) == 4000 - 270 && haste(passed) == 40 && !MRUShield.hasPending(passed, through), "放行的那一下当场扣 270、给余流");
        } finally {
            RayHitGate.setHybridForTest(null);
            MHSArmorEvents.setAfterflowForTest(victim, null);
            MHSArmorEvents.setAfterflowForTest(passed, null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void mhsNbtChangeIsNotTakeoff(GameTestHelper helper) {
        Player player = mock(helper, 1.5D, 1.5D);
        ItemStack[] stacks = wear(player, 0);
        applyModifiers(player, stacks);
        player.setHealth(28F);
        helper.assertTrue(player.getHealth() == 28F, "测试前提：全套生命 28");

        ItemStack changed = stacks[1].copy();
        ECCapabilities.mruItem(changed).ifPresent(handler -> handler.setMRU(100));
        Attunement.set(changed, 0, 50);
        NeoForge.EVENT_BUS.post(new LivingEquipmentChangeEvent(player, EquipmentSlot.CHEST, stacks[1], changed));
        NeoForge.EVENT_BUS.post(new EntityTickEvent.Pre(player));
        helper.assertTrue(player.getHealth() == 28F, "NBT 变了不算脱下，生命还是 28，实际 " + player.getHealth());

        for (ArmorItem.Type type : TYPES) {
            NeoForge.EVENT_BUS.post(new LivingEquipmentChangeEvent(player, type.getSlot(), stacks[type.ordinal()], ItemStack.EMPTY));
            player.getAttributes().removeAttributeModifiers(modifiers(stacks[type.ordinal()], type.getSlot()));
            player.setItemSlot(type.getSlot(), ItemStack.EMPTY);
        }
        helper.assertTrue(player.getMaxHealth() == 20F && player.getHealth() == 28F, "原版去掉修饰符时生命不跟着夹（测试前提）");
        NeoForge.EVENT_BUS.post(new EntityTickEvent.Pre(player));
        helper.assertTrue(player.getHealth() == 20F, "脱下后下一刻夹回 20，实际 " + player.getHealth());
        helper.succeed();
    }

    private static ItemStack ready(ArmorItem.Type type, int from) {
        ItemStack stack = new ItemStack(item(type));
        Attunement.set(stack, from, Attunement.need(ECAttunement.MHS_ARMOR, from));
        Attunement.stampRank(stack, AttunementConfig.requiredRank(from + 1));
        return stack;
    }

    @GameTest(template = EMPTY)
    public static void mhsAscensionRecipes(GameTestHelper helper) {
        Object[][] table = {
                {"mhs_1", 0, 10_000, new String[]{"pale_gem", "magic_plate", "crystal_dust"}},
                {"mhs_2", 1, 20_000, new String[]{"elemental_core", "mithriline_plate", "ancient_core"}},
        };
        Holder<Enchantment> protection = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.PROTECTION);
        for (Object[] row : table) {
            ResourceLocation id = EssentialCraft5.id("attunement/" + row[0]);
            Recipe<?> recipe = helper.getLevel().getRecipeManager().byKey(id).map(RecipeHolder::value).orElse(null);
            helper.assertTrue(recipe instanceof AttunementAscensionRecipe, id + " 应是升阶配方，实际 " + recipe);
            AttunementAscensionRecipe ascension = (AttunementAscensionRecipe) recipe;
            int from = (int) row[1];
            helper.assertTrue(ascension.family().equals(EssentialCraft5.id("mhs_armor")) && ascension.fromStage() == from && ascension.parts().isEmpty()
                            && ascension.getMRU() == (int) row[2] && ascension.promoteTo().isEmpty() && ascension.countAt(2) == 2 && ascension.countAt(1) == 1,
                    id + " 的家族 / 起始阶 / 部位 / MRU / 数量不对");
            String[] corners = (String[]) row[3];
            ItemStack a = new ItemStack(item(corners[0]));
            ItemStack b = new ItemStack(item(corners[1]), 2);
            ItemStack c = new ItemStack(item(corners[2]));
            for (ArmorItem.Type type : TYPES) {
                ItemStack center = ready(type, from);
                center.enchant(protection, 2);
                ECCapabilities.mruItem(center).ifPresent(handler -> handler.setMRU(1500));
                SimpleContainer container = new SimpleContainer(center, a, b, c, ItemStack.EMPTY);
                helper.assertTrue(ascension.matches(container, helper.getLevel()), id + " 应收 " + type);
                ItemStack out = ascension.assemble(container, helper.getLevel().registryAccess());
                helper.assertTrue(out.is(item(type)) && Attunement.stage(out) == from + 1 && mru(out) == 1500
                                && out.getEnchantmentLevel(protection) == 2 && max(out) == ECGear.MHSConfig.maxMru(from + 1),
                        id + " 产物：升一阶、电和附魔留着、容量跟着阶");
            }
            helper.assertFalse(ascension.matches(new SimpleContainer(ready(ArmorItem.Type.HELMET, from), a, new ItemStack(item(corners[1]), 1), c, ItemStack.EMPTY),
                    helper.getLevel()), id + " 第二格只放 1 个不够");
            ItemStack notFull = new ItemStack(item(ArmorItem.Type.HELMET));
            Attunement.set(notFull, from, 0);
            Attunement.stampRank(notFull, 9);
            helper.assertFalse(ascension.matches(new SimpleContainer(notFull, a, b, c, ItemStack.EMPTY), helper.getLevel()), id + " 点数没攒满不收");
        }
        helper.assertFalse(((AttunementAscensionRecipe) helper.getLevel().getRecipeManager().byKey(EssentialCraft5.id("attunement/mhs_1")).orElseThrow().value())
                        .matches(new SimpleContainer(ready(ArmorItem.Type.HELMET, 1), new ItemStack(item("pale_gem")), new ItemStack(item("magic_plate"), 2),
                                new ItemStack(item("crystal_dust")), ItemStack.EMPTY), helper.getLevel()),
                "0 → 1 那条不收 1 阶的");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void mhsTooltipAndDefaults(GameTestHelper helper) {
        String shield = "tooltip.essentialcraft5.mhs_armor.shield";
        String discharge = "tooltip.essentialcraft5.mhs_armor.shield.discharge";
        String[] percents = {"10%", "15%", "20%"};
        for (int stage = 0; stage <= 2; stage++) {
            ItemStack stack = piece(ArmorItem.Type.CHESTPLATE, stage, 0);
            List<Component> lines = new ArrayList<>();
            item(ArmorItem.Type.CHESTPLATE).appendHoverText(stack, Item.TooltipContext.of(helper.getLevel()), lines, TooltipFlag.NORMAL);
            Object[] args = argsOf(lines, shield);
            helper.assertTrue(args != null && args.length == 2 && percents[stage].equals(String.valueOf(args[0])) && Integer.valueOf(100).equals(args[1]),
                    stage + " 阶缓冲行应是 " + percents[stage] + " / 100");
            helper.assertTrue(hasKey(lines, discharge) == (stage >= MHSArmorItem.DISCHARGE_STAGE), stage + " 阶「也挡放电」行");
        }
        ECGear.MHSConfig.Values values = ECGear.MHSConfig.values();
        helper.assertTrue(values.equals(ECGear.MHSConfig.DEFAULTS), "没改配置时就是默认值：" + values);
        helper.assertTrue(values.totalShare(0) == 5 && values.totalShare(1) == 7 && values.totalShare(2) == 9 && values.totalShare(7) == 9,
                "四件合计 25% / 35% / 45%，超出的阶按最后一项");
        helper.assertTrue(values.maxMru(0) == 2000 && values.maxMru(1) == 4000 && values.maxMru(2) == 8000 && values.mruPerDamage() == 100
                && values.afterflowTicks() == 40 && values.afterflowCooldown() == 200 && values.dischargePriceMultiplier() == 1D,
                "容量 2 000 / 4 000 / 8 000、每点 100、余流 40 / 200、放电原价");
        helper.assertTrue(item(ArmorItem.Type.HELMET).mruPerDamage(new ItemStack(item(ArmorItem.Type.HELMET))) == 100
                && item(ArmorItem.Type.CHESTPLATE).shieldShare(ArmorItem.Type.CHESTPLATE) == 2, "接口给的 0 阶单价、份额（护甲破坏者按它扣）");
        runConfig(values.toBuilder().shares(List.of(0), List.of(0), List.of(0), List.of(0)).build(), () -> {
            Player player = mock(helper, 1.5D, 1.5D);
            ItemStack[] stacks = wear(player, 2);
            Zombie zombie = zombie(helper);
            float seen = damageSeen(player, player.damageSources().mobAttack(zombie), rawFor(helper, 20F));
            helper.assertTrue(Math.abs(seen - 20F) < EPS && mru(stacks[1]) == 8000 && haste(player) == 0, "份额全填 0：不挡、不扣、不触发余流");
        });
        helper.succeed();
    }

    private static ItemStack staged(Item armor, int stage) {
        ItemStack stack = new ItemStack(armor);
        if (stage > 0) {
            Attunement.set(stack, stage, 0);
        }
        return stack;
    }

    // 照原版换装的顺序做：先发事件，再按旧物品去修饰符、按新物品加，然后发一刻 LivingTickEvent
    @GameTest(template = EMPTY)
    public static void mhsLowerStageSwapClamps(GameTestHelper helper) {
        record Swap(String name, EquipmentSlot slot, ItemStack from, ItemStack to, boolean clamps) {
        }
        Item computerChest = ECComputer.armor().get(ArmorItem.Type.CHESTPLATE.ordinal()).get();
        List<Swap> swaps = List.of(
                new Swap("魔力防护胸甲 2 阶 → 0 阶", EquipmentSlot.CHEST, piece(ArmorItem.Type.CHESTPLATE, 2, 0), piece(ArmorItem.Type.CHESTPLATE, 0, 0), true),
                new Swap("魔力防护靴子 1 阶 → 0 阶", EquipmentSlot.FEET, piece(ArmorItem.Type.BOOTS, 1, 0), piece(ArmorItem.Type.BOOTS, 0, 0), true),
                new Swap("魔力防护胸甲 0 阶 → 1 阶", EquipmentSlot.CHEST, piece(ArmorItem.Type.CHESTPLATE, 0, 0), piece(ArmorItem.Type.CHESTPLATE, 1, 0), false),
                new Swap("宅男胸甲 3 阶 → 1 阶", EquipmentSlot.CHEST, staged(computerChest, 3), staged(computerChest, 1), true),
                new Swap("风之胸甲 2 阶 → 空手", EquipmentSlot.CHEST, staged(ECWindGear.WIND_CHESTPLATE.get(), 2), ItemStack.EMPTY, true),
                new Swap("审判庭胸甲 1 阶 → 铁胸甲", EquipmentSlot.CHEST, staged(ECInquisitorium.INQUISITORIUM_CHESTPLATE.get(), 1),
                        new ItemStack(Items.IRON_CHESTPLATE), true));
        for (Swap swap : swaps) {
            Player player = mock(helper, 1.5D, 1.5D);
            player.setItemSlot(swap.slot(), swap.from());
            applyModifiers(player, swap.from());
            float before = player.getMaxHealth();
            player.setHealth(before);
            NeoForge.EVENT_BUS.post(new LivingEquipmentChangeEvent(player, swap.slot(), swap.from(), swap.to()));
            player.getAttributes().removeAttributeModifiers(modifiers(swap.from(), swap.slot()));
            if (!swap.to().isEmpty()) {
                player.getAttributes().addTransientAttributeModifiers(modifiers(swap.to(), swap.slot()));
            }
            player.setItemSlot(swap.slot(), swap.to());
            float after = player.getMaxHealth();
            helper.assertTrue(swap.clamps() ? after < before : after >= before, swap.name() + "：上限应" + (swap.clamps() ? "变小" : "不变小") + "（前提），实际 "
                    + before + " → " + after);
            helper.assertTrue(ArmorTakeoffClamp.pendingForTest(player) == swap.clamps(), swap.name() + "：" + (swap.clamps() ? "应" : "不该") + "记下要夹生命");
            NeoForge.EVENT_BUS.post(new EntityTickEvent.Pre(player));
            float want = swap.clamps() ? after : before;
            helper.assertTrue(player.getHealth() == want, swap.name() + "：下一刻生命应是 " + want + "，实际 " + player.getHealth());
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void mhsTakeoffClampEndToEnd(GameTestHelper helper) {
        Husk mhs = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(1, 1, 1));
        Husk wind = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(3, 1, 3));
        ItemStack chest = piece(ArmorItem.Type.CHESTPLATE, 2, 0);
        mhs.setItemSlot(EquipmentSlot.CHEST, chest);
        wind.setItemSlot(EquipmentSlot.CHEST, staged(ECWindGear.WIND_CHESTPLATE.get(), 2));
        double health = AttunementConfig.healthPerStage();
        float mhsBase = (float) mhs.getAttributeBaseValue(Attributes.MAX_HEALTH);
        float windBase = (float) wind.getAttributeBaseValue(Attributes.MAX_HEALTH);
        float mhsFull = mhsBase + (float) (ECGear.MHSConfig.values().maxHealth() + 2 * health);
        float mhsStageZero = mhsBase + (float) ECGear.MHSConfig.values().maxHealth();
        helper.startSequence()
                .thenExecuteAfter(2, () -> {
                    helper.assertTrue(mhs.getMaxHealth() == mhsFull && wind.getMaxHealth() == windBase + (float) (2 * health),
                            "穿上后的上限（前提），实际 " + mhs.getMaxHealth() + " / " + wind.getMaxHealth());
                    mhs.setHealth(mhs.getMaxHealth());
                    wind.setHealth(wind.getMaxHealth());
                    ECCapabilities.mruItem(chest).ifPresent(handler -> handler.setMRU(800));
                })
                .thenExecuteAfter(3, () -> {
                    helper.assertTrue(mhs.getItemBySlot(EquipmentSlot.CHEST) == chest && mhs.getHealth() == mhsFull,
                            "同一件只改了 NBT，不算脱下，生命应还是 " + mhsFull + "，实际 " + mhs.getHealth());
                    mhs.setItemSlot(EquipmentSlot.CHEST, piece(ArmorItem.Type.CHESTPLATE, 0, 0));
                    wind.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                })
                .thenExecuteAfter(3, () -> {
                    helper.assertTrue(mhs.getMaxHealth() == mhsStageZero && mhs.getHealth() == mhsStageZero,
                            "换成 0 阶的：夹到 " + mhsStageZero + "，实际 " + mhs.getHealth() + " / " + mhs.getMaxHealth());
                    helper.assertTrue(wind.getMaxHealth() == windBase && wind.getHealth() == windBase,
                            "脱掉风之胸甲：夹到 " + windBase + "，实际 " + wind.getHealth() + " / " + wind.getMaxHealth());
                })
                .thenSucceed();
    }

    // 没电的照常掉耐久：不然没电反倒比有电划算
    @GameTest(template = EMPTY)
    public static void mhsArmorDestroyerWearsByCharge(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        ItemStack chest = piece(ArmorItem.Type.CHESTPLATE, 0, 0);
        ItemStack legs = piece(ArmorItem.Type.LEGGINGS, 0, 1000);
        ItemStack boots = new ItemStack(ECVoidArmor.VOID_BOOTS.get());
        player.setItemSlot(EquipmentSlot.CHEST, chest);
        player.setItemSlot(EquipmentSlot.LEGS, legs);
        player.setItemSlot(EquipmentSlot.FEET, boots);
        ArmorDestroyerEntity.wear(player);
        helper.assertTrue(chest.getDamageValue() == ArmorDestroyerEntity.WEAR && mru(chest) == 0,
                "没电的魔力防护胸甲照常掉 5 点耐久，实际耐久损耗 " + chest.getDamageValue());
        helper.assertTrue(mru(legs) == 1000 - ArmorDestroyerEntity.WEAR * 100 && legs.getDamageValue() == 0,
                "有电的魔力防护护腿扣 500 MRU、不掉耐久，实际 " + mru(legs) + " / " + legs.getDamageValue());
        helper.assertTrue(boots.getDamageValue() == 0 && mru(boots) == 0, "没电的虚空靴子穿在玩家身上照旧不掉耐久");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void mhsEmptyCapacityList(GameTestHelper helper) {
        Player player = mock(helper, 1.5D, 1.5D);
        Zombie zombie = zombie(helper);
        runConfig(ECGear.MHSConfig.DEFAULTS.toBuilder().maxMru(List.of()).build(), () -> {
            helper.assertTrue(ECGear.MHSConfig.maxMru(0) == 0 && ECGear.MHSConfig.maxMru(2) == 0, "空列表各阶容量 0");
            ItemStack[] stacks = wear(player, 2);
            for (ItemStack stack : stacks) {
                helper.assertTrue(max(stack) == 0 && mru(stack) == 0, "空列表：容量 0、存不进电，实际 " + mru(stack) + " / " + max(stack));
            }
            float seen = damageSeen(player, player.damageSources().mobAttack(zombie), rawFor(helper, 20F));
            helper.assertTrue(Math.abs(seen - 20F) < EPS, "没电不挡，实际 " + seen);
            DamageSource sample = ArmorCharge.samplePhysical(helper.getLevel());
            helper.assertTrue(sample != null && ArmorCharge.fullChargeHits(stacks[1], sample) == ArmorCharge.NOT_SHIELDED, "满电约挡：当不挡");
        });
        helper.succeed();
    }

    // 手册同调章的修理提示、装备章魔力防护的修理段照这个写，改了要一起改
    @GameTest(template = EMPTY)
    public static void mhsRepairKeepsStageOnlyOnAnvil(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        ItemStack attuned = piece(ArmorItem.Type.CHESTPLATE, 2, 0);
        attuned.setDamageValue(600);
        ItemStack plain = piece(ArmorItem.Type.CHESTPLATE, 0, 0);
        plain.setDamageValue(300);

        helper.assertTrue(repairRecipe(helper, attuned, plain).isEmpty(), "魔力防护胸甲不进工作台修理配方");
        GrindstoneMenu armorStone = grindstone(player, attuned, plain);
        helper.assertTrue(armorStone.getSlot(2).getItem().isEmpty(), "魔力防护胸甲砂轮合不了");
        ItemStack anvilledArmor = anvil(player, attuned, plain);
        helper.assertTrue(Attunement.stage(anvilledArmor) == 2 && anvilledArmor.getDamageValue() < 600, "铁砧：魔力防护留左边那件的阶、修了耐久，实际阶 "
                + Attunement.stage(anvilledArmor) + "、耐久损耗 " + anvilledArmor.getDamageValue());

        // 余烬元素剑、裁决之刃没有耐久，工作台修理配方本来就不收；同调物品没有哪件会被工作台合修丢阶
        ItemStack sword = new ItemStack(ECEmberForge.FORGED_ELEMENTAL_SWORD.get());
        Attunement.set(sword, 2, 0);
        ItemStack plainSword = new ItemStack(ECEmberForge.FORGED_ELEMENTAL_SWORD.get());
        helper.assertTrue(!sword.isDamageableItem() && repairRecipe(helper, sword, plainSword).isEmpty(), "余烬元素剑不进工作台修理配方");
        ItemStack blade = new ItemStack(ECEmberForge.VERDICT_BLADE.get());
        Attunement.set(blade, 2, 0);
        helper.assertTrue(repairRecipe(helper, blade, new ItemStack(ECEmberForge.VERDICT_BLADE.get())).isEmpty(), "裁决之刃不进工作台修理配方");
        helper.succeed();
    }

    private static CraftingContainer grid(ItemStack first, ItemStack second) {
        CraftingContainer grid = new TransientCraftingContainer(new DummyMenu(), 3, 3);
        grid.setItem(0, first.copy());
        grid.setItem(1, second.copy());
        return grid;
    }

    private static Optional<CraftingRecipe> repairRecipe(GameTestHelper helper, ItemStack first, ItemStack second) {
        return helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid(first, second).asCraftInput(), helper.getLevel())
                .map(RecipeHolder::value);
    }

    private static GrindstoneMenu grindstone(Player player, ItemStack top, ItemStack bottom) {
        GrindstoneMenu menu = new GrindstoneMenu(0, player.getInventory());
        menu.getSlot(0).set(top.copy());
        menu.getSlot(1).set(bottom.copy());
        return menu;
    }

    private static ItemStack anvil(Player player, ItemStack left, ItemStack right) {
        AnvilMenu menu = new AnvilMenu(0, player.getInventory());
        menu.getSlot(0).set(left.copy());
        menu.getSlot(1).set(right.copy());
        menu.createResult();
        return menu.getSlot(2).getItem();
    }

    /** TransientCraftingContainer 要一个菜单通知格子变化，测试里用个空的 */
    private static final class DummyMenu extends AbstractContainerMenu {
        DummyMenu() {
            super(null, 0);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }
}
