package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.WindArmorItem;
import com.flameforge.essentialcraft5.item.WindAxeItem;
import com.flameforge.essentialcraft5.item.WindGearEvents;
import com.flameforge.essentialcraft5.item.WindHoeItem;
import com.flameforge.essentialcraft5.item.WindPickaxeItem;
import com.flameforge.essentialcraft5.item.WindShovelItem;
import com.flameforge.essentialcraft5.item.WindSwordItem;
import com.flameforge.essentialcraft5.item.WindTier;
import com.flameforge.essentialcraft5.item.WindToolForms;
import com.flameforge.essentialcraft5.item.armor.ArmorBonus;
import com.flameforge.essentialcraft5.item.armor.ArmorLook;
import com.flameforge.essentialcraft5.item.armor.ECArmorMaterial;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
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

// 风之工具攻击照 ECGear 的换算（1.12 原版公式 → 1.20 构造参数）；锄不加攻击、攻速 +3，同 1.12 ItemHoe；斧修了原作把效率 15 当攻速传的 bug。
// 镐、斧、锹、锄打中生物不扣耐久，同原作；护甲值头 4、胸 10、腿 7、靴 4（原作 0）；全套不加风之好感系数，会变相降低 3 500 的门槛。
// 和原作不同：五个形态共用一份耐久，只有附魔和铁砧累计惩罚按形态分开；换形态在开始挖方块时两端一起换，锄打中生物也变剑。
// 疾跑、顺风是临时修饰符（固定 UUID），服务端每刻按状态补上或摘掉，不靠换装事件：同调写盘改了 NBT 也不会摘掉或叠两层。
public final class ECWindGear {

    // 每件 2.5：全套 25 护甲 + 10 韧性在每档伤害下都比下界合金挨得少
    public static final float ARMOR_TOUGHNESS = 2.5F;

    public static final ECArmorMaterial WIND_ARMOR_MATERIAL = ECArmorMaterial.builder("wind")
            .durability(624, 1248, 936, 624)
            .defense(4, 10, 7, 4)
            .toughness(ARMOR_TOUGHNESS)
            .enchantability(40)
            .sound(() -> SoundEvents.ARMOR_EQUIP_GENERIC)
            .build();

    private static final ArmorLook WIND_ARMOR_LOOK = ArmorLook.vanilla("special/armor/wind_layer_1", "special/armor/wind_layer_2");

    public static final double CHESTPLATE_SPEED = 0.075D;
    /** 靴子登高（玩家基础 0.6，合计 1.2） */
    public static final double BOOTS_STEP_HEIGHT = 0.6D;

    public static final RegistryObject<WindPickaxeItem> WIND_ELEMENTAL_PICKAXE = ECItems.register("wind_elemental_pickaxe",
            () -> new WindPickaxeItem(WindTier.WIND, 1, -2.8F, new Item.Properties()),
            ItemSpec.handheld("item/tools/wind_pickaxe").tags(ItemTags.PICKAXES, ItemTags.CLUSTER_MAX_HARVESTABLES));
    public static final RegistryObject<WindAxeItem> WIND_ELEMENTAL_AXE = ECItems.register("wind_elemental_axe",
            () -> new WindAxeItem(WindTier.WIND, 5F, -3F, new Item.Properties()),
            ItemSpec.handheld("item/tools/wind_axe").tags(ItemTags.AXES));
    public static final RegistryObject<WindShovelItem> WIND_ELEMENTAL_SHOVEL = ECItems.register("wind_elemental_shovel",
            () -> new WindShovelItem(WindTier.WIND, 1.5F, -3F, new Item.Properties()),
            ItemSpec.handheld("item/tools/wind_shovel").tags(ItemTags.SHOVELS));
    public static final RegistryObject<WindHoeItem> WIND_ELEMENTAL_HOE = ECItems.register("wind_elemental_hoe",
            () -> new WindHoeItem(WindTier.WIND, -6, 3F, new Item.Properties()),
            ItemSpec.handheld("item/tools/wind_hoe").tags(ItemTags.HOES));
    public static final RegistryObject<WindSwordItem> WIND_ELEMENTAL_SWORD = ECItems.register("wind_elemental_sword",
            () -> new WindSwordItem(WindTier.WIND, 3, -2.4F, new Item.Properties()),
            ItemSpec.handheld("item/tools/wind_sword").tags(ItemTags.SWORDS));

