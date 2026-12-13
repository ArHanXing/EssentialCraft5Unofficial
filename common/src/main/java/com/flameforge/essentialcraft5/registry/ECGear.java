package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.datagen.ECItemModelProvider;
import com.flameforge.essentialcraft5.item.ElementalTier;
import com.flameforge.essentialcraft5.item.MHSArmorItem;
import com.flameforge.essentialcraft5.item.MRUCUContainerItem;
import com.flameforge.essentialcraft5.item.MRUMoverItem;
import com.flameforge.essentialcraft5.item.MRUMoverT2Item;
import com.flameforge.essentialcraft5.item.MRUPresenceSpawnEggItem;
import com.flameforge.essentialcraft5.item.MagicMonocleItem;
import com.flameforge.essentialcraft5.item.armor.ArmorParts;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.model.generators.ItemModelBuilder;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// elemental_pick 等 → elemental_pickaxe 等，weak_ 同样；entityEgg:0 → mru_presence_spawn_egg。
// helm_magic 等四件 → mhs_helmet / chestplate / leggings / boots；mruMover_t2 → mru_mover_t2；mru_vision 标签成员写在标签文件里。
// 工具攻击数值照 1.12 原版公式换算过来，结果和原作一样；斧修了原作的 bug，见 axe。
// 魔力防护的属性由服务端配置 general.mhs_armor 给，挨打以后的余流、脱下夹回生命在 item/MHSArmorEvents。
public final class ECGear {

    public static final TagKey<Block> NEEDS_ELEMENTAL_TOOL = ElementalTier.ELEMENTAL.getTag();

    public static final DeferredItem<PickaxeItem> ELEMENTAL_PICKAXE = pickaxe("elemental_pickaxe", ElementalTier.ELEMENTAL, "elemental_pickaxe");
    public static final DeferredItem<AxeItem> ELEMENTAL_AXE = axe("elemental_axe", ElementalTier.ELEMENTAL, "elemental_axe");
    public static final DeferredItem<ShovelItem> ELEMENTAL_SHOVEL = shovel("elemental_shovel", ElementalTier.ELEMENTAL, "elemental_shovel");
    public static final DeferredItem<HoeItem> ELEMENTAL_HOE = hoe("elemental_hoe", ElementalTier.ELEMENTAL, -5, 2F, "elemental_hoe");
    public static final DeferredItem<SwordItem> ELEMENTAL_SWORD = sword("elemental_sword", ElementalTier.ELEMENTAL, "elemental_sword");

    public static final DeferredItem<PickaxeItem> WEAK_ELEMENTAL_PICKAXE = pickaxe("weak_elemental_pickaxe", ElementalTier.WEAKENED, "weak_pickaxe");
    public static final DeferredItem<AxeItem> WEAK_ELEMENTAL_AXE = axe("weak_elemental_axe", ElementalTier.WEAKENED, "weak_axe");
    public static final DeferredItem<ShovelItem> WEAK_ELEMENTAL_SHOVEL = shovel("weak_elemental_shovel", ElementalTier.WEAKENED, "weak_shovel");
    // 原作 1.12 锄不加攻击；hoe() 的攻击参数是整数，取 −2，加弱化材料的攻击加成 3（原作 2.5）合计 +1，攻击力 2
    public static final DeferredItem<HoeItem> WEAK_ELEMENTAL_HOE = hoe("weak_elemental_hoe", ElementalTier.WEAKENED, -2, -0.5F, "weak_hoe");
    public static final DeferredItem<SwordItem> WEAK_ELEMENTAL_SWORD = sword("weak_elemental_sword", ElementalTier.WEAKENED, "weak_sword");

    public static final DeferredItem<MHSArmorItem> MHS_HELMET = armor("mhs_helmet", ArmorItem.Type.HELMET, ItemTags.HEAD_ARMOR);
    public static final DeferredItem<MHSArmorItem> MHS_CHESTPLATE = armor("mhs_chestplate", ArmorItem.Type.CHESTPLATE, ItemTags.CHEST_ARMOR);
    public static final DeferredItem<MHSArmorItem> MHS_LEGGINGS = armor("mhs_leggings", ArmorItem.Type.LEGGINGS, ItemTags.LEG_ARMOR);
    public static final DeferredItem<MHSArmorItem> MHS_BOOTS = armor("mhs_boots", ArmorItem.Type.BOOTS, ItemTags.FOOT_ARMOR);

