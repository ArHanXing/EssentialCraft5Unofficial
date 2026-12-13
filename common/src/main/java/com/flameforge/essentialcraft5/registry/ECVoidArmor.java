package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.api.HoannaWard;
import com.flameforge.essentialcraft5.api.MRUResistance;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.VoidArmorEvents;
import com.flameforge.essentialcraft5.item.VoidArmorItem;
import com.flameforge.essentialcraft5.item.armor.ArmorBonus;
import com.flameforge.essentialcraft5.item.armor.ECArmorItem;
import com.flameforge.essentialcraft5.item.armor.ECArmorMaterial;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.Tags;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 护甲、韧性、击退抗性、每件最大生命是服务端配置 general.void_armor，默认下界合金套的两倍、每件 +20 生命（原作只有胸甲有）。
// 挡伤害、闪避、减摔、饱食、相位和全套「虚空回击」在 item/VoidArmorEvents；存电、单价、MRU 抗性、穿着不掉耐久在 VoidArmorItem。
// 新旧注册名：{helm,chest,legs,boots}_void → void_{helmet,chestplate,leggings,boots}。
// 配方第二行中间放同部位的魔力防护，附魔不带过来，同原作；头盔经 tools/tags/ecvoidarmor.json 进 essentialcraft5:mru_vision。
public final class ECVoidArmor {

    // 护甲、韧性、击退抗性写的是 Config 的默认值：实际属性由 VoidArmorItem 按配置给，这三个数只给原版按材料取值的地方（生物挑装备时比 getDefense()）
    public static final ECArmorMaterial MATERIAL = ECArmorMaterial.builder("void")
            .durability(2048, 6144, 4096, 2048)
            .defense(6, 16, 12, 6)
            .enchantability(40)
            .toughness(6F)
            .knockbackResistance(0.2F)
            .build();

    // 原作移速 +0.075（ADDITION）；登高原作是每 tick 写 stepHeight，这里 +0.6 到 1.2 格
    public static final ArmorBonus BOOTS_BONUS = ArmorBonus.of()
            .add(() -> Attributes.MOVEMENT_SPEED, 0.075D, AttributeModifier.Operation.ADDITION)
            .add(ForgeMod.STEP_HEIGHT_ADDITION, 0.6D, AttributeModifier.Operation.ADDITION);

    public static final RegistryObject<VoidArmorItem> VOID_HELMET = armor("void_helmet", ArmorItem.Type.HELMET, ArmorBonus.none(),
            Tags.Items.ARMORS_HELMETS);
    public static final RegistryObject<VoidArmorItem> VOID_CHESTPLATE = armor("void_chestplate", ArmorItem.Type.CHESTPLATE, ArmorBonus.none(),
            Tags.Items.ARMORS_CHESTPLATES);
    public static final RegistryObject<VoidArmorItem> VOID_LEGGINGS = armor("void_leggings", ArmorItem.Type.LEGGINGS, ArmorBonus.none(),
            Tags.Items.ARMORS_LEGGINGS);
    public static final RegistryObject<VoidArmorItem> VOID_BOOTS = armor("void_boots", ArmorItem.Type.BOOTS, BOOTS_BONUS,
            Tags.Items.ARMORS_BOOTS);

    private ECVoidArmor() {
    }

    public static void init() {
        ECConfig.general(Config::define);
        HoannaWard.register(VoidArmorEvents::hoannaWard);
        MRUResistance.registerMultiplier(VoidArmorItem::radiationMultiplier);
    }

    public static List<RegistryObject<VoidArmorItem>> all() {
        return List.of(VOID_HELMET, VOID_CHESTPLATE, VOID_LEGGINGS, VOID_BOOTS);
    }

    private static RegistryObject<VoidArmorItem> armor(String name, ArmorItem.Type type, ArmorBonus bonus, TagKey<Item> forgeTag) {
        return ECItems.register(name, () -> new VoidArmorItem(type, new Item.Properties(), bonus),
                ECArmorItem.icon3d("item/misc/voidplating").tags(forgeTag));
    }

    // 属性改了，已经穿在身上的要换一次装才更新：原版只在装备变化时重算属性
    // MRU 容量和单价每次现读，改了立刻生效；容量改小时存量按新容量截断着读
    public static final class Config {

        public record Values(double helmet, double chestplate, double leggings, double boots,
                             double toughness, double knockbackResistance, double maxHealth) {

            public double armor(ArmorItem.Type type) {
                return switch (type) {
                    case HELMET -> helmet;
                    case CHESTPLATE -> chestplate;
                    case LEGGINGS -> leggings;
                    case BOOTS -> boots;
                };
            }
        }

