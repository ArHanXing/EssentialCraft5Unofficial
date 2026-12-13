package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.hoanna.NestCoreBlock;
import com.flameforge.essentialcraft5.blockentity.NestCoreBlockEntity;
import com.flameforge.essentialcraft5.command.ECCommands;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.datagen.ECBlockLoot;
import com.flameforge.essentialcraft5.hoanna.nest.HoannaNestCommands;
import com.flameforge.essentialcraft5.worldgen.hoanna.placement.CellSpread;
import com.flameforge.essentialcraft5.worldgen.hoanna.placement.RadiationHotspot;
import com.flameforge.essentialcraft5.worldgen.hoanna.placement.SpreadExcludingPlacement;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jetbrains.annotations.Nullable;

// 战利品条件 hoanna_event 等五个在 loot/condition/HoannaLootConditions 里自己用 RegisterEvent 登记；
// 巢穴类型数据 hoanna/nest/HoannaNestTypes 自己挂 AddReloadListenerEvent，StructureForecast、HoannaSearchBudget 是纯工具类，不用登记。
public final class ECHoannaFramework {

    public static final DeferredHolder<PlacementModifierType<?>, PlacementModifierType<CellSpread>> CELL_SPREAD =
            ECRegistries.PLACEMENT_MODIFIER_TYPES.register("cell_spread", () -> () -> CellSpread.CODEC);
    public static final DeferredHolder<PlacementModifierType<?>, PlacementModifierType<RadiationHotspot>> RADIATION_HOTSPOT =
            ECRegistries.PLACEMENT_MODIFIER_TYPES.register("radiation_hotspot", () -> () -> RadiationHotspot.CODEC);
    public static final DeferredHolder<StructurePlacementType<?>, StructurePlacementType<SpreadExcludingPlacement>> SPREAD_EXCLUDING =
            ECRegistries.STRUCTURE_PLACEMENT_TYPES.register("spread_excluding", () -> () -> SpreadExcludingPlacement.CODEC);

