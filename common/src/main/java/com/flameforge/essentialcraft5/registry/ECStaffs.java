package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.ElementalTier;
import com.flameforge.essentialcraft5.item.MagicalShieldItem;
import com.flameforge.essentialcraft5.item.MagmaticStaffItem;
import com.flameforge.essentialcraft5.item.MagnetizingStaffItem;
import com.flameforge.essentialcraft5.item.MatrixTraits;
import com.flameforge.essentialcraft5.item.MatrixWeaponItem;
import com.flameforge.essentialcraft5.item.SpikyShieldItem;
import com.flameforge.essentialcraft5.item.StaffOfLifeItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.registries.RegistryObject;

// 新旧注册名：genitem:4 → magical_golden_orb，其余八件按驼峰转下划线（magmaticStaff → magmatic_staff）。
// 改世界的两根法杖：岩浆法杖先问破坏事件、放行才扣费；生命法杖点中那格走完整的放置事件，周围 11×11 只催作物且逐格问权限。
// 磁化法杖只拉看得见的、不拉别人的掉落物、每次有上限；生命法杖右键生物走 StaffOfLifeInteractEvents，抢在生物自己的右键之前。
// 早期武器改的是回报不是门槛：混沌之叉攻击 12、攻速 2.0，配方里那块永恒物质吃一颗下界之星，回报要对得上。
public final class ECStaffs {

    public static final RegistryObject<Item> MAGICAL_GOLDEN_ORB = ECItems.register("magical_golden_orb",
            () -> new Item(new Item.Properties()), ItemSpec.generated("item/misc/magicalgoldenorb"));

    public static final RegistryObject<MagmaticStaffItem> MAGMATIC_STAFF = ECItems.register("magmatic_staff",
            () -> new MagmaticStaffItem(new Item.Properties().stacksTo(1)), ItemSpec.handheld("item/tools/magmaticwand"));

    public static final RegistryObject<MagnetizingStaffItem> MAGNETIZING_STAFF = ECItems.register("magnetizing_staff",
            () -> new MagnetizingStaffItem(new Item.Properties().stacksTo(1)), ItemSpec.handheld("item/tools/magnetizingstaff"));

    public static final RegistryObject<StaffOfLifeItem> STAFF_OF_LIFE = ECItems.register("staff_of_life",
            () -> new StaffOfLifeItem(new Item.Properties().stacksTo(1)), ItemSpec.handheld("item/tools/staffoflife"));

    public static final RegistryObject<MagicalShieldItem> MAGICAL_SHIELD = ECItems.register("magical_shield",
            () -> new MagicalShieldItem(new Item.Properties().stacksTo(1)), ItemSpec.handheld("item/tools/magicalshield"));

    public static final RegistryObject<SpikyShieldItem> SPIKY_SHIELD = ECItems.register("spiky_shield",
            () -> new SpikyShieldItem(new Item.Properties().stacksTo(1)), ItemSpec.handheld("item/tools/spikyshield"));

    // 原作攻击 +6、速度 −2.4，现在要攻击 12、攻速 2.0：1.20 的剑参数还要加元素材料的攻击加成 5 和空手的 1，所以传 6；攻速修正 −2
    public static final RegistryObject<MatrixWeaponItem> CHAOS_FORK = weapon("chaos_fork", 6, MatrixWeaponItem.CHAOS_FORK_SPEED, MatrixWeaponItem.Bonus.CHAOS, "chaosfork");
    // 原作攻击 +16，元素材料另加 5
    public static final RegistryObject<MatrixWeaponItem> FROZEN_MACE = weapon("frozen_mace", 11, MatrixWeaponItem.ATTACK_SPEED, MatrixWeaponItem.Bonus.FROZEN, "frozenmace");
    // 原作攻击 +12，元素材料另加 5
    public static final RegistryObject<MatrixWeaponItem> HOLY_MACE = weapon("holy_mace", 7, MatrixWeaponItem.ATTACK_SPEED, MatrixWeaponItem.Bonus.NONE, "holymace");

    private ECStaffs() {
    }

    public static void init() {
        ElementalTier.init();
        ECConfig.general(Config::define);
        MatrixTraits.init();
    }

    private static RegistryObject<MatrixWeaponItem> weapon(String name, int attackModifier, float attackSpeed, MatrixWeaponItem.Bonus bonus, String texture) {
        return ECItems.register(name, () -> new MatrixWeaponItem(ElementalTier.ELEMENTAL, attackModifier, attackSpeed, bonus,
                new Item.Properties()), ItemSpec.handheld("item/tools/" + texture));
    }