    // 原作耐久 16 从没扣过，不要了；原作 isFull3D，所以用 handheld。
    // head 变换把镜片缩到约 2.6 像素、挪到右眼前帽子层之外，是按原版 translateToHead 的坐标系算的，改了要进游戏看一眼
    public static final DeferredItem<MagicMonocleItem> MAGIC_MONOCLE = ECItems.register("magic_monocle",
            () -> new MagicMonocleItem(new Item.Properties().stacksTo(1)),
            ItemSpec.of((provider, item) -> provider.handheld(item, "item/tools/magicmonocle")
                    .transforms()
                    .transform(ItemDisplayContext.HEAD).rotation(0F, 180F, 0F).translation(5.3F, -2.9F, -7.6F).scale(0.6F).end()
                    .end()));

    // 原作耐久 256 × 6
    public static final DeferredItem<MRUMoverT2Item> MRU_MOVER_T2 = ECItems.register("mru_mover_t2",
            () -> new MRUMoverT2Item(new Item.Properties().durability(256 * 6)),
            ItemSpec.of((provider, item) -> {
                ItemModelBuilder active = provider.withExistingParent("mru_mover_t2_active", provider.mcLoc("item/handheld"))
                        .texture("layer0", provider.tex("item/tools/mru_mover_t2_active"));
                provider.handheld(item, "item/tools/mru_mover_t2")
                        .override().predicate(MRUMoverItem.ACTIVE_PREDICATE, 1F).model(active).end();
            }));

    // EC5 新增。不怕火：扔进岩浆不会连带把聚集体烧掉
    public static final DeferredItem<MRUCUContainerItem> MRUCU_CONTAINER = ECItems.register("mrucu_container",
            () -> new MRUCUContainerItem(new Item.Properties().stacksTo(1).fireResistant()),
            ItemSpec.of((provider, item) -> {
                ItemModelBuilder filled = provider.withExistingParent("mrucu_container_filled", provider.mcLoc("item/generated"))
                        .texture("layer0", provider.tex("item/tools/mrucu_container"))
                        .texture("layer1", provider.tex("item/tools/mrucu_container_contents"));
                provider.generated(item, "item/tools/mrucu_container")
                        .override().predicate(MRUCUContainerItem.FILLED_PREDICATE, 1F).model(filled).end();
            }));

    public static final DeferredItem<MRUPresenceSpawnEggItem> MRU_PRESENCE_SPAWN_EGG = ECItems.register("mru_presence_spawn_egg",
            () -> new MRUPresenceSpawnEggItem(new Item.Properties()),
            ItemSpec.of((provider, item) -> provider.withExistingParent(provider.name(item), provider.mcLoc("item/template_spawn_egg"))));

    private ECGear() {
    }

    public static void init() {
        ECConfig.general(MRUCUContainerItem.Config::define);
        ECConfig.general(MHSConfig::define);
    }

    // 改了属性以后，穿在身上的要换一次装才更新：原版只在装备变化时重算属性。
    // 容量、份额每次现读：改小时读出来的存量按新容量截，NBT 里的数到下一次写入才截；改回大的，没写过的那件存量照原样回来
    public static final class MHSConfig {

        public record Values(double armorHelmet, double armorChestplate, double armorLeggings, double armorBoots,
                             double toughness, double knockbackResistance, double maxHealth,
                             List<Integer> maxMru, int mruPerDamage,
                             List<Integer> sharesHelmet, List<Integer> sharesChestplate, List<Integer> sharesLeggings, List<Integer> sharesBoots,
                             double dischargePriceMultiplier, int afterflowTicks, int afterflowCooldown) {

            public Values {
                maxMru = List.copyOf(maxMru);
                sharesHelmet = List.copyOf(sharesHelmet);
                sharesChestplate = List.copyOf(sharesChestplate);
                sharesLeggings = List.copyOf(sharesLeggings);
                sharesBoots = List.copyOf(sharesBoots);
            }

            public double armor(ArmorItem.Type type) {
                return switch (type) {
                    case HELMET -> armorHelmet;
                    case CHESTPLATE -> armorChestplate;
                    case LEGGINGS -> armorLeggings;
                    case BOOTS -> armorBoots;
                    case BODY -> 0;
                };
            }

            public int maxMru(int stage) {
                return pick(maxMru, stage, 0, Integer.MAX_VALUE);
            }

            public int share(ArmorItem.Type type, int stage) {
                List<Integer> list = switch (type) {
                    case HELMET -> sharesHelmet;
                    case CHESTPLATE -> sharesChestplate;
                    case LEGGINGS -> sharesLeggings;
                    case BOOTS -> sharesBoots;
                    case BODY -> throw new IllegalArgumentException(type.name());
                };
                return pick(list, stage, 0, MAX_SHARE);
            }

            public int totalShare(int stage) {
                int total = 0;
                for (ArmorItem.Type type : ArmorParts.player()) {
                    total += share(type, stage);
                }
                return total;
            }

            public Builder toBuilder() {
                return new Builder(this);
            }
        }

