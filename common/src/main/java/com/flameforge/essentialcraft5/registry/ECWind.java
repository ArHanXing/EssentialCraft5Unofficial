package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.MithrilineCrystalPillarBlock;
import com.flameforge.essentialcraft5.block.WindRuneBlock;
import com.flameforge.essentialcraft5.blockentity.WindRuneBlockEntity;
import com.flameforge.essentialcraft5.command.ECCommands;
import com.flameforge.essentialcraft5.command.WindCommands;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.effect.ParanormalLightnessEffect;
import com.flameforge.essentialcraft5.item.AirPotionItem;
import com.flameforge.essentialcraft5.item.BottledWindItem;
import com.flameforge.essentialcraft5.item.WindHornItem;
import com.flameforge.essentialcraft5.item.WindTabletItem;
import com.flameforge.essentialcraft5.player.GuideMigration;
import com.flameforge.essentialcraft5.player.WindWishes;
import com.flameforge.essentialcraft5.recipe.WindImbueRecipe;
import com.flameforge.essentialcraft5.structure.StructurePattern;
import com.flameforge.essentialcraft5.structure.StructurePatterns;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

// 新旧注册名：windRune → wind_rune；genItem:55 → wind_gem；windTablet → wind_tablet；air_potion 不变；
// bottledWind / imprisonedWind / windKeeper → bottled_wind / imprisoned_wind / wind_keeper。
// 效果不在命名表里：potion.paranormalLightness / potion.windtouch → paranormal_lightness / wind_touch。
// 「风之试炼」接在后面：风之心愿（player/WindWishes）、风之号角 wind_horn、号角召来的风法师的规矩（entity/WindMageSummons）。
public final class ECWind {