    // 只放 EC5 定的冷却和上限；原作的数值（MRU 花费、范围）写死在物品类里
    public static final class Config {
        public static final int DEFAULT_LIFE_COOLDOWN = 10;
        public static final int DEFAULT_LIFE_RADIUS = 5;
        public static final int DEFAULT_MAGNET_MAX_ITEMS = 32;
        public static final int DEFAULT_MAGNET_MAX_ORBS = 32;
        public static final int DEFAULT_WEAPON_MAX_LEVEL = 3;
        public static final double DEFAULT_HOLY_MACE_UNDEAD_BONUS = 0.5D;
        public static final double DEFAULT_HOLY_MACE_TRAIT_MULTIPLIER = 2D;

        private static ForgeConfigSpec.IntValue lifeCooldown;
        private static ForgeConfigSpec.IntValue lifeRadius;
        private static ForgeConfigSpec.IntValue magnetMaxItems;
        private static ForgeConfigSpec.IntValue magnetMaxOrbs;
        private static ForgeConfigSpec.IntValue weaponMaxLevel;
        private static ForgeConfigSpec.DoubleValue holyMaceUndeadBonus;
        private static ForgeConfigSpec.DoubleValue holyMaceTraitMultiplier;

        private Config() {
        }

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.comment("Staffs and MRU weapons.", "法杖与武器").push("staffs");
            lifeCooldown = builder.comment("Staff of Life: cooldown after each use, in ticks.", "生命法杖每次使用后的冷却（刻）")
                    .defineInRange("staff_of_life_cooldown", DEFAULT_LIFE_COOLDOWN, 0, 1200);
            lifeRadius = builder.comment("Staff of Life: radius of the crop area around the clicked block (5 = 11x11, the original).",
                            "生命法杖范围催熟的半径（5 即原作的 11×11，最多 121 格）")
                    .defineInRange("staff_of_life_radius", DEFAULT_LIFE_RADIUS, 0, 5);
            magnetMaxItems = builder.comment("Magnetizing Staff: most item entities pulled per pulse (nearest first).",
                            "磁化法杖每次最多拉几个掉落物（近的先）")
                    .defineInRange("magnetizing_max_items", DEFAULT_MAGNET_MAX_ITEMS, 0, 64);
            magnetMaxOrbs = builder.comment("Magnetizing Staff: most experience orbs pulled per pulse (nearest first).",
                            "磁化法杖每次最多拉几个经验球（近的先）")
                    .defineInRange("magnetizing_max_orbs", DEFAULT_MAGNET_MAX_ORBS, 0, 64);
            weaponMaxLevel = builder.comment("Chaos Fork / Frozen Mace: highest level their stacking effects can reach (the original had no cap). "
                                    + "Your Matrix Alignment level (I / II / III) is added on top.",
                            "混沌之叉、冰冻重锤叠加效果的最高等级（原作不封顶）；你的相性级（I / II / III）再加在上面")
                    .defineInRange("weapon_max_effect_level", DEFAULT_WEAPON_MAX_LEVEL, 1, 10);
            holyMaceUndeadBonus = builder.comment("Holy Mace: extra damage against undead mobs (0.5 = +50%).", "神圣重锤打亡灵多打多少（0.5 = +50%）")
                    .defineInRange("holy_mace_undead_bonus", DEFAULT_HOLY_MACE_UNDEAD_BONUS, 0D, 10D);
            holyMaceTraitMultiplier = builder.comment("Holy Mace: its Matrix Trait is this many times as strong as other weapons'.",
                            "神圣重锤的矩阵特性是别的武器的几倍")
                    .defineInRange("holy_mace_trait_multiplier", DEFAULT_HOLY_MACE_TRAIT_MULTIPLIER, 0D, 10D);
            builder.pop();
        }

        public static int lifeCooldown() {
            return lifeCooldown == null ? DEFAULT_LIFE_COOLDOWN : ECConfig.get(lifeCooldown);
        }

        public static int lifeRadius() {
            return lifeRadius == null ? DEFAULT_LIFE_RADIUS : ECConfig.get(lifeRadius);
        }

        public static int magnetMaxItems() {
            return magnetMaxItems == null ? DEFAULT_MAGNET_MAX_ITEMS : ECConfig.get(magnetMaxItems);
        }

        public static int magnetMaxOrbs() {
            return magnetMaxOrbs == null ? DEFAULT_MAGNET_MAX_ORBS : ECConfig.get(magnetMaxOrbs);
        }

        public static int weaponMaxLevel() {
            return weaponMaxLevel == null ? DEFAULT_WEAPON_MAX_LEVEL : ECConfig.get(weaponMaxLevel);
        }

        public static double holyMaceUndeadBonus() {
            return holyMaceUndeadBonus == null ? DEFAULT_HOLY_MACE_UNDEAD_BONUS : ECConfig.get(holyMaceUndeadBonus);
        }

        public static double holyMaceTraitMultiplier() {
            return holyMaceTraitMultiplier == null ? DEFAULT_HOLY_MACE_TRAIT_MULTIPLIER : ECConfig.get(holyMaceTraitMultiplier);
        }
    }
}