    public static final RegistryObject<WindArmorItem> WIND_HELMET = armor("wind_helmet", ArmorItem.Type.HELMET,
            ArmorBonus.none(), Tags.Items.ARMORS_HELMETS);
    public static final RegistryObject<WindArmorItem> WIND_CHESTPLATE = armor("wind_chestplate", ArmorItem.Type.CHESTPLATE,
            ArmorBonus.of().add(() -> Attributes.MOVEMENT_SPEED, CHESTPLATE_SPEED, AttributeModifier.Operation.ADDITION), Tags.Items.ARMORS_CHESTPLATES);
    public static final RegistryObject<WindArmorItem> WIND_LEGGINGS = armor("wind_leggings", ArmorItem.Type.LEGGINGS,
            ArmorBonus.none(), Tags.Items.ARMORS_LEGGINGS);
    public static final RegistryObject<WindArmorItem> WIND_BOOTS = armor("wind_boots", ArmorItem.Type.BOOTS,
            ArmorBonus.of().add(ForgeMod.STEP_HEIGHT_ADDITION, BOOTS_STEP_HEIGHT, AttributeModifier.Operation.ADDITION), Tags.Items.ARMORS_BOOTS);

    private ECWindGear() {
    }

    public static void init() {
        ECConfig.general(Config::define);
    }

    private static RegistryObject<WindArmorItem> armor(String name, ArmorItem.Type type, ArmorBonus bonus, TagKey<Item> forgeTag) {
        return ECItems.register(name, () -> new WindArmorItem(WIND_ARMOR_MATERIAL, type, new Item.Properties(), WIND_ARMOR_LOOK, bonus),
                ItemSpec.generated("item/armor/" + name).tags(forgeTag));
    }

    // SERVER 配置会同步给客户端，客户端的空中跳读的是服务器的值
    // 按阶的两项是列表：第 i 项 = 全套 i 阶，列表比阶数短时后面的阶沿用最后一项，空列表按默认
    // GameTest 用 setTestOverrides，不许用 ConfigValue.set：配置自动存盘，文件监视器会把 set 进去的值冲掉
    public static final class Config {

        public record Values(boolean deflect, List<Integer> deflectCooldownTicks, List<Integer> airJumps, double airJumpVelocity,
                             double fallDamageMultiplier, double sprintSpeedBonus, int tailwindTicks, double tailwindSpeedBonus,
                             double tailwindAttackSpeedBonus) {

            public Values {
                deflectCooldownTicks = List.copyOf(deflectCooldownTicks);
                airJumps = List.copyOf(airJumps);
            }

            public int deflectCooldown(int stage) {
                return Math.max(0, at(deflectCooldownTicks, stage, DEFAULT_DEFLECT_COOLDOWN));
            }

            public int airJumps(int stage) {
                return airJumpVelocity <= 0D ? 0 : Math.max(0, at(airJumps, stage, DEFAULT_AIR_JUMPS));
            }

            private static int at(List<Integer> values, int stage, List<Integer> fallback) {
                List<Integer> list = values.isEmpty() ? fallback : values;
                return list.get(Math.max(0, Math.min(stage, list.size() - 1)));
            }
        }

        public static final List<Integer> DEFAULT_DEFLECT_COOLDOWN = List.of(120, 80, 80, 40);
        public static final List<Integer> DEFAULT_AIR_JUMPS = List.of(1, 1, 2, 2);
        public static final Values DEFAULTS = new Values(true, DEFAULT_DEFLECT_COOLDOWN, DEFAULT_AIR_JUMPS, 0.5D, 0.25D, 0.1D, 20, 0.2D, 0.1D);

        private static ForgeConfigSpec.BooleanValue deflect;
        private static ForgeConfigSpec.ConfigValue<List<? extends Number>> deflectCooldownTicks;
        private static ForgeConfigSpec.ConfigValue<List<? extends Number>> airJumps;
        private static ForgeConfigSpec.DoubleValue airJumpVelocity;
        private static ForgeConfigSpec.DoubleValue fallDamageMultiplier;
        private static ForgeConfigSpec.DoubleValue sprintSpeedBonus;
        private static ForgeConfigSpec.IntValue tailwindTicks;
        private static ForgeConfigSpec.DoubleValue tailwindSpeedBonus;
        private static ForgeConfigSpec.DoubleValue tailwindAttackSpeedBonus;
        @Nullable
        private static volatile Values testOverride;