        public static final class Builder {
            private double armorHelmet;
            private double armorChestplate;
            private double armorLeggings;
            private double armorBoots;
            private double toughness;
            private double knockbackResistance;
            private double maxHealth;
            private List<Integer> maxMru;
            private int mruPerDamage;
            private List<Integer> sharesHelmet;
            private List<Integer> sharesChestplate;
            private List<Integer> sharesLeggings;
            private List<Integer> sharesBoots;
            private double dischargePriceMultiplier;
            private int afterflowTicks;
            private int afterflowCooldown;

            private Builder(Values v) {
                armorHelmet = v.armorHelmet();
                armorChestplate = v.armorChestplate();
                armorLeggings = v.armorLeggings();
                armorBoots = v.armorBoots();
                toughness = v.toughness();
                knockbackResistance = v.knockbackResistance();
                maxHealth = v.maxHealth();
                maxMru = v.maxMru();
                mruPerDamage = v.mruPerDamage();
                sharesHelmet = v.sharesHelmet();
                sharesChestplate = v.sharesChestplate();
                sharesLeggings = v.sharesLeggings();
                sharesBoots = v.sharesBoots();
                dischargePriceMultiplier = v.dischargePriceMultiplier();
                afterflowTicks = v.afterflowTicks();
                afterflowCooldown = v.afterflowCooldown();
            }

            public Builder stats(double helmet, double chestplate, double leggings, double boots, double toughnessValue, double knockback, double health) {
                armorHelmet = helmet;
                armorChestplate = chestplate;
                armorLeggings = leggings;
                armorBoots = boots;
                toughness = toughnessValue;
                knockbackResistance = knockback;
                maxHealth = health;
                return this;
            }

            public Builder maxMru(List<Integer> value) {
                maxMru = value;
                return this;
            }

            public Builder mruPerDamage(int value) {
                mruPerDamage = value;
                return this;
            }

            public Builder shares(List<Integer> helmet, List<Integer> chestplate, List<Integer> leggings, List<Integer> boots) {
                sharesHelmet = helmet;
                sharesChestplate = chestplate;
                sharesLeggings = leggings;
                sharesBoots = boots;
                return this;
            }

            public Builder dischargePriceMultiplier(double value) {
                dischargePriceMultiplier = value;
                return this;
            }

            public Builder afterflow(int ticks, int cooldown) {
                afterflowTicks = ticks;
                afterflowCooldown = cooldown;
                return this;
            }

            public Values build() {
                return new Values(armorHelmet, armorChestplate, armorLeggings, armorBoots, toughness, knockbackResistance, maxHealth,
                        maxMru, mruPerDamage, sharesHelmet, sharesChestplate, sharesLeggings, sharesBoots,
                        dischargePriceMultiplier, afterflowTicks, afterflowCooldown);
            }
        }

        // 四件合计到 20 就是整下挡掉，同 MRUShield.TOTAL_SHARES
        public static final int MAX_SHARE = 20;

        // 护甲 3 / 8 / 6 / 3 同钻石；份额合计 0 阶 25%、1 阶 35%、2 阶 45%
        public static final Values DEFAULTS = new Values(3D, 8D, 6D, 3D, 2D, 0D, 2D,
                List.of(2000, 4000, 8000), 100,
                List.of(1, 2, 2), List.of(2, 3, 4), List.of(1, 1, 2), List.of(1, 1, 1),
                1D, 40, 200);

