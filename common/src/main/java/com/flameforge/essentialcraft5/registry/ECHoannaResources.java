package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.hoanna.LeyVentBlock;
import com.flameforge.essentialcraft5.block.hoanna.RadiantClusterBlock;
import com.flameforge.essentialcraft5.block.hoanna.TideBudBlock;
import com.flameforge.essentialcraft5.block.hoanna.TitaniteOreBlock;
import com.flameforge.essentialcraft5.block.hoanna.UmbralClusterBlock;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.datagen.ECBlockLoot;
import com.flameforge.essentialcraft5.datagen.ECBlockStateProvider;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import com.flameforge.essentialcraft5.loot.FortuneScaledCount;
import com.flameforge.essentialcraft5.loot.condition.HoannaLootConditions;
import net.minecraft.advancements.critereon.EnchantmentPredicate;
import net.minecraft.advancements.critereon.ItemEnchantmentsPredicate;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.advancements.critereon.ItemSubPredicates;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.advancements.critereon.StatePropertiesPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.CopyBlockState;
import net.minecraft.world.level.storage.loot.predicates.AllOfCondition;
import net.minecraft.world.level.storage.loot.predicates.ExplosionCondition;
import net.minecraft.world.level.storage.loot.predicates.InvertedLootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemBlockStatePropertyCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.predicates.MatchTool;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// 注册名、方块类和状态属性（喷口 charge、潮晶芽 stage、晶簇 facing / waterlogged、影晶簇 ripe）先定死了，
// 地物 JSON 照它们写，之后不改。
// 世界生成时：喷口 charge = 2，潮晶芽 stage 随机 0~3，两种晶簇 facing 朝贴附面外侧，影晶簇 ripe = true。
public final class ECHoannaResources {