    public static final DeferredBlock<NestCoreBlock> NEST_CORE = ECBlocks.register("nest_core",
            () -> new NestCoreBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(30F, 1_200F).requiresCorrectToolForDrops().lightLevel(NestCoreBlock::lightLevel).sound(SoundType.DEEPSLATE)
                    .pushReaction(PushReaction.BLOCK)),
            BlockSpec.of((provider, block) -> {
                ModelFile armed = provider.models().cubeAll("nest_core_armed", provider.modLoc("block/hoanna/nest_core_armed"));
                ModelFile active = provider.models().cubeAll("nest_core_active", provider.modLoc("block/hoanna/nest_core_active"));
                ModelFile dormant = provider.models().cubeAll("nest_core_dormant", provider.modLoc("block/hoanna/nest_core_dormant"));
                provider.getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder()
                        .modelFile(switch (state.getValue(NestCoreBlock.PHASE)) {
                            case ARMED -> armed;
                            case ACTIVE -> active;
                            case DORMANT -> dormant;
                        }).build());
                provider.simpleBlockItem(block, armed);
            }).loot(ECBlockLoot::none));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<NestCoreBlockEntity>> NEST_CORE_BE =
            ECBlockEntities.type("nest_core", NestCoreBlockEntity::new, NEST_CORE);

    private ECHoannaFramework() {
    }

    public static void init() {
        ECConfig.general(Config::define);
        ECCommands.addSubcommand(HoannaNestCommands::build);
    }

    public static final class Config {

        public static final boolean DEFAULT_TIDE_ENABLED = true;
        public static final int DEFAULT_RECHARGE_TICKS = 72_000;
        public static final int DEFAULT_RESET_TICKS = 6_000;
        public static final int DEFAULT_MAX_ACTIVE_PER_PLAYER = 2;

        private static ModConfigSpec.BooleanValue tideEnabled;
        private static ModConfigSpec.IntValue rechargeTicks;
        private static ModConfigSpec.IntValue resetTicks;
        private static ModConfigSpec.IntValue maxActivePerPlayer;
        @Nullable
        private static volatile Boolean testTideEnabled;
        @Nullable
        private static volatile Integer testRecharge;
        @Nullable
        private static volatile Integer testReset;
        @Nullable
        private static volatile Integer testMaxActive;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("hoanna_tide");
            tideEnabled = builder.comment("Mana tide in Hoanna: the tide level follows the moon phase (full moon 1.0, new moon 0) and drives tide bud growth,",
                            "ley storms, the MRU veil in the sky, local monster weights and collapse speed. false = the tide stays at 0.5: no spring tides",
                            "and no ley storms, tide buds grow every night at 3/8 of the chance instead (same average yield), and the veil, monster weights",
                            "and collapse speed stay at x1. Hoanna shares the overworld's day: skipping the night by sleeping in the overworld skips it there too.",
                            "海纳尔的魔力潮汐：潮位跟着月相走（满月 1.0、新月 0），影响潮晶芽生长、地脉风暴、天上的 MRU 光幕、本地怪权重、坍缩速度；",
                            "关掉时潮位恒为 0.5：没有大潮和地脉风暴；潮晶芽改为每个夜里都长、几率 ×3/8（平均产量不变）；光幕、本地怪权重、坍缩速度都按 ×1。",
                            "海纳尔和主世界共用昼夜：主世界有人睡觉跳过夜晚时，海纳尔的夜也一起跳过")
                    .define("enabled", DEFAULT_TIDE_ENABLED);
            builder.pop();
            builder.push("hoanna_nests");
            rechargeTicks = builder.comment("Ticks a nest stays dormant after its wave is cleared before it can be triggered again (72000 = 3 in-game days).",
                            "A nest type's own recharge_ticks overrides this.",
                            "巢穴清完以后休眠多久才能再触发（刻，72000 = 3 个游戏日）。巢穴类型 JSON 自己写了 recharge_ticks 的以那个为准")
                    .defineInRange("recharge_ticks", DEFAULT_RECHARGE_TICKS, 1, Integer.MAX_VALUE);
            resetTicks = builder.comment("Ticks a nest's wave may go with no survival / adventure player within its leash radius before the remaining",
                            "monsters are removed and the nest re-arms (only counted while the nest's chunk is loaded). A nest type's reset_ticks overrides this.",
                            "放出的这一波在拴绳半径内一直没有生存 / 冒险玩家多久就收回剩下的怪、重新等人（刻，只在核心所在区块加载时累计）。",
                            "巢穴类型 JSON 自己写了 reset_ticks 的以那个为准")
                    .defineInRange("reset_ticks", DEFAULT_RESET_TICKS, 1, Integer.MAX_VALUE);
            maxActivePerPlayer = builder.comment("A nest will not release its wave while any player in range already has this many fighting nests within 48 blocks.",
                            "附近有玩家身边 48 格内已经有这么多个正在战斗的巢穴时，新的巢穴先不放怪")
                    .defineInRange("max_active_per_player", DEFAULT_MAX_ACTIVE_PER_PLAYER, 1, 64);
            builder.pop();
        }

        public static boolean tideEnabled() {
            Boolean test = testTideEnabled;
            if (test != null) {
                return test;
            }
            return tideEnabled == null ? DEFAULT_TIDE_ENABLED : ECConfig.get(tideEnabled);
        }

        // 只给 GameTest；不碰配置文件，用完在 finally 里传 null 还原
        public static void setTestTideEnabled(@Nullable Boolean value) {
            testTideEnabled = value;
        }

        public static int rechargeTicks() {
            Integer test = testRecharge;
            if (test != null) {
                return test;
            }
            return rechargeTicks == null ? DEFAULT_RECHARGE_TICKS : ECConfig.get(rechargeTicks);
        }

        public static int resetTicks() {
            Integer test = testReset;
            if (test != null) {
                return test;
            }
            return resetTicks == null ? DEFAULT_RESET_TICKS : ECConfig.get(resetTicks);
        }

        public static int maxActivePerPlayer() {
            Integer test = testMaxActive;
            if (test != null) {
                return test;
            }
            return maxActivePerPlayer == null ? DEFAULT_MAX_ACTIVE_PER_PLAYER : ECConfig.get(maxActivePerPlayer);
        }

        // 只给 GameTest；各项 null 照配置、不碰配置文件，用完在 finally 里传三个 null 还原
        public static void setTestNestOverrides(@Nullable Integer recharge, @Nullable Integer reset, @Nullable Integer maxActive) {
            testRecharge = recharge;
            testReset = reset;
            testMaxActive = maxActive;
        }
    }
}
