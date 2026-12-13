package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.InquisitoriumBeaconBlock;
import com.flameforge.essentialcraft5.blockentity.InquisitoriumBeaconBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.entity.InquisitoriumSentinelEntity;
import com.flameforge.essentialcraft5.item.InquisitoriumArmorItem;
import com.flameforge.essentialcraft5.item.InquisitoriumChipItem;
import com.flameforge.essentialcraft5.item.InquisitoriumCoordinatesItem;
import com.flameforge.essentialcraft5.item.armor.ECArmorItem;
import com.flameforge.essentialcraft5.item.armor.ECArmorMaterial;
import com.flameforge.essentialcraft5.mru.MRUBalance;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.CopyCustomDataFunction;
import net.minecraft.world.level.storage.loot.predicates.ExplosionCondition;
import net.minecraft.world.level.storage.loot.providers.nbt.ContextNbtProvider;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 套装原作靠 ISpecialArmor 每件吸收 10 / 25，四件 160%，穿三件就满耐久全免；这里改用原版护甲属性，全套夹到原版上限 30 / 20。
// 原作没有配方也不在战利品里，这里生存可得：四件各要 1 个审判庭芯片，不要 MRU，是给不想养电的人的一套重甲。
// 第十九章接原作研究书的伏笔：全息投影必掉故障核心，辐射仓解出审判庭坐标，做成信标在暗影腐化之地夜里召出哨兵。
// 由 ECHologram.init() 一起接线，init() 只生效一次。
public final class ECInquisitorium {

    // 耐久系数 64、附魔 60 照原作；护甲值、韧性、击退抗性写的是 Config 的默认值，
    // 属性由 InquisitoriumArmorItem 按配置给，这三个数只给原版按材料取值的地方。
    public static final ECArmorMaterial MATERIAL = ECArmorMaterial.builder("inquisitorium")
            .durability(5120, 15360, 10240, 5120)
            .defense(10, 10, 10, 10)
            .enchantability(60)
            .toughness(5F)
            .knockbackResistance(0.2F)
            .build();

    public static final DeferredItem<InquisitoriumArmorItem> INQUISITORIUM_HELMET = armor("inquisitorium_helmet", ArmorItem.Type.HELMET,
            ItemTags.HEAD_ARMOR);
    public static final DeferredItem<InquisitoriumArmorItem> INQUISITORIUM_CHESTPLATE = armor("inquisitorium_chestplate",
            ArmorItem.Type.CHESTPLATE, ItemTags.CHEST_ARMOR);
    public static final DeferredItem<InquisitoriumArmorItem> INQUISITORIUM_LEGGINGS = armor("inquisitorium_leggings",
            ArmorItem.Type.LEGGINGS, ItemTags.LEG_ARMOR);
    public static final DeferredItem<InquisitoriumArmorItem> INQUISITORIUM_BOOTS = armor("inquisitorium_boots", ArmorItem.Type.BOOTS,
            ItemTags.FOOT_ARMOR);

    public static final TagKey<Biome> INQUISITORIUM_SITES = TagKey.create(Registries.BIOME, EssentialCraft5.id("inquisitorium_sites"));