        private static ModConfigSpec.DoubleValue armorHelmet;
        private static ModConfigSpec.DoubleValue armorChestplate;
        private static ModConfigSpec.DoubleValue armorLeggings;
        private static ModConfigSpec.DoubleValue armorBoots;
        private static ModConfigSpec.DoubleValue toughness;
        private static ModConfigSpec.DoubleValue knockbackResistance;
        private static ModConfigSpec.DoubleValue maxHealth;
        private static ModConfigSpec.ConfigValue<List<? extends Number>> maxMru;
        private static ModConfigSpec.IntValue mruPerDamage;
        private static ModConfigSpec.ConfigValue<List<? extends Number>> sharesHelmet;
        private static ModConfigSpec.ConfigValue<List<? extends Number>> sharesChestplate;
        private static ModConfigSpec.ConfigValue<List<? extends Number>> sharesLeggings;
        private static ModConfigSpec.ConfigValue<List<? extends Number>> sharesBoots;
        private static ModConfigSpec.DoubleValue dischargePriceMultiplier;
        private static ModConfigSpec.IntValue afterflowTicks;
        private static ModConfigSpec.IntValue afterflowCooldown;
        @Nullable
        private static volatile Values testOverride;

        private MHSConfig() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.comment("Magical Hazmat Suit (MHS): attributes, the MRU each piece holds, Matrix Buffer (the MRU shield) and Afterflow. "
                            + "Lists are per attunement stage, stage 0 first (stages past the end use the last entry). "
                            + "Attribute changes reach pieces already worn after taking them off and putting them on again.",
                    "魔力防护：属性、每件自带的 MRU、矩阵缓冲（MRU 护盾）和余流。列表按同调阶排，从 0 阶起（超出的阶按最后一项）。"
                            + "改了属性以后，已经穿在身上的要脱下再穿一次才更新").push("mhs_armor");
            armorHelmet = builder.comment("Armor points of the helmet.", "头盔的护甲值")
                    .defineInRange("armor_helmet", DEFAULTS.armorHelmet(), 0D, 30D);
            armorChestplate = builder.comment("Armor points of the chestplate.", "胸甲的护甲值")
                    .defineInRange("armor_chestplate", DEFAULTS.armorChestplate(), 0D, 30D);
            armorLeggings = builder.comment("Armor points of the leggings.", "护腿的护甲值")
                    .defineInRange("armor_leggings", DEFAULTS.armorLeggings(), 0D, 30D);
            armorBoots = builder.comment("Armor points of the boots.", "靴子的护甲值")
                    .defineInRange("armor_boots", DEFAULTS.armorBoots(), 0D, 30D);
            toughness = builder.comment("Armor toughness of each piece (vanilla caps the total at 20).", "每件的盔甲韧性（原版总韧性最多算 20）")
                    .defineInRange("toughness", DEFAULTS.toughness(), 0D, 20D);
            knockbackResistance = builder.comment("Knockback resistance of each piece (0 to 1; 1 = immune).", "每件的击退抗性（0~1，1 = 完全不被击退）")
                    .defineInRange("knockback_resistance", DEFAULTS.knockbackResistance(), 0D, 1D);
            maxHealth = builder.comment("Extra max health of each piece, in health points (2 = one heart).", "每件加的最大生命（生命值，2 = 一颗心）")
                    .defineInRange("max_health", DEFAULTS.maxHealth(), 0D, 1024D);
            maxMru = builder.comment("MRU each piece holds, per attunement stage. The pieces are not MRU storages: nothing else draws power from them.",
                            "每件自带多少 MRU，按同调阶。不是储存物品：别的东西不会从它们身上取电")
                    .defineList("max_mru", DEFAULTS.maxMru(), o -> o instanceof Number n && n.longValue() >= 0L && n.longValue() <= 100_000_000L);
            mruPerDamage = builder.comment("Matrix Buffer: MRU spent per point of damage a charged piece blocks (each piece counts at least 1 point).",
                            "矩阵缓冲：有电的一件每挡下 1 点伤害花多少 MRU（每件至少按 1 点算）")
                    .defineInRange("mru_per_damage", DEFAULTS.mruPerDamage(), 0, 1_000_000);
            sharesHelmet = defineShares(builder, "shares_helmet", "helmet", "头盔", DEFAULTS.sharesHelmet());
            sharesChestplate = defineShares(builder, "shares_chestplate", "chestplate", "胸甲", DEFAULTS.sharesChestplate());
            sharesLeggings = defineShares(builder, "shares_leggings", "leggings", "护腿", DEFAULTS.sharesLeggings());
            sharesBoots = defineShares(builder, "shares_boots", "boots", "靴子", DEFAULTS.sharesBoots());
            dischargePriceMultiplier = builder.comment("Attunement stage 2+: MRU discharge damage from a non-player attacker is blocked too, at this many times the cost per point.",
                            "同调 2 阶起：也挡非玩家攻击者打来的 MRU 放电，每点单价乘这么多")
                    .defineInRange("discharge_price_multiplier", DEFAULTS.dischargePriceMultiplier(), 0D, 1000D);
            afterflowTicks = builder.comment("Afterflow (all four pieces at stage 1+): ticks of Haste I after the shield blocks part of a hit (0 = off). "
                                    + "Scaled by general.attunement.pvp_effect_scale when the attacker is a player.",
                            "余流（四件都到 1 阶）：护盾挡下一下后给几刻急迫 I（0 = 不给）。攻击者是玩家时乘 general.attunement.pvp_effect_scale")
                    .defineInRange("afterflow_ticks", DEFAULTS.afterflowTicks(), 0, 72_000);
            afterflowCooldown = builder.comment("Afterflow: minimum ticks between two triggers.", "余流：两次之间至少隔多少刻")
                    .defineInRange("afterflow_cooldown", DEFAULTS.afterflowCooldown(), 0, 72_000);
            builder.pop();
        }