        // 下界合金套（3 / 8 / 6 / 3、韧性 3、击退抗性 0.1）的两倍，每件 +20 生命
        public static final Values DEFAULTS = new Values(6D, 16D, 12D, 6D, 6D, 0.2D, 20D);

        // 原作是 5 000 / 800，胸甲自己的电挡不了 18 点以上的一下，等于没有电池；想要旧手感的把这两项改回去
        public record Shield(int maxMru, int mruPerDamage) {

            public Shield {
                maxMru = Math.max(1, maxMru);
                mruPerDamage = Math.max(0, mruPerDamage);
            }
        }

        public static final Shield SHIELD_DEFAULTS = new Shield(50_000, 400);

        private static ForgeConfigSpec.DoubleValue armorHelmet;
        private static ForgeConfigSpec.DoubleValue armorChestplate;
        private static ForgeConfigSpec.DoubleValue armorLeggings;
        private static ForgeConfigSpec.DoubleValue armorBoots;
        private static ForgeConfigSpec.DoubleValue toughness;
        private static ForgeConfigSpec.DoubleValue knockbackResistance;
        private static ForgeConfigSpec.DoubleValue maxHealth;
        private static ForgeConfigSpec.IntValue maxMru;
        private static ForgeConfigSpec.IntValue mruPerDamage;
        @Nullable
        private static volatile Values testOverride;
        @Nullable
        private static volatile Shield shieldOverride;

        private Config() {
        }

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.comment("Void armor: attribute values (always on, charged or not). Pieces already worn update after being taken off and put on again.",
                    "虚空套装的属性（有没有电都一样）。改了以后，已经穿在身上的要脱下再穿一次才更新").push("void_armor");
            armorHelmet = builder.comment("Armor points of the helmet (vanilla caps a player's total armor at 30).",
                            "头盔的护甲值（原版玩家的总护甲最多算 30）")
                    .defineInRange("armor_helmet", DEFAULTS.helmet(), 0D, 30D);
            armorChestplate = builder.comment("Armor points of the chestplate.", "胸甲的护甲值")
                    .defineInRange("armor_chestplate", DEFAULTS.chestplate(), 0D, 30D);
            armorLeggings = builder.comment("Armor points of the leggings.", "护腿的护甲值")
                    .defineInRange("armor_leggings", DEFAULTS.leggings(), 0D, 30D);
            armorBoots = builder.comment("Armor points of the boots.", "靴子的护甲值")
                    .defineInRange("armor_boots", DEFAULTS.boots(), 0D, 30D);
            toughness = builder.comment("Armor toughness of each piece (vanilla caps the total at 20).",
                            "每件的盔甲韧性（原版总韧性最多算 20）")
                    .defineInRange("toughness", DEFAULTS.toughness(), 0D, 20D);
            knockbackResistance = builder.comment("Knockback resistance of each piece (0 to 1; 1 = immune).",
                            "每件的击退抗性（0~1，1 = 完全不被击退）")
                    .defineInRange("knockback_resistance", DEFAULTS.knockbackResistance(), 0D, 1D);
            maxHealth = builder.comment("Extra max health of each piece, in health points (2 = one heart).",
                            "每件加的最大生命（生命值，2 = 一颗心）")
                    .defineInRange("max_health", DEFAULTS.maxHealth(), 0D, 1024D);
            maxMru = builder.comment("MRU stored by each piece at attunement stage 0 (doubled from stage 1). The original mod stored 5000.",
                            "0 阶每件存多少 MRU（同调 1 阶起翻倍）。原作是 5000")
                    .defineInRange("max_mru", SHIELD_DEFAULTS.maxMru(), 1, 100_000_000);
            mruPerDamage = builder.comment("MRU spent per point of physical damage a charged piece blocks (each piece counts at least 1 point; "
                                    + "attunement stage 3 lowers it to 7/8). 0 = blocking costs nothing while the piece holds any MRU. The original mod used 800.",
                            "有电的一件每挡下 1 点物理伤害花多少 MRU（每件至少按 1 点算；同调 3 阶起降到 7/8）。0 = 只要这件有电就白挡。原作是 800")
                    .defineInRange("mru_per_damage", SHIELD_DEFAULTS.mruPerDamage(), 0, 1_000_000);
            builder.pop();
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
                    ECConfig.get(toughness), ECConfig.get(knockbackResistance), ECConfig.get(maxHealth));
        }

        // 同一段同步代码里设、测、置回
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }

        public static Shield shield() {
            Shield override = shieldOverride;
            if (override != null) {
                return override;
            }
            if (maxMru == null) {
                return SHIELD_DEFAULTS;
            }
            return new Shield(ECConfig.get(maxMru), ECConfig.get(mruPerDamage));
        }

        // 同一段同步代码里设、测、置回
        public static void setShieldTestOverrides(@Nullable Shield values) {
            shieldOverride = values;
        }
    }
}