    // 叠 1：每份坐标不同
    public static final DeferredItem<InquisitoriumCoordinatesItem> INQUISITORIUM_COORDINATES = ECItems.register("inquisitorium_coordinates",
            () -> new InquisitoriumCoordinatesItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)),
            ItemSpec.generated("item/misc/inquisitorium_coordinates"));

    public static final DeferredItem<InquisitoriumChipItem> INQUISITORIUM_CHIP = ECItems.register("inquisitorium_chip",
            () -> new InquisitoriumChipItem(new Item.Properties().rarity(Rarity.EPIC)),
            ItemSpec.generated("item/misc/inquisitorium_chip"));

    // 空手也掉自己，同全息投影台；做它时的坐标存在方块实体里，挖下来经掉落表的 copy_custom_data 带回物品的自有数据，放下时读回
    public static final DeferredBlock<InquisitoriumBeaconBlock> INQUISITORIUM_BEACON = ECBlocks.register("inquisitorium_beacon",
            () -> new InquisitoriumBeaconBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .sound(SoundType.STONE)
                    .lightLevel(state -> InquisitoriumBeaconBlock.LIGHT)
                    .strength(1F, ECBlocks.legacyResistance(1F, 1F, true))),
            BlockSpec.of((provider, block) -> provider.simpleBlockWithItem(block,
                    provider.models().slab(provider.name(block), provider.tex("block/inquisitorium_beacon_side"),
                            provider.tex("block/inquisitorium_beacon_top"), provider.tex("block/inquisitorium_beacon_top"))))
                    .loot((loot, block) -> {
                        CopyCustomDataFunction.Builder copy = CopyCustomDataFunction.copyData(ContextNbtProvider.BLOCK_ENTITY);
                        for (String key : InquisitoriumCoordinatesItem.KEYS) {
                            copy.copy(key, key);
                        }
                        loot.table(block, LootTable.lootTable().withPool(LootPool.lootPool()
                                .setRolls(ConstantValue.exactly(1F))
                                .when(ExplosionCondition.survivesExplosion())
                                .add(LootItem.lootTableItem(block).apply(copy))));
                    })
                    .item(block -> new InquisitoriumBeaconBlock.BeaconItem(block, new Item.Properties().stacksTo(1).rarity(Rarity.RARE))));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InquisitoriumBeaconBlockEntity>> INQUISITORIUM_BEACON_BE =
            ECBlockEntities.type("inquisitorium_beacon", InquisitoriumBeaconBlockEntity::new, INQUISITORIUM_BEACON);

    // 只从审判庭信标来；刷怪蛋只放创造栏，刷怪笼出来的一律取消（entity/HologramEvents 按 instanceof 认）
    public static final DeferredHolder<EntityType<?>, EntityType<InquisitoriumSentinelEntity>> INQUISITORIUM_SENTINEL = ECEntities.register("inquisitorium_sentinel",
            EntityType.Builder.<InquisitoriumSentinelEntity>of(InquisitoriumSentinelEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F).fireImmune().clientTrackingRange(5).updateInterval(3));

    /** 蛋壳取暗紫，斑点取品红（和哨兵的换色一致） */
    public static final int SENTINEL_EGG_BACKGROUND = 0x22102E;
    public static final int SENTINEL_EGG_HIGHLIGHT = 0xE040FF;

    public static final DeferredItem<ECEntities.SpawnEgg> INQUISITORIUM_SENTINEL_SPAWN_EGG =
            ECEntities.spawnEgg("inquisitorium_sentinel_spawn_egg", INQUISITORIUM_SENTINEL, SENTINEL_EGG_BACKGROUND, SENTINEL_EGG_HIGHLIGHT);

    public static final String ADVANCEMENT_CRITERION = "awarded_by_code";
    public static final ResourceLocation ADVANCEMENT_DECODED = EssentialCraft5.id("guide/inquisitorium/decoded");
    public static final ResourceLocation ADVANCEMENT_ARRIVED = EssentialCraft5.id("guide/inquisitorium/arrived");
    public static final ResourceLocation ADVANCEMENT_SENTINEL = EssentialCraft5.id("main/inquisitorium");

    private static boolean initialized;

    private ECInquisitorium() {
    }

    // 重复调用只生效一次
    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ECConfig.general(Config::define);
        ECConfig.general(Rules::define);
        ECEntities.attributes(INQUISITORIUM_SENTINEL, InquisitoriumSentinelEntity::createAttributes);
    }

    public static List<DeferredItem<InquisitoriumArmorItem>> all() {
        return List.of(INQUISITORIUM_HELMET, INQUISITORIUM_CHESTPLATE, INQUISITORIUM_LEGGINGS, INQUISITORIUM_BOOTS);
    }

    private static DeferredItem<InquisitoriumArmorItem> armor(String name, ArmorItem.Type type, TagKey<Item> forgeTag) {
        return ECItems.register(name, () -> new InquisitoriumArmorItem(type, new Item.Properties().rarity(Rarity.EPIC)),
                ECArmorItem.icon3d("item/misc/mithrilineplate").tags(forgeTag));
    }

    // 属性改了以后已经穿在身上的要换一次装才更新（原版只在装备变化时重算属性）；审判庭之律和同调阶的数每次用到时现读。
    // GameTest 用 setTestOverrides、setLawTestOverrides、setAttunedTestOverrides，不碰真配置。
    public static final class Config {

        public record Values(double armor, double toughness, double knockbackResistance, double chestHealth, double bootsSpeed) {
        }

        // 胸甲 +30 生命、靴子 +0.1 移速照原作
        public static final Values DEFAULTS = new Values(10D, 5D, 0.2D, 30D, 0.1D);

        private static ModConfigSpec.DoubleValue armor;
        private static ModConfigSpec.DoubleValue toughness;
        private static ModConfigSpec.DoubleValue knockbackResistance;
        private static ModConfigSpec.DoubleValue chestHealth;
        private static ModConfigSpec.DoubleValue bootsSpeed;
        @Nullable
        private static volatile Values testOverride;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.comment("Inquisitorium armor: attribute values. Pieces already worn update after being taken off and put on again.",
                    "审判庭套装的属性。改了以后，已经穿在身上的要脱下再穿一次才更新").push("inquisitorium_armor");
            armor = builder.comment("Armor points of each piece (vanilla caps a player's total armor at 30).",
                            "每件的护甲值（原版玩家的总护甲最多算 30）")
                    .defineInRange("armor", DEFAULTS.armor(), 0D, 30D);
            toughness = builder.comment("Armor toughness of each piece (vanilla caps the total at 20).", "每件的盔甲韧性（原版总韧性最多算 20）")
                    .defineInRange("toughness", DEFAULTS.toughness(), 0D, 20D);
            knockbackResistance = builder.comment("Knockback resistance of each piece (0 to 1; 1 = immune).",
                            "每件的击退抗性（0~1，1 = 完全不被击退）")
                    .defineInRange("knockback_resistance", DEFAULTS.knockbackResistance(), 0D, 1D);
            chestHealth = builder.comment("Extra max health of the chestplate, in health points (2 = one heart; 30 = original).",
                            "胸甲加的最大生命（生命值，2 = 一颗心；原作 30）")
                    .defineInRange("chest_health", DEFAULTS.chestHealth(), 0D, 1024D);
            bootsSpeed = builder.comment("Movement speed added by the boots (a player walks at 0.1; 0.1 = original).",
                            "靴子加的移速（玩家走路是 0.1；原作 0.1）")
                    .defineInRange("boots_speed", DEFAULTS.bootsSpeed(), 0D, 1D);
            defineLaw(builder);
            defineAttuned(builder);
            builder.pop();
        }

        // 减伤都写成减掉几成，填 0 时这一条不起作用；不掉耐久只管穿在玩家身上的，别的生物穿着照常掉
        public record Law(boolean keepDurability, double magicResistance, double bossResistance, double edictReduction, double convictionBonus,
                          int convictionTicks, int convictionMaxTargets) {
        }

        public static final Law LAW_DEFAULTS = new Law(true, 0.35D, 0.15D, 0.4D, 0.2D, 200, 8);

        // 几阶起生效是 item/InquisitoriumArmorEvents 里的常量，按四件里最低的阶算
        public record Attuned(double magicResistance, int absolutionCooldown, double convictionBonus, double convictionBossBonus,
                              double bulwarkThreshold, double bulwarkReduction, double piercingResistance, double bulwarkThresholdTop,
                              double bulwarkReductionTop) {
        }

        public static final Attuned ATTUNED_DEFAULTS = new Attuned(0.45D, 200, 0.3D, 0.1D, 0.3D, 0.5D, 0.3D, 0.25D, 0.6D);

        private static ModConfigSpec.BooleanValue keepDurability;
        private static ModConfigSpec.DoubleValue magicResistance;
        private static ModConfigSpec.DoubleValue bossResistance;
        private static ModConfigSpec.DoubleValue edictReduction;
        private static ModConfigSpec.DoubleValue convictionBonus;
        private static ModConfigSpec.IntValue convictionTicks;
        private static ModConfigSpec.IntValue convictionMaxTargets;
        private static ModConfigSpec.DoubleValue attunedMagicResistance;
        private static ModConfigSpec.IntValue absolutionCooldown;
        private static ModConfigSpec.DoubleValue attunedConvictionBonus;
        private static ModConfigSpec.DoubleValue convictionBossBonus;
        private static ModConfigSpec.DoubleValue bulwarkThreshold;
        private static ModConfigSpec.DoubleValue bulwarkReduction;
        private static ModConfigSpec.DoubleValue piercingResistance;
        private static ModConfigSpec.DoubleValue bulwarkThresholdTop;
        private static ModConfigSpec.DoubleValue bulwarkReductionTop;
        @Nullable
        private static volatile Law lawOverride;
        @Nullable
        private static volatile Attuned attunedOverride;

        private static void defineLaw(ModConfigSpec.Builder builder) {
            Law d = LAW_DEFAULTS;
            keepDurability = builder.comment("Pieces worn by a player don't lose durability (other mobs wearing them still wear them down).",
                            "穿在玩家身上不掉耐久（别的生物穿着照常掉）")
                    .define("keep_durability", d.keepDurability());
            magicResistance = builder.comment("No longer read: superseded by general.gear_growth.inquisitorium_armor.magic_resistance (kept so old config files still load).", "已由 general.gear_growth.inquisitorium_armor.magic_resistance 接管，不再读（留着是为了老配置文件照常加载）", "Full set: magic damage from an attacker is reduced by this fraction (with or without bypasses_armor; damage with no attacker, such as corruption, is not reduced; 0 = off).",
                            "全套抗魔：有攻击者的魔法伤害减掉的比例（带不带 bypasses_armor 都算；腐化这类没有攻击者的不减；0 = 不减）")
                    .defineInRange("magic_resistance", d.magicResistance(), 0D, 1D);
            bossResistance = builder.comment("No longer read: superseded by general.gear_growth.inquisitorium_armor.boss_resistance (kept so old config files still load).", "已由 general.gear_growth.inquisitorium_armor.boss_resistance 接管，不再读（留着是为了老配置文件照常加载）", "Full set: damage from an attacker in #c:bosses is reduced by this fraction (0 = off).",
                            "全套首领减伤：攻击者在 #c:bosses 里时减掉的比例（0 = 不减）")
                    .defineInRange("boss_resistance", d.bossResistance(), 0D, 1D);
            edictReduction = builder.comment("No longer read: superseded by general.gear_growth.inquisitorium_armor.edict_reduction (kept so old config files still load).", "已由 general.gear_growth.inquisitorium_armor.edict_reduction 接管，不再读（留着是为了老配置文件照常加载）", "Full set Edict: harmful effects wear off this much sooner (0.4 = they last about 60% as long; 0 = off).",
                            "Effects with infinite duration and effects in the essentialcraft5:unfilterable tag are left alone; to keep Edict off an effect (for example another mod's cooldown made as a harmful effect), add it to that tag (the Matrix Filter module will then let it through too).",
                            "全套律令：有害效果的时长缩短的比例（0.4 = 约剩六成；0 = 不缩）",
                            "无限时长的、essentialcraft5:unfilterable 标签里的效果不缩；不想让律令缩某个效果（比如别的模组做成有害效果的冷却），把它加进这个标签（矩阵过滤模块同样不再拦它）")
                    .defineInRange("edict_reduction", d.edictReduction(), 0D, 0.9D);
            convictionBonus = builder.comment("Full set Conviction: extra damage dealt to a creature you have convicted (against players it is multiplied by general.attunement.pvp_effect_scale; 0 = off).",
                            "全套定罪：打被你定罪的目标多出的伤害比例（对玩家再乘 general.attunement.pvp_effect_scale；0 = 不加）")
                    .defineInRange("conviction_bonus", d.convictionBonus(), 0D, 10D);
            convictionTicks = builder.comment("Full set Conviction: ticks a creature stays convicted after a hit of it lands on you (0 = never convicted).",
                            "全套定罪：活物打实你一下以后被定罪多少刻（0 = 不定罪）")
                    .defineInRange("conviction_ticks", d.convictionTicks(), 0, 72_000);
            convictionMaxTargets = builder.comment("Full set Conviction: most creatures convicted at the same time per player (the one closest to expiring is dropped first; 0 = never convicted).",
                            "全套定罪：每人同时最多定罪几个（满了先挤掉最快到期的；0 = 不定罪）")
                    .defineInRange("conviction_max_targets", d.convictionMaxTargets(), 0, 64);
        }

        private static void defineAttuned(ModConfigSpec.Builder builder) {
            Attuned d = ATTUNED_DEFAULTS;
            attunedMagicResistance = builder.comment("No longer read: superseded by general.gear_growth.inquisitorium_armor.magic_resistance (kept so old config files still load).", "已由 general.gear_growth.inquisitorium_armor.magic_resistance 接管，不再读（留着是为了老配置文件照常加载）", "Attunement stage 1 (all four pieces): magic resistance becomes this fraction.",
                            "同调 1 阶（四件都到）：抗魔换成这个比例")
                    .defineInRange("magic_resistance_stage_1", d.magicResistance(), 0D, 1D);
            absolutionCooldown = builder.comment("Attunement stage 1 Absolution: killing a creature you convicted clears one harmful effect from you, at most once per this many ticks.",
                            "同调 1 阶赦罪：亲手打死被你定罪的目标时清掉自己一个有害效果，这么多刻最多一次")
                    .defineInRange("absolution_cooldown", d.absolutionCooldown(), 0, 72_000);
            attunedConvictionBonus = builder.comment("Attunement stage 2: Conviction's extra damage becomes this fraction.", "同调 2 阶：定罪的增伤换成这个比例")
                    .defineInRange("conviction_bonus_stage_2", d.convictionBonus(), 0D, 10D);
            convictionBossBonus = builder.comment("Attunement stage 2: further extra damage when the convicted target is a boss.",
                            "同调 2 阶：被定罪的是首领时再加的比例")
                    .defineInRange("conviction_boss_bonus_stage_2", d.convictionBossBonus(), 0D, 10D);
            bulwarkThreshold = builder.comment("Attunement stage 3 Bulwark: after armor, the part of a single hit above this fraction of your max health is reduced (hits with an attacker only; absorption hearts are counted as part of the hit).",
                            "0 = every hit with an attacker is reduced by the ratio below; to turn Bulwark off, set bulwark_reduction_stage_3 to 0.",
                            "同调 3 阶壁垒：护甲后单下超过最大生命这个比例的部分才减（只管有攻击者的伤害；黄心吃掉的那截也算在这一下里）",
                            "0 = 有攻击者的每一下都按下面的比例减；要关掉壁垒请把 bulwark_reduction_stage_3 填 0")
                    .defineInRange("bulwark_threshold_stage_3", d.bulwarkThreshold(), 0D, 1D);
            bulwarkReduction = builder.comment("Attunement stage 3 Bulwark: the part above the threshold is reduced by this fraction (0.5 = you take half of it; 0 = off).",
                            "同调 3 阶壁垒：超出门槛的部分减掉的比例（0.5 = 只受一半；0 = 不减）")
                    .defineInRange("bulwark_reduction_stage_3", d.bulwarkReduction(), 0D, 1D);
            piercingResistance = builder.comment("Attunement stage 4: armor-piercing damage that is not magic and has an attacker is reduced by this fraction.",
                            "同调 4 阶：有攻击者、无视护甲、不是魔法的伤害减掉的比例")
                    .defineInRange("piercing_resistance_stage_4", d.piercingResistance(), 0D, 1D);
            bulwarkThresholdTop = builder.comment("Attunement stage 4: Bulwark's threshold becomes this fraction of your max health.",
                            "0 = every hit with an attacker is reduced by bulwark_reduction_stage_4; to turn Bulwark off at stage 4, set that to 0.",
                            "同调 4 阶：壁垒的门槛换成最大生命的这个比例",
                            "0 = 有攻击者的每一下都按 bulwark_reduction_stage_4 减；4 阶要关掉壁垒请把它填 0")
                    .defineInRange("bulwark_threshold_stage_4", d.bulwarkThresholdTop(), 0D, 1D);
            bulwarkReductionTop = builder.comment("Attunement stage 4: the part above Bulwark's threshold is reduced by this fraction (0.6 = you take 40% of it).",
                            "同调 4 阶：超出壁垒门槛的部分减掉的比例（0.6 = 只受四成）")
                    .defineInRange("bulwark_reduction_stage_4", d.bulwarkReductionTop(), 0D, 1D);
        }

        public static Law law() {
            Law override = lawOverride;
            if (override != null) {
                return override;
            }
            if (keepDurability == null) {
                return LAW_DEFAULTS;
            }
            return new Law(ECConfig.get(keepDurability), ECConfig.get(magicResistance), ECConfig.get(bossResistance), ECConfig.get(edictReduction),
                    ECConfig.get(convictionBonus), ECConfig.get(convictionTicks), ECConfig.get(convictionMaxTargets));
        }

        public static Attuned attuned() {
            Attuned override = attunedOverride;
            if (override != null) {
                return override;
            }
            if (attunedMagicResistance == null) {
                return ATTUNED_DEFAULTS;
            }
            return new Attuned(ECConfig.get(attunedMagicResistance), ECConfig.get(absolutionCooldown), ECConfig.get(attunedConvictionBonus),
                    ECConfig.get(convictionBossBonus), ECConfig.get(bulwarkThreshold), ECConfig.get(bulwarkReduction), ECConfig.get(piercingResistance),
                    ECConfig.get(bulwarkThresholdTop), ECConfig.get(bulwarkReductionTop));
        }

        public static void setLawTestOverrides(@Nullable Law values) {
            lawOverride = values;
        }

        public static void setAttunedTestOverrides(@Nullable Attuned values) {
            attunedOverride = values;
        }

        public static Values values() {
            Values override = testOverride;
            if (override != null) {
                return override;
            }
            if (armor == null) {
                return DEFAULTS;
            }
            return new Values(ECConfig.get(armor), ECConfig.get(toughness), ECConfig.get(knockbackResistance), ECConfig.get(chestHealth),
                    ECConfig.get(bootsSpeed));
        }

        /** GameTest 用：整套换成给定的数值，null = 回到配置。同一段同步代码里设、测、置回 */
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }

    // GameTest 用 setTestOverrides 整套换掉，不碰真配置，设、用、置回都在同一段同步代码里
    public static final class Rules {

        public record Values(double maxHealth, double echoRatio, int matrixDamagePerHit, int decodeMru, int decodeTicks, double decodeTolerance,
                             double balanceMin, double balanceMax, int searchRadius, int searchStep, int fallbackDistance, int arriveRadius,
                             List<String> summonDimensions) {

            public Values {
                summonDimensions = List.copyOf(summonDimensions);
            }

            public Values withDecode(int mru, int ticks) {
                return new Values(maxHealth, echoRatio, matrixDamagePerHit, mru, ticks, decodeTolerance, balanceMin, balanceMax, searchRadius,
                        searchStep, fallbackDistance, arriveRadius, summonDimensions);
            }

            public Values withSearch(int radius, int fallback) {
                return new Values(maxHealth, echoRatio, matrixDamagePerHit, decodeMru, decodeTicks, decodeTolerance, balanceMin, balanceMax, radius,
                        searchStep, fallback, arriveRadius, summonDimensions);
            }

            // 混合端自检要在主世界召
            public Values withSummonDimensions(List<String> dimensions) {
                return new Values(maxHealth, echoRatio, matrixDamagePerHit, decodeMru, decodeTicks, decodeTolerance, balanceMin, balanceMax,
                        searchRadius, searchStep, fallbackDistance, arriveRadius, dimensions);
            }

            public Values withSentinel(double health, double echo, int matrixPerHit) {
                return new Values(health, echo, matrixPerHit, decodeMru, decodeTicks, decodeTolerance, balanceMin, balanceMax, searchRadius,
                        searchStep, fallbackDistance, arriveRadius, summonDimensions);
            }
        }

        public static final Values DEFAULTS = new Values(800D, 0.5D, 1000, 5000, 1000, 0.02D, 0.15D, 1.85D, 3000, 64, 1500, 32,
                List.of(ECHoanna.ID.toString()));

        private static ModConfigSpec.DoubleValue maxHealth;
        private static ModConfigSpec.DoubleValue echoRatio;
        private static ModConfigSpec.IntValue matrixDamagePerHit;
        private static ModConfigSpec.IntValue decodeMru;
        private static ModConfigSpec.IntValue decodeTicks;
        private static ModConfigSpec.DoubleValue decodeTolerance;
        private static ModConfigSpec.DoubleValue balanceMin;
        private static ModConfigSpec.DoubleValue balanceMax;
        private static ModConfigSpec.IntValue searchRadius;
        private static ModConfigSpec.IntValue searchStep;
        private static ModConfigSpec.IntValue fallbackDistance;
        private static ModConfigSpec.IntValue arriveRadius;
        private static ModConfigSpec.ConfigValue<List<? extends String>> summonDimensions;
        @Nullable
        private static volatile Values testOverride;

        private Rules() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            Values d = DEFAULTS;
            builder.comment("Inquisitorium (chapter 19): decoding the Glitchy Core, the coordinates, the beacon and the Inquisitorium Sentinel.",
                    "审判庭（第十九章）：解码故障核心、审判庭坐标、审判庭信标与审判庭哨兵").push("inquisitorium");
            maxHealth = builder.comment("Max health of an Inquisitorium Sentinel (its single-hit cap is general.hologram.max_damage_per_hit; vanilla caps max health at 1024).",
                            "审判庭哨兵的最大生命（单次受伤封顶照 general.hologram.max_damage_per_hit；原版生命属性上限 1024）")
                    .defineInRange("max_health", d.maxHealth(), 1D, 1024D);
            echoRatio = builder.comment("Strength of the echo: after an attack ends, the next attack is joined by this fraction of the previous one (0 = no echo).",
                            "回声的强度：一招放完，下一招出招时上一招按这个比例再来一次（0 = 没有回声）")
                    .defineInRange("echo_ratio", d.echoRatio(), 0D, 1D);
            matrixDamagePerHit = builder.comment("Matrix damage added each time one of its attacks lands on a fighter (0 = none; capped by general.corruption.max_matrix_damage).",
                            "它的招式每打实参战者一下，另加多少矩阵损伤（0 = 不加；不超过 general.corruption.max_matrix_damage）")
                    .defineInRange("matrix_damage_per_hit", d.matrixDamagePerHit(), 0, 72_000);
            decodeMru = builder.comment("Total MRU used to decode one Glitchy Core in a Radiating Chamber (spread over the ticks).",
                            "辐射仓解码一个故障核心一共花多少 MRU（按刻均摊）")
                    .defineInRange("decode_mru", d.decodeMru(), 0, 1_000_000);
            decodeTicks = builder.comment("Ticks of decoding needed (only ticks with the balance inside the window count).",
                            "解码要几刻（平衡值在窗口里的刻才算）")
                    .defineInRange("decode_ticks", d.decodeTicks(), 1, 72_000);
            decodeTolerance = builder.comment("How far the chamber's balance may be from the core's target balance while decoding.",
                            "解码时仓里的平衡值和核心上的目标最多差多少")
                    .defineInRange("decode_tolerance", d.decodeTolerance(), 0.001D, MRUBalance.MAX);
            balanceMin = builder.comment("Lowest target balance written on a Glitchy Core.", "故障核心上的目标平衡值最低多少")
                    .defineInRange("balance_min", d.balanceMin(), MRUBalance.MIN, MRUBalance.MAX);
            balanceMax = builder.comment("Highest target balance written on a Glitchy Core.", "故障核心上的目标平衡值最高多少")
                    .defineInRange("balance_max", d.balanceMax(), MRUBalance.MIN, MRUBalance.MAX);
            searchRadius = builder.comment("Radius (blocks) searched in Hoanna around the decoding spot: first for the nearest Inquisitorium Outpost, then for a #essentialcraft5:inquisitorium_sites biome.",
                            "解码时在海纳尔里、以解码处为中心找的半径（格）：先找最近的审判庭前哨，没有再找 #essentialcraft5:inquisitorium_sites 群系")
                    .defineInRange("search_radius", d.searchRadius(), 0, 12_000);
            searchStep = builder.comment("Blocks between two biome samples of that search (raised automatically so that one search covers at most 256 rings).",
                            "找的时候每隔几格看一次群系（半径 ÷ 步长超过 256 圈时自动加大步长）")
                    .defineInRange("search_step", d.searchStep(), 16, 512);
            fallbackDistance = builder.comment("If nothing is found, the coordinates point this many blocks away from the decoding spot, in a direction fixed by the world seed and that spot.",
                            "找不到时，坐标定在解码处多远（方向由世界种子和解码处定，同一处每次一样）")
                    .defineInRange("fallback_distance", d.fallbackDistance(), 0, 30_000);
            arriveRadius = builder.comment("Horizontal distance to the coordinates that counts as arrived; the beacon must be placed this close too.",
                            "离坐标水平多近算到了；审判庭信标也要放在这么近以内")
                    .defineInRange("arrive_radius", d.arriveRadius(), 4, 256);
            summonDimensions = builder.comment("Dimensions where the Inquisitorium Beacon can summon the Sentinel.", "审判庭信标能召出哨兵的维度")
                    .defineListAllowEmpty("summon_dimensions", d.summonDimensions(), o -> o instanceof String str && ResourceLocation.tryParse(str) != null);
            builder.pop();
        }

        public static Values values() {
            Values override = testOverride;
            if (override != null) {
                return override;
            }
            if (maxHealth == null) {
                return DEFAULTS;
            }
            double low = ECConfig.get(balanceMin);
            double high = ECConfig.get(balanceMax);
            return new Values(ECConfig.get(maxHealth), ECConfig.get(echoRatio), ECConfig.get(matrixDamagePerHit), ECConfig.get(decodeMru),
                    ECConfig.get(decodeTicks), ECConfig.get(decodeTolerance), Math.min(low, high), Math.max(low, high), ECConfig.get(searchRadius),
                    ECConfig.get(searchStep), ECConfig.get(fallbackDistance), ECConfig.get(arriveRadius), dimensionList());
        }

        /** 维度名单（ECConfig.get 没有列表的重载：没加载时用默认值，同富集仓坍缩的维度名单） */
        private static List<String> dimensionList() {
            boolean loaded = ECConfig.spec() != null && ECConfig.spec().isLoaded();
            List<String> out = new ArrayList<>();
            for (String entry : loaded ? summonDimensions.get() : summonDimensions.getDefault()) {
                out.add(entry);
            }
            return List.copyOf(out);
        }

        /** GameTest 用：整套换成给定的数值，null = 回到配置。同一段同步代码里设、测、置回 */
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }
}