    // 原作 registerBlockSimple(…, 3, 10, 0)，先抗爆后硬度，换算成硬度 3、抗爆 6
    // 没有碰撞箱（原作 NULL_AABB），但和原作一样挡液体
    public static final DeferredBlock<WindRuneBlock> WIND_RUNE = ECBlocks.register("wind_rune",
            () -> new WindRuneBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .sound(SoundType.STONE)
                    .strength(3F, ECBlocks.legacyResistance(3F, 10F, true))
                    .requiresCorrectToolForDrops()
                    // forceSolidOn：原作 Material.ROCK 挡液体；1.20 没碰撞箱的方块默认会被水冲掉、被岩浆烧掉，往这格倒桶也会直接打掉
                    // 同原版蜘蛛网、告示牌的写法：只改 isSolid / blocksMotion，不加碰撞箱，照样能穿过去
                    .forceSolidOn()
                    .noCollission()
                    .noOcclusion()),
            BlockSpec.of((provider, block) -> {
                ModelFile empty = provider.models().getBuilder(provider.name(block))
                        .texture("particle", provider.modLoc("block/windrune"));
                provider.getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder().modelFile(empty).build());
                provider.itemModels().withExistingParent(provider.name(block), provider.mcLoc("item/generated"))
                        .texture("layer0", provider.modLoc("block/windrune"));
            }));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WindRuneBlockEntity>> WIND_RUNE_BE =
            ECBlockEntities.type("wind_rune", WindRuneBlockEntity::new, WIND_RUNE);

    public static final DeferredItem<Item> WIND_GEM = ECItems.register("wind_gem",
            () -> new Item(new Item.Properties()), ItemSpec.generated("item/misc/windgem"));

    public static final DeferredItem<AirPotionItem> AIR_POTION = ECItems.register("air_potion",
            () -> new AirPotionItem(new Item.Properties()), ItemSpec.generated("item/fluidair"));

    public static final DeferredItem<BottledWindItem> BOTTLED_WIND = ECItems.register("bottled_wind",
            () -> new BottledWindItem(new Item.Properties(), 10), ItemSpec.generated("item/bottledwind"));
    public static final DeferredItem<BottledWindItem> IMPRISONED_WIND = ECItems.register("imprisoned_wind",
            () -> new BottledWindItem(new Item.Properties(), 25), ItemSpec.generated("item/imprisonedwind"));
    public static final DeferredItem<BottledWindItem> WIND_KEEPER = ECItems.register("wind_keeper",
            () -> new BottledWindItem(new Item.Properties(), 100), ItemSpec.generated("item/windkeeper"));

    public static final DeferredItem<WindTabletItem> WIND_TABLET = ECItems.register("wind_tablet",
            () -> new WindTabletItem(new Item.Properties().stacksTo(1)), ItemSpec.generated("item/windtablet"));

    public static final DeferredItem<WindHornItem> WIND_HORN = ECItems.register("wind_horn",
            () -> new WindHornItem(new Item.Properties().stacksTo(1)), ItemSpec.generated("item/windhorn"));

    public static final DeferredHolder<MobEffect, ParanormalLightnessEffect> PARANORMAL_LIGHTNESS =
            ECEffects.register("paranormal_lightness", ParanormalLightnessEffect::new);

    // 原作标成负面；1.20 起负面效果会被清除负面效果的手段清掉、提示显示成红字，这里改成正面
    // WindAffinity.add 每次加好感时按注册名给 1000 tick
    public static final DeferredHolder<MobEffect, MobEffect> WIND_TOUCH = ECEffects.simple("wind_touch", MobEffectCategory.BENEFICIAL, 0xCCFFCC);

    public static final DeferredHolder<RecipeType<?>, RecipeType<WindImbueRecipe>> WIND_IMBUE = ECRecipes.type("wind_imbue");
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<WindImbueRecipe>> WIND_IMBUE_SERIALIZER =
            ECRecipes.serializer("wind_imbue", WindImbueRecipe.Serializer::new);

    // 结构必须写在它引用的方块字段之后

    public static final StructurePattern.Rule RUNE_PILLAR = MithrilineCrystalPillarBlock.pillarRule("structure.essentialcraft5.wind_rune.pillar");

    // 同原作 TileWindRune.tier0Checker，以符文下方一格为原点，按北向写，四面对称
    // 符文前后左右 4 格最好空着：地上的符文图案画在符文周围 3×3 上
    public static final StructurePattern RUNE_STRUCTURE = StructurePatterns.register(EssentialCraft5.id("wind_rune"),
            StructurePattern.builder()
                    .where('M', StructurePattern.Rule.block(ECMithriline.MITHRILINE_PLATING))
                    .where('L', StructurePattern.Rule.block(ECAlloys.PALE_PLATING))
                    .where('G', StructurePattern.Rule.block(ECAlloys.MAGIC_PLATING))
                    .where('C', RUNE_PILLAR)
                    .where('R', StructurePattern.Rule.block(WIND_RUNE))
                    .anchor('R')
                    .layer(" LGL ", "LLMLL", "GMMMG", "LLMLL", " LGL ")   // y=-1：符文正下方和十字是米斯莱，外圈淡青与魔力
                    .layer("C G C", " M M ", "G R G", " M M ", "C G C")   // y=0：四角水晶柱，四边魔力，斜对角米斯莱
                    .layer("     ", " M M ", "     ", " M M ", "     ")   // y=1：斜对角米斯莱
                    .layer("     ", " C C ", "     ", " C C ", "     ")   // y=2：斜对角水晶柱
                    .build());

    private ECWind() {
    }

    public static void init() {
        ECConfig.general(Config::define);
        ECCommands.addPlayerSubcommand(WindCommands::build);
        ECConfig.general(WindWishes.Config::define);
        ECConfig.general(WindHornItem.Config::define);
        GuideMigration.registerAction(WindWishes.LEGACY_ACTION, WindWishes::fillLegacyWishes);
    }

    // 风线的门槛照原作做成配置，开服看玩家进度再调
    // 风之好感的基础系数不在这里，在 general.wind_affinity.base_coefficient
    public static final class Config {
        // 原作 10 000；只作用于 JSON 里写了 "espe_config": "gem_espe" 的注风配方
        public static ModConfigSpec.DoubleValue gemESPE;
        // 原作 40 000，主线一步要 8 根柱子在主世界攒 2.8 小时，减半；只作用于写了 "espe_config": "windbound_espe" 的注风配方
        public static ModConfigSpec.DoubleValue windboundESPE;
        // 原作 3 500；换海纳尔之门的门槛也用它
        public static ModConfigSpec.IntValue tabletPoints;
        // 原作 500
        public static ModConfigSpec.IntValue tabletPortalMRU;
        // 原作无上限
        public static ModConfigSpec.IntValue lightnessMaxLevel;
        // 原作无上限
        public static ModConfigSpec.IntValue lightnessMaxMinutes;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.comment("The wind: Wind Rune imbuing, Air Potion, Wind Tablet.", "风：风之符文注风、风之药水、风之石板").push("wind");
            gemESPE = builder.comment("ESPE cost of imbuing a Wind Crystal (recipes marked \"espe_config\": \"gem_espe\").",
                            "注风做一颗风之水晶要多少 ESPE（只对 JSON 写了 \"espe_config\": \"gem_espe\" 的配方生效）")
                    .defineInRange("gem_espe", 10000D, 0D, 1.0E7D);
            windboundESPE = builder.comment("ESPE cost of imbuing a Soul Stone to become windbound (recipes marked \"espe_config\": \"windbound_espe\"; original: 40000).",
                            "注风灵魂石、受风之眷顾要多少 ESPE（只对 JSON 写了 \"espe_config\": \"windbound_espe\" 的配方生效；原作 40000）")
                    .defineInRange("windbound_espe", 20000D, 0D, 1.0E7D);
            tabletPoints = builder.comment("Wind relation needed for the Wind Tablet to reveal the wind's name.",
                            "风之石板显出风之真名所需的风之好感度")
                    .defineInRange("tablet_points", 3500, 0, Integer.MAX_VALUE);
            tabletPortalMRU = builder.comment("MRU the Wind Tablet spends to turn a lit Nether portal into a Gate to Hoanna, or to refill an empty frame in Hoanna "
                                    + "(original: 500; only spent when it works).",
                            "风之石板把点燃的下界传送门换成海纳尔之门（在海纳尔补空门框也一样）花多少 MRU（原作 500；换成了才扣）")
                    .defineInRange("tablet_portal_mru", 500, 0, 5000);
            lightnessMaxLevel = builder.comment("Highest Lightness level reachable by drinking Air Potions (original: unlimited).",
                            "喝风之药水叠出的轻盈最高几级（原作无上限）")
                    .defineInRange("lightness_max_level", 3, 1, 10);
            lightnessMaxMinutes = builder.comment("Longest Lightness duration reachable by drinking Air Potions, in minutes (original: unlimited).",
                            "喝风之药水叠出的轻盈最长几分钟（原作无上限）")
                    .defineInRange("lightness_max_minutes", 60, 2, 1440);
            builder.pop();
        }

        public static double gemESPE() {
            return gemESPE == null ? 10000D : ECConfig.get(gemESPE);
        }

        public static double windboundESPE() {
            return windboundESPE == null ? 20000D : ECConfig.get(windboundESPE);
        }

        public static int tabletPoints() {
            return tabletPoints == null ? 3500 : ECConfig.get(tabletPoints);
        }

        public static int tabletPortalMRU() {
            return tabletPortalMRU == null ? 500 : ECConfig.get(tabletPortalMRU);
        }

        public static int lightnessMaxLevel() {
            return lightnessMaxLevel == null ? 3 : ECConfig.get(lightnessMaxLevel);
        }

        public static int lightnessMaxMinutes() {
            return lightnessMaxMinutes == null ? 60 : ECConfig.get(lightnessMaxMinutes);
        }
    }
}