        private Config() {
        }

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.comment("Wind Armor full set (Windwalk). Stage lists: entry i is for a full set at attunement stage i (the lowest of the four pieces).",
                    "风之护甲全套效果（御风）。按阶的列表：第 i 项对应全套 i 阶（四件里最低的阶）").push("wind_armor");
            deflect = builder.comment("A full set lets projectiles from others pass through you, one every deflect_cooldown_ticks.",
                            "全套时别人射来的弹射物每隔 deflect_cooldown_ticks 有一颗从身上穿过去")
                    .define("deflect", DEFAULTS.deflect());
            deflectCooldownTicks = builder.comment("Ticks after a deflection during which new projectiles hit you normally, by full-set stage (20 = 1 second). "
                                    + "With the wind pact's Wind Deflection as well, the shorter of the two is halved.",
                            "按全套阶：偏开一颗以后多少刻内新来的照常命中（20 = 1 秒）。身上同时有风之契约的「风之偏转」时，取两者较短的再减半")
                    .defineList("deflect_cooldown_ticks", DEFAULT_DEFLECT_COOLDOWN, o -> o instanceof Number n && n.intValue() >= 0 && n.intValue() <= 1200);
            airJumps = builder.comment("Extra jumps in midair, by full-set stage. This is a list: write [0] to turn them off (a bare 0 is not a list and is replaced "
                                    + "with the default). More jumps keep players in the air longer; with allow-flight=false, vanilla kicks anyone off the ground "
                                    + "for 80 ticks (4 seconds, falling counts) for flying.",
                            "按全套阶：离地以后在空中能再跳几次。这是列表，要关掉写 [0]（只写一个 0 不是列表，会被换回默认值）。"
                                    + "次数越多，人在空中停得越久；服务器 allow-flight=false 时，原版对连续离地满 80 刻（4 秒，下落也算）的人按飞行踢出")
                    .defineList("air_jumps", DEFAULT_AIR_JUMPS, o -> o instanceof Number n && n.intValue() >= 0 && n.intValue() <= 5);
            airJumpVelocity = builder.comment("Upward speed of a midair jump (a normal jump is 0.42; 0 = off). The client moves itself, so if an anti-cheat "
                                    + "kicks players for it, set this to 0 and only the fall damage reduction stays. Faster jumps keep players in the air longer "
                                    + "(see air_jumps for vanilla's 80-tick flying kick).",
                            "空中跳的竖直速度（原版起跳 0.42；0 = 关掉）。空中跳是客户端自己改速度，服务器上的反作弊因此踢人时填 0，只留减摔。"
                                    + "速度越大，人在空中停得越久（原版 80 刻的飞行踢人见 air_jumps）")
                    .defineInRange("air_jump_velocity", DEFAULTS.airJumpVelocity(), 0D, 1D);
            fallDamageMultiplier = builder.comment("Fall damage multiplier with a full set (applied on top of other multipliers).", "全套时摔落伤害乘的倍数（乘在别的倍数上）")
                    .defineInRange("fall_damage_multiplier", DEFAULTS.fallDamageMultiplier(), 0D, 1D);
            sprintSpeedBonus = builder.comment("Extra movement speed while sprinting, full set at stage 2 or higher (0.1 = +10%).", "全套 2 阶起疾跑时多出的移速（0.1 = +10%）")
                    .defineInRange("sprint_speed_bonus", DEFAULTS.sprintSpeedBonus(), 0D, 2D);
            tailwindTicks = builder.comment("Ticks of Tailwind after a deflection, full set at stage 3 (0 = off).", "全套 3 阶起偏开一颗以后「顺风」持续几刻（0 = 关掉）")
                    .defineInRange("tailwind_ticks", DEFAULTS.tailwindTicks(), 0, 1200);
            tailwindSpeedBonus = builder.comment("Movement speed bonus during Tailwind (0.2 = +20%).", "顺风时的移速加成（0.2 = +20%）")
                    .defineInRange("tailwind_speed_bonus", DEFAULTS.tailwindSpeedBonus(), 0D, 2D);
            tailwindAttackSpeedBonus = builder.comment("Attack speed bonus during Tailwind (0.1 = +10%).", "顺风时的攻速加成（0.1 = +10%）")
                    .defineInRange("tailwind_attack_speed_bonus", DEFAULTS.tailwindAttackSpeedBonus(), 0D, 2D);
            builder.pop();
        }

        public static Values values() {
            Values override = testOverride;
            if (override != null) {
                return override;
            }
            if (deflect == null) {
                return DEFAULTS;
            }
            return new Values(ECConfig.get(deflect), ints(ECConfig.getValue(deflectCooldownTicks)), ints(ECConfig.getValue(airJumps)),
                    ECConfig.get(airJumpVelocity), ECConfig.get(fallDamageMultiplier), ECConfig.get(sprintSpeedBonus), ECConfig.get(tailwindTicks),
                    ECConfig.get(tailwindSpeedBonus), ECConfig.get(tailwindAttackSpeedBonus));
        }

        /** TOML 里的整数可能读成 Long，统一转成 Integer */
        private static List<Integer> ints(List<? extends Number> values) {
            return values.stream().map(Number::intValue).toList();
        }

        // 同一段同步代码里设、测、置回
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }
}