    // 精准采集也不掉，搬不走
    public static final DeferredBlock<LeyVentBlock> LEY_VENT = ECBlocks.register("ley_vent",
            () -> new LeyVentBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(3F, 6F).requiresCorrectToolForDrops().randomTicks().lightLevel(LeyVentBlock::lightLevel).sound(SoundType.DEEPSLATE)),
            BlockSpec.of(ECHoannaResources::ventModel).loot(ECBlockLoot::none));

    public static final DeferredBlock<TitaniteOreBlock> TITANITE_ORE = ECBlocks.register("titanite_ore",
            () -> new TitaniteOreBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(3F, 3F).requiresCorrectToolForDrops().sound(SoundType.STONE)),
            BlockSpec.of(ECHoannaResources::titaniteModel).loot(ECHoannaResources::titaniteLoot).addBlockTags(BlockTags.NEEDS_IRON_TOOL));

    // 朝向、含水照紫水晶簇；活塞推不动：只有真玩家亲手挖才掉东西，见 RadiantClusterBlock
    public static final DeferredBlock<RadiantClusterBlock> RADIANT_CLUSTER = ECBlocks.register("radiant_cluster",
            () -> new RadiantClusterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GREEN).forceSolidOn().noOcclusion()
                    .strength(1.5F).lightLevel(state -> 5).sound(SoundType.AMETHYST_CLUSTER).pushReaction(PushReaction.BLOCK)),
            BlockSpec.of(ECHoannaResources::radiantModel).loot(ECHoannaResources::radiantLoot));

    public static final DeferredBlock<TideBudBlock> TIDE_BUD = ECBlocks.register("tide_bud",
            () -> new TideBudBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).forceSolidOn().noOcclusion().randomTicks()
                    .strength(0.5F).sound(SoundType.SMALL_AMETHYST_BUD).pushReaction(PushReaction.DESTROY)),
            BlockSpec.of(ECHoannaResources::tideBudModel).loot(ECHoannaResources::tideBudLoot));

    // 亮度不分成熟和残簇，来回切换不引起光照重算；只给 2，两格外就是 0，不改周围刷怪。
    // 哪丛熟了靠客户端的暗紫尘认。
    public static final DeferredBlock<UmbralClusterBlock> UMBRAL_CLUSTER = ECBlocks.register("umbral_cluster",
            () -> new UmbralClusterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).forceSolidOn().noOcclusion().randomTicks()
                    .strength(2F).lightLevel(state -> 2).sound(SoundType.AMETHYST_CLUSTER).pushReaction(PushReaction.DESTROY)),
            BlockSpec.of(ECHoannaResources::umbralModel).loot(ECHoannaResources::umbralLoot));

    public static final DeferredHolder<SoundEvent, SoundEvent> VENT_RELEASE = ECSounds.register("sound.ley_vent.release");
    public static final DeferredHolder<SoundEvent, SoundEvent> TIDE_BUD_HARVEST = ECSounds.register("sound.tide_bud.harvest");
    public static final DeferredHolder<SoundEvent, SoundEvent> UMBRAL_HARVEST = ECSounds.register("sound.umbral_cluster.harvest");
    public static final DeferredHolder<SoundEvent, SoundEvent> UMBRAL_REGROW = ECSounds.register("sound.umbral_cluster.regrow");

    private ECHoannaResources() {
    }

    public static void init() {
        ECConfig.general(Config::define);
    }

    @Nullable
    private static volatile ResourceKey<Biome> testBiome;

    // GameTest 的超平坦世界里没有海纳尔群系，测试用 setTestBiome 指定所有格子算哪个群系
    public static boolean inBiome(ServerLevel level, BlockPos pos, ResourceKey<Biome> biome) {
        ResourceKey<Biome> test = testBiome;
        if (test != null) {
            return test == biome;
        }
        return level.getBiome(pos).is(biome);
    }

    /** 测试用：之后所有格子都按 biome 算（null 还原）。覆盖是全局的，只在同一段同步代码里设、测、还原 */
    public static void setTestBiome(@Nullable ResourceKey<Biome> biome) {
        testBiome = biome;
    }

    // charge ≥ 1 时顶面换亮的那张，远远看得出哪个能收
    private static void ventModel(ECBlockStateProvider provider, Block block) {
        String name = provider.name(block);
        ModelFile idle = provider.models().cubeBottomTop(name, provider.tex("block/hoanna/ley_vent_side"),
                provider.tex("block/hoanna/ley_vent_side"), provider.tex("block/hoanna/ley_vent_top"));
        ModelFile active = provider.models().cubeBottomTop(name + "_active", provider.tex("block/hoanna/ley_vent_side"),
                provider.tex("block/hoanna/ley_vent_side"), provider.tex("block/hoanna/ley_vent_top_active"));
        provider.getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder()
                .modelFile(state.getValue(LeyVentBlock.CHARGE) > 0 ? active : idle).build());
        provider.simpleBlockItem(block, active);
    }

    // 砂岩贴图在模型里引用原版的，不打包原版贴图
    private static void titaniteModel(ECBlockStateProvider provider, Block block) {
        provider.simpleBlockWithItem(block, provider.models()
                .withExistingParent(provider.name(block), provider.modLoc("block/hoanna/cube_bottom_top_overlay"))
                .texture("side", provider.mcLoc("block/sandstone"))
                .texture("top", provider.mcLoc("block/sandstone_top"))
                .texture("bottom", provider.mcLoc("block/sandstone_bottom"))
                .texture("overlay", provider.tex("block/hoanna/titanite_ore_overlay"))
                .renderType("cutout_mipped"));
    }

    /** 辐晶簇：十字交叉，六向转法同原版紫水晶簇（{@code directionalBlock} 的 x / y 转角和原版方块状态一致） */
    private static void radiantModel(ECBlockStateProvider provider, Block block) {
        ModelFile model = provider.models().cross(provider.name(block), provider.tex("block/hoanna/radiant_cluster")).renderType("cutout");
        provider.directionalBlock(block, model);
        provider.flatBlockItem(block, "block/hoanna/radiant_cluster");
    }

    private static void umbralModel(ECBlockStateProvider provider, Block block) {
        String name = provider.name(block);
        ModelFile ripe = provider.models().cross(name, provider.tex("block/hoanna/umbral_cluster")).renderType("cutout");
        ModelFile depleted = provider.models().cross(name + "_depleted", provider.tex("block/hoanna/umbral_cluster_depleted")).renderType("cutout");
        provider.directionalBlock(block, state -> state.getValue(UmbralClusterBlock.RIPE) ? ripe : depleted, 180);
        provider.flatBlockItem(block, "block/hoanna/umbral_cluster");
    }

    private static void tideBudModel(ECBlockStateProvider provider, Block block) {
        String name = provider.name(block);
        ModelFile[] stages = new ModelFile[TideBudBlock.MAX_STAGE + 1];
        for (int stage = 0; stage <= TideBudBlock.MAX_STAGE; stage++) {
            boolean full = stage == TideBudBlock.MAX_STAGE;
            String texture = full ? "block/hoanna/tide_bud" : "block/hoanna/tide_bud_stage" + stage;
            stages[stage] = provider.models().cross(full ? name : name + "_stage" + stage, provider.tex(texture)).renderType("cutout");
        }
        provider.getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder()
                .modelFile(stages[state.getValue(TideBudBlock.STAGE)]).build());
        provider.flatBlockItem(block, "block/hoanna/tide_bud");
    }

    // 同原版 BlockLootSubProvider.hasSilkTouch()，那个方法是 protected 用不了
    private static LootItemCondition.Builder silkTouch(ECBlockLoot loot) {
        return MatchTool.toolMatches(ItemPredicate.Builder.item().withSubPredicate(ItemSubPredicates.ENCHANTMENTS,
                ItemEnchantmentsPredicate.enchantments(List.of(
                        new EnchantmentPredicate(loot.enchantment(Enchantments.SILK_TOUCH), MinMaxBounds.Ints.atLeast(1))))));
    }

    // 闪耀那条拆成条件互斥的两个池，不用 alternatives：
    // alternatives 里第一项的 random_chance 没过会落到第二项，几率会叠成 0.4 + 0.6 × 0.08
    private static void titaniteLoot(ECBlockLoot loot, Block block) {
        LootItemCondition.Builder window = AllOfCondition.allOf(HoannaLootConditions.hoannaEvent(HoannaEvent.SUN_ARRAY),
                HoannaLootConditions.skyVisible());
        LootTable.Builder table = loot.silkTouchOr(block, LootItem.lootTableItem(ECVoid.TITANITE.get()).apply(FortuneScaledCount.count(1, 1)))
                .withPool(LootPool.lootPool().setRolls(ConstantValue.exactly(1F))
                        .when(InvertedLootItemCondition.invert(silkTouch(loot)))
                        .when(window)
                        .when(ExplosionCondition.survivesExplosion())
                        .add(LootItem.lootTableItem(ECVoid.TWINKLING_TITANITE.get())
                                .when(LootItemRandomChanceCondition.randomChance(TitaniteOreBlock.TWINKLING_CHANCE_WINDOW))))
                .withPool(LootPool.lootPool().setRolls(ConstantValue.exactly(1F))
                        .when(InvertedLootItemCondition.invert(silkTouch(loot)))
                        .when(InvertedLootItemCondition.invert(window))
                        .when(ExplosionCondition.survivesExplosion())
                        .add(LootItem.lootTableItem(ECVoid.TWINKLING_TITANITE.get())
                                .when(LootItemRandomChanceCondition.randomChance(TitaniteOreBlock.TWINKLING_CHANCE))));
        loot.table(block, table);
    }

    private static void radiantLoot(ECBlockLoot loot, Block block) {
        loot.table(block, loot.silkTouchOr(block,
                LootItem.lootTableItem(ECHoannaMaterials.RADIANT_CRYSTAL.get()).apply(FortuneScaledCount.count(1, 2))));
    }

    private static void tideBudLoot(ECBlockLoot loot, Block block) {
        loot.table(block, loot.silkTouchOr(block, LootItem.lootTableItem(ECHoannaMaterials.TIDE_CRYSTAL.get())
                .when(LootItemBlockStatePropertyCondition.hasBlockStateProperties(block)
                        .setProperties(StatePropertiesPredicate.Builder.properties().hasProperty(TideBudBlock.STAGE, TideBudBlock.MAX_STAGE)))));
    }

    // 不精准时成熟簇掉的影晶由 UmbralClusterBlock#getDrops 照右键收取的规则算：
    // 白天的几率读配置 umbral.day_chance，表里写不了配置值
    private static void umbralLoot(ECBlockLoot loot, Block block) {
        loot.table(block, LootTable.lootTable().withPool(LootPool.lootPool()
                .setRolls(ConstantValue.exactly(1F))
                .when(silkTouch(loot))
                .when(ExplosionCondition.survivesExplosion())
                .add(LootItem.lootTableItem(block).apply(CopyBlockState.copyState(block).copy(UmbralClusterBlock.RIPE)))));
    }

    // 默认刻速 3 时一格平均约 1365 刻挨一次随机刻：喷口白天 0.08 约 14 分钟充一格、夜里 0.16 约 7 分钟、天灾中 1.0 约 68 秒。
    // 潮晶芽 0.5：一个大潮夜约 7 次随机刻，期望长 3.6 阶；残簇 0.14：一夜约 7.3 次随机刻，大约过一夜能再收。
    // 读值一律走这里的静态方法；GameTest 用 setTestOverride 临时覆盖，不许用 ConfigValue.set。
    // 覆盖是全局的，只在同一段同步代码里设、测、clearTestOverrides。
    public static final class Config {

        public static final double DEFAULT_CHARGE_CHANCE_DAY = 0.08D;
        public static final double DEFAULT_CHARGE_CHANCE_NIGHT = 0.16D;
        public static final double DEFAULT_CHARGE_CHANCE_CALAMITY = 1.0D;
        public static final int DEFAULT_MAX_CHARGE = LeyVentBlock.MAX_CHARGE;
        public static final int DEFAULT_CRYSTALS_PER_CHARGE = 1;
        public static final int MAX_CRYSTALS_PER_CHARGE = 16;
        public static final int DEFAULT_RADIANT_MINING_DOSE = 1_500;
        public static final double DEFAULT_TIDE_GROWTH_CHANCE = 0.5D;
        public static final double DEFAULT_UMBRAL_DAY_CHANCE = 0.5D;
        public static final double DEFAULT_UMBRAL_REGROW_CHANCE = 0.14D;

        /** 测试覆盖用的键（配置里的完整路径是 {@code general.hoanna_world.} 加上它） */
        public static final String CHARGE_CHANCE_DAY = "vent.charge_chance_day";
        public static final String CHARGE_CHANCE_NIGHT = "vent.charge_chance_night";
        public static final String CHARGE_CHANCE_CALAMITY = "vent.charge_chance_calamity";
        public static final String MAX_CHARGE = "vent.max_charge";
        public static final String CRYSTALS_PER_CHARGE = "vent.crystals_per_charge";
        public static final String RADIANT_MINING_DOSE = "radiant_mining_dose";
        public static final String TIDE_GROWTH_CHANCE = "tide_bud.growth_chance";
        public static final String UMBRAL_DAY_CHANCE = "umbral.day_chance";
        public static final String UMBRAL_REGROW_CHANCE = "umbral.regrow_chance";

        private static final Map<String, Number> TEST = new ConcurrentHashMap<>();

        @Nullable
        private static ModConfigSpec.DoubleValue chargeChanceDay;
        @Nullable
        private static ModConfigSpec.DoubleValue chargeChanceNight;
        @Nullable
        private static ModConfigSpec.DoubleValue chargeChanceCalamity;
        @Nullable
        private static ModConfigSpec.IntValue maxCharge;
        @Nullable
        private static ModConfigSpec.IntValue crystalsPerCharge;
        @Nullable
        private static ModConfigSpec.IntValue radiantMiningDose;
        @Nullable
        private static ModConfigSpec.DoubleValue tideGrowthChance;
        @Nullable
        private static ModConfigSpec.DoubleValue umbralDayChance;
        @Nullable
        private static ModConfigSpec.DoubleValue umbralRegrowChance;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.comment("Hoanna specialty blocks: ley vents, radiant clusters, tide buds and umbral clusters.",
                    "海纳尔的特产方块：地脉喷口、辐晶簇、潮晶芽、影晶簇").push("hoanna_world");

            builder.comment("Ley vents charge up on random ticks (only in Hoanna); an empty-handed right-click collects ley crystals.",
                    "地脉喷口靠随机刻充能（只在海纳尔），空手右键收地脉结晶").push("vent");
            chargeChanceDay = builder.comment("Chance per random tick to gain one charge during the day.",
                            "白天每次随机刻充一格的几率")
                    .defineInRange("charge_chance_day", DEFAULT_CHARGE_CHANCE_DAY, 0D, 1D);
            chargeChanceNight = builder.comment("Chance per random tick to gain one charge at night (time of day 13000 to 23000).",
                            "夜里（一天的 13000~23000 刻）每次随机刻充一格的几率")
                    .defineInRange("charge_chance_night", DEFAULT_CHARGE_CHANCE_NIGHT, 0D, 1D);
            chargeChanceCalamity = builder.comment("Chance per random tick to gain one charge during an earthquake or a ley storm.",
                            "地震或地脉风暴中每次随机刻充一格的几率")
                    .defineInRange("charge_chance_calamity", DEFAULT_CHARGE_CHANCE_CALAMITY, 0D, 1D);
            maxCharge = builder.comment("A vent stops charging at this many charges.", "喷口充到几格就不再充")
                    .defineInRange("max_charge", DEFAULT_MAX_CHARGE, 1, LeyVentBlock.MAX_CHARGE);
            crystalsPerCharge = builder.comment("Ley crystals given per charge when collected. 0 = vents give nothing.",
                            "收取时每格换几个地脉结晶；0 = 喷口什么都不给")
                    .defineInRange("crystals_per_charge", DEFAULT_CRYSTALS_PER_CHARGE, 0, MAX_CRYSTALS_PER_CHARGE);
            builder.pop();

            radiantMiningDose = builder.comment("Radiation dose added to a player who mines a radiant cluster in Hoanna, "
                                    + "multiplied by their radiation vulnerability but never by less than 0.5. 0 = no dose.",
                            "在海纳尔里挖掉一块辐晶簇时挖的人加的剂量，乘他的辐射易伤（易伤低于 0.5 按 0.5 算）；0 = 不加")
                    .defineInRange("radiant_mining_dose", DEFAULT_RADIANT_MINING_DOSE, 0, 1_000_000);

            builder.comment("Tide buds grow only in the Magical Corrupted Land, at night, under open sky, during a spring tide.",
                    "潮晶芽只在魔力腐化之地、大潮的夜里、头顶露天时长").push("tide_bud");
            tideGrowthChance = builder.comment("Chance per random tick to grow one stage when every condition is met. 0 = never grows.",
                            "条件都满足时每次随机刻长一阶的几率；0 = 不长")
                    .defineInRange("growth_chance", DEFAULT_TIDE_GROWTH_CHANCE, 0D, 1D);
            builder.pop();

            builder.comment("Ripe umbral clusters can be harvested with a right-click and grow back in the Shadow Corrupted Land.",
                    "成熟的影晶簇右键收，收完的残簇在暗影腐化之地长回").push("umbral");
            umbralDayChance = builder.comment("Chance to get one umbral crystal when harvesting during the day "
                                    + "(at night or during Darkness you always get 1 to 2).",
                            "白天收取时得 1 个影晶的几率（夜里或黑暗天灾中固定得 1~2 个）")
                    .defineInRange("day_chance", DEFAULT_UMBRAL_DAY_CHANCE, 0D, 1D);
            umbralRegrowChance = builder.comment("Chance per random tick for a harvested cluster to ripen again "
                                    + "(only in the Shadow Corrupted Land, at night or during Darkness). "
                                    + "The default takes about one night. 0 = never grows back.",
                            "残簇每次随机刻长回成熟的几率（只在暗影腐化之地、夜里或黑暗天灾中）；默认大约一夜长回；0 = 不再长回")
                    .defineInRange("regrow_chance", DEFAULT_UMBRAL_REGROW_CHANCE, 0D, 1D);
            builder.pop();

            builder.pop();
        }

        public static double chargeChanceDay() {
            return d(CHARGE_CHANCE_DAY, chargeChanceDay, DEFAULT_CHARGE_CHANCE_DAY);
        }

        public static double chargeChanceNight() {
            return d(CHARGE_CHANCE_NIGHT, chargeChanceNight, DEFAULT_CHARGE_CHANCE_NIGHT);
        }

        public static double chargeChanceCalamity() {
            return d(CHARGE_CHANCE_CALAMITY, chargeChanceCalamity, DEFAULT_CHARGE_CHANCE_CALAMITY);
        }

        public static int maxCharge() {
            return Math.max(1, Math.min(LeyVentBlock.MAX_CHARGE, i(MAX_CHARGE, maxCharge, DEFAULT_MAX_CHARGE)));
        }

        public static int crystalsPerCharge() {
            return Math.max(0, Math.min(MAX_CRYSTALS_PER_CHARGE, i(CRYSTALS_PER_CHARGE, crystalsPerCharge, DEFAULT_CRYSTALS_PER_CHARGE)));
        }

        public static int radiantMiningDose() {
            return Math.max(0, i(RADIANT_MINING_DOSE, radiantMiningDose, DEFAULT_RADIANT_MINING_DOSE));
        }

        public static double tideGrowthChance() {
            return d(TIDE_GROWTH_CHANCE, tideGrowthChance, DEFAULT_TIDE_GROWTH_CHANCE);
        }

        public static double umbralDayChance() {
            return d(UMBRAL_DAY_CHANCE, umbralDayChance, DEFAULT_UMBRAL_DAY_CHANCE);
        }

        public static double umbralRegrowChance() {
            return d(UMBRAL_REGROW_CHANCE, umbralRegrowChance, DEFAULT_UMBRAL_REGROW_CHANCE);
        }

        public static void setTestOverride(String key, @Nullable Number value) {
            if (value == null) {
                TEST.remove(key);
            } else {
                TEST.put(key, value);
            }
        }

        public static void clearTestOverrides() {
            TEST.clear();
        }

        private static double d(String key, @Nullable ModConfigSpec.DoubleValue value, double fallback) {
            Number test = TEST.get(key);
            if (test != null) {
                return test.doubleValue();
            }
            return value == null ? fallback : ECConfig.get(value);
        }

        private static int i(String key, @Nullable ModConfigSpec.IntValue value, int fallback) {
            Number test = TEST.get(key);
            if (test != null) {
                return test.intValue();
            }
            return value == null ? fallback : ECConfig.get(value);
        }
    }
}