        private static ModConfigSpec.ConfigValue<List<? extends Number>> defineShares(ModConfigSpec.Builder builder, String key, String en, String zh,
                                                                                        List<Integer> defaults) {
            return builder.comment("Matrix Buffer: share of each hit the " + en + " blocks while charged, in twentieths, per attunement stage "
                                    + "(four pieces adding up to 20 block the whole hit).",
                            "矩阵缓冲：有电时" + zh + "挡下每一下的几份（二十分之几），按同调阶（四件合计 20 就是整下挡掉）")
                    .defineList(key, defaults, o -> o instanceof Number n && n.longValue() >= 0L && n.longValue() <= MAX_SHARE);
        }

        public static Values values() {
            Values override = testOverride;
            if (override != null) {
                return override;
            }
            if (armorHelmet == null) {
                return DEFAULTS;
            }
            return new Values(ECConfig.get(armorHelmet), ECConfig.get(armorChestplate), ECConfig.get(armorLeggings), ECConfig.get(armorBoots),
                    ECConfig.get(toughness), ECConfig.get(knockbackResistance), ECConfig.get(maxHealth),
                    ints(maxMru, DEFAULTS.maxMru()), ECConfig.get(mruPerDamage),
                    ints(sharesHelmet, DEFAULTS.sharesHelmet()), ints(sharesChestplate, DEFAULTS.sharesChestplate()),
                    ints(sharesLeggings, DEFAULTS.sharesLeggings()), ints(sharesBoots, DEFAULTS.sharesBoots()),
                    ECConfig.get(dischargePriceMultiplier), ECConfig.get(afterflowTicks), ECConfig.get(afterflowCooldown));
        }

        // 物品的 MRU 能力每读一次存量都要问它，所以不建整套 Values，只读这一项
        public static int maxMru(int stage) {
            Values override = testOverride;
            if (override != null) {
                return override.maxMru(stage);
            }
            if (maxMru == null) {
                return DEFAULTS.maxMru(stage);
            }
            return pick(ints(maxMru, DEFAULTS.maxMru()), stage, 0, Integer.MAX_VALUE);
        }

        /** 列表配置按 Number 读（TOML 里写整数时会是 Long） */
        private static List<Integer> ints(ModConfigSpec.ConfigValue<List<? extends Number>> value, List<Integer> fallback) {
            List<? extends Number> raw;
            try {
                raw = ECConfig.getValue(value);
            } catch (IllegalStateException e) {
                return fallback;
            }
            List<Integer> out = new ArrayList<>(raw.size());
            for (Number n : raw) {
                out.add((int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, n.longValue())));
            }
            return out;
        }

        static int pick(List<Integer> list, int stage, int min, int max) {
            if (list.isEmpty()) {
                return 0;
            }
            int value = list.get(Math.max(0, Math.min(list.size() - 1, stage)));
            return Math.max(min, Math.min(max, value));
        }

        // 只给 GameTest，null 回到配置；同一段同步代码里设、测、置回，跨刻的测试在最后一步置回
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }

    /** 原作 ItemPickaxeEC → 1.12 ItemPickaxe：攻击 1 + 材料加成，速度 −2.8 */
    private static DeferredItem<PickaxeItem> pickaxe(String name, ElementalTier tier, String texture) {
        return ECItems.register(name, () -> new PickaxeItem(tier, new Item.Properties().attributes(PickaxeItem.createAttributes(tier, 1F, -2.8F))),
                ItemSpec.handheld("item/tools/" + texture).tags(ItemTags.PICKAXES, ItemTags.CLUSTER_MAX_HARVESTABLES));
    }

    // 原作把材料的攻击 5 当伤害、把挖掘效率 15 当攻击速度传给了 1.12 ItemAxe，攻速 19、秒伤远超同材料的剑，显然传错了参数。
    // 这里照原版钻石 / 下界合金斧：伤害 +5（再加材料加成）、速度 −3.0
    private static DeferredItem<AxeItem> axe(String name, ElementalTier tier, String texture) {
        return ECItems.register(name, () -> new AxeItem(tier, new Item.Properties().attributes(AxeItem.createAttributes(tier, 5F, -3F))),
                ItemSpec.handheld("item/tools/" + texture).tags(ItemTags.AXES));
    }

    /** 原作 ItemShovelEC → 1.12 ItemSpade：攻击 1.5 + 材料加成，速度 −3.0 */
    private static DeferredItem<ShovelItem> shovel(String name, ElementalTier tier, String texture) {
        return ECItems.register(name, () -> new ShovelItem(tier, new Item.Properties().attributes(ShovelItem.createAttributes(tier, 1.5F, -3F))),
                ItemSpec.handheld("item/tools/" + texture).tags(ItemTags.SHOVELS));
    }

    /** 原作 ItemHoeEC → 1.12 ItemHoe：不加攻击，攻击速度 = 材料攻击加成 − 3 */
    private static DeferredItem<HoeItem> hoe(String name, ElementalTier tier, int attackModifier, float speed, String texture) {
        return ECItems.register(name, () -> new HoeItem(tier, new Item.Properties().attributes(HoeItem.createAttributes(tier, attackModifier, speed))),
                ItemSpec.handheld("item/tools/" + texture).tags(ItemTags.HOES));
    }

    /** 原作 ItemSwordEC → 1.12 ItemSword：攻击 3 + 材料加成，速度 −2.4 */
    private static DeferredItem<SwordItem> sword(String name, ElementalTier tier, String texture) {
        return ECItems.register(name, () -> new SwordItem(tier, new Item.Properties().attributes(SwordItem.createAttributes(tier, 3, -2.4F))),
                ItemSpec.handheld("item/tools/" + texture).tags(ItemTags.SWORDS));
    }

    // 显示变换照原版方块，原作 ArmorRenderer 用的就是 DEFAULT_BLOCK；粒子贴图借魔力板，盔甲贴图不在图集里
    private static DeferredItem<MHSArmorItem> armor(String name, ArmorItem.Type type, TagKey<Item> forgeTag) {
        return ECItems.register(name, () -> new MHSArmorItem(type, new Item.Properties()),
                ItemSpec.of(ECGear::builtinArmorModel).tags(forgeTag));
    }

    private static void builtinArmorModel(ECItemModelProvider provider, Item item) {
        provider.getBuilder(provider.name(item))
                .parent(new ModelFile.UncheckedModelFile("builtin/entity"))
                .texture("particle", provider.tex("item/misc/magicplate"))
                .transforms()
                .transform(ItemDisplayContext.GUI).rotation(30F, 225F, 0F).scale(0.625F).end()
                .transform(ItemDisplayContext.GROUND).translation(0F, 3F, 0F).scale(0.25F).end()
                .transform(ItemDisplayContext.FIXED).scale(0.5F).end()
                .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND).rotation(75F, 45F, 0F).translation(0F, 2.5F, 0F).scale(0.375F).end()
                .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND).rotation(0F, 45F, 0F).scale(0.4F).end()
                .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND).rotation(0F, 225F, 0F).scale(0.4F).end()
                .end();
    }
}
