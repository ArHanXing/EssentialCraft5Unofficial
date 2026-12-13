package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.DemonicPentacleBlock;
import com.flameforge.essentialcraft5.block.MithrilineCrystalPillarBlock;
import com.flameforge.essentialcraft5.blockentity.DemonicPentacleBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.demon.DemonStanding;
import com.flameforge.essentialcraft5.entity.DemonEntity;
import com.flameforge.essentialcraft5.menu.DemonTradeMenu;
import com.flameforge.essentialcraft5.structure.StructurePattern;
import com.flameforge.essentialcraft5.structure.StructurePatterns;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// demonicPentacle → demonic_pentacle；实体 entitydemon → demon；entityEgg:7 → demon_spawn_egg。
// GuiDemon / ContainerDemon → 菜单 demon_trade，打开时写恶魔的实体 id，不加网络包；原作配方的矿辞笔误 core_void 改成虚空核心。
// 五芒星结构照原作 TileDemonicPentacle.tier0Checker，只有一档；原作认任何带 ESPE、档位够的方块实体，这里照灵魂五芒星只认水晶柱底座。
// 召唤时按 PILLAR_OFFSETS（原作 coords）的顺序逐根抽 ESPE；音效 sound.mob.demon.* → sound.demon.*。
public final class ECDemon {

    // 和灵魂五芒星一样改成空手也掉自己：原作硬度 0，一碰就碎、什么都不掉。
    // 物品图标缩到 32×32：原作拿 512×512 的贴图直接当物品层，1.20 的物品模型会按像素生成几万个面
    public static final DeferredBlock<DemonicPentacleBlock> DEMONIC_PENTACLE = ECBlocks.register("demonic_pentacle",
            () -> new DemonicPentacleBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .sound(SoundType.STONE)
                    .strength(0F, ECBlocks.legacyResistance(0F, 0F, true))
                    // forceSolidOn：原作挡液体；1.20 没碰撞箱的方块会被水冲掉、被岩浆烧掉（配方里的虚空核心就没了），往这格倒桶也会直接把它打掉。
                    // 同风之符文、原版蜘蛛网、告示牌的写法：只改 isSolid / blocksMotion，不加碰撞箱，照样能穿过去
                    .forceSolidOn()
                    .noOcclusion()
                    .noCollission()),
            BlockSpec.of((provider, block) -> {
                ModelFile empty = provider.models().getBuilder(provider.name(block))
                        .texture("particle", provider.modLoc("block/demonicpentacle"));
                provider.simpleBlock(block, empty);
                provider.itemModels().withExistingParent(provider.name(block), provider.mcLoc("item/generated"))
                        .texture("layer0", provider.modLoc("block/icons/demonicpentacle"));
            }));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DemonicPentacleBlockEntity>> DEMONIC_PENTACLE_BE =
            ECBlockEntities.type("demonic_pentacle", DemonicPentacleBlockEntity::new, DEMONIC_PENTACLE);

    // 追踪 32 格照原作；它站着不动，同步间隔用 3。
    // 不实现 Enemy，本模组只打敌对生物的东西都不打它；MISC 类别不占刷怪上限，和平难度也不消失
    public static final DeferredHolder<EntityType<?>, EntityType<DemonEntity>> DEMON = ECEntities.register("demon",
            EntityType.Builder.<DemonEntity>of(DemonEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F).fireImmune().clientTrackingRange(2).updateInterval(3));

    public static final int SPAWN_EGG_BACKGROUND = 0x8B060B;
    public static final int SPAWN_EGG_HIGHLIGHT = 0xF76501;
    public static final DeferredItem<ECEntities.SpawnEgg> DEMON_SPAWN_EGG =
            ECEntities.spawnEgg("demon_spawn_egg", DEMON, SPAWN_EGG_BACKGROUND, SPAWN_EGG_HIGHLIGHT);

    public static final DeferredHolder<MenuType<?>, MenuType<DemonTradeMenu>> DEMON_TRADE_MENU = ECMenus.register("demon_trade", DemonTradeMenu::new);

    // 播放类别照原作用 HOSTILE

    // 只在真召唤时放；原作还拿它当环境音，这里不用
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SUMMON = ECSounds.register("sound.demon.summon");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SAY = ECSounds.register("sound.demon.say");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_DEPART = ECSounds.register("sound.demon.depart");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_DOOM = ECSounds.register("sound.demon.doom");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_TRADE = ECSounds.register("sound.demon.trade");

    // 结构字段必须写在它引用的方块字段之后

    public static final ResourceLocation STRUCTURE_ID = EssentialCraft5.id("demonic_pentacle");

    // 顺序照原作 coords，召唤时照这个顺序抽 ESPE：前 4 根任意档、中间 8 根淡青以上、最后 4 根虚空以上
    public static final List<BlockPos> PILLAR_OFFSETS = List.of(
            new BlockPos(2, 1, 2), new BlockPos(2, 1, -2), new BlockPos(-2, 1, 2), new BlockPos(-2, 1, -2),
            new BlockPos(3, 0, 2), new BlockPos(3, 0, -2), new BlockPos(-3, 0, 2), new BlockPos(-3, 0, -2),
            new BlockPos(2, 0, 3), new BlockPos(2, 0, -3), new BlockPos(-2, 0, 3), new BlockPos(-2, 0, -3),
            new BlockPos(3, 1, 0), new BlockPos(-3, 1, 0), new BlockPos(0, 1, 3), new BlockPos(0, 1, -3));
    // 下标对应 PILLAR_OFFSETS 的三段：0~3、4~11、12~15
    private static final int[] PILLAR_MIN_TIER = {0, 1, 2};

    public static final List<BlockPos> VOID_STONE_OFFSETS = List.of(
            new BlockPos(0, -1, 0), new BlockPos(2, -1, 0), new BlockPos(-2, -1, 0), new BlockPos(0, -1, -2), new BlockPos(0, -1, 2),
            new BlockPos(3, -1, 1), new BlockPos(3, -1, -1), new BlockPos(-3, -1, 1), new BlockPos(-3, -1, -1),
            new BlockPos(1, -1, 3), new BlockPos(-1, -1, 3), new BlockPos(1, -1, -3), new BlockPos(-1, -1, -3));
    public static final List<BlockPos> GLOWSTONE_OFFSETS = List.of(
            new BlockPos(3, 0, 0), new BlockPos(-3, 0, 0), new BlockPos(0, 0, 3), new BlockPos(0, 0, -3));
    public static final List<BlockPos> MITHRILINE_PLATING_OFFSETS = List.of(
            new BlockPos(2, 0, 2), new BlockPos(-2, 0, 2), new BlockPos(2, 0, -2), new BlockPos(-2, 0, -2));
    public static final List<BlockPos> PALE_PLATING_OFFSETS = List.of(
            new BlockPos(1, -1, 0), new BlockPos(-1, -1, 0), new BlockPos(0, -1, 1), new BlockPos(0, -1, -1),
            new BlockPos(2, -1, 1), new BlockPos(2, -1, -1), new BlockPos(-2, -1, 1), new BlockPos(-2, -1, -1),
            new BlockPos(1, -1, 2), new BlockPos(1, -1, -2), new BlockPos(-1, -1, 2), new BlockPos(-1, -1, -2),
            new BlockPos(3, -1, 2), new BlockPos(3, -1, -2), new BlockPos(-3, -1, 2), new BlockPos(-3, -1, -2),
            new BlockPos(2, -1, 3), new BlockPos(2, -1, -3), new BlockPos(-2, -1, 3), new BlockPos(-2, -1, -3));

    private static final String LEGEND = "structure.essentialcraft5.demonic_pentacle.";

    public static final StructurePattern.Rule PENTACLE_RULE = StructurePattern.Rule.block(DEMONIC_PENTACLE);
    public static final StructurePattern.Rule VOID_STONE_RULE = StructurePattern.Rule.block(ECVoid.VOID_STONE, LEGEND + "void_stone");
    public static final StructurePattern.Rule PALE_PLATING_RULE = StructurePattern.Rule.block(ECAlloys.PALE_PLATING, LEGEND + "pale_plating");
    public static final StructurePattern.Rule MITHRILINE_PLATING_RULE =
            StructurePattern.Rule.block(ECMithriline.MITHRILINE_PLATING, LEGEND + "mithriline_plating");
    public static final StructurePattern.Rule GLOWSTONE_RULE = StructurePattern.Rule.block(() -> Blocks.GLOWSTONE);
    public static final List<StructurePattern.Rule> PILLAR_RULES = List.of(
            MithrilineCrystalPillarBlock.pillarRule(PILLAR_MIN_TIER[0],
                    () -> ECMithriline.MITHRILINE_CRYSTAL_PILLAR.get().defaultBlockState(), LEGEND + "pillar"),
            MithrilineCrystalPillarBlock.pillarRule(PILLAR_MIN_TIER[1],
                    () -> ECPentacle.PALE_CRYSTAL_PILLAR.get().defaultBlockState(), LEGEND + "pale_pillar"),
            MithrilineCrystalPillarBlock.pillarRule(PILLAR_MIN_TIER[2],
                    () -> ECCrystalPillars.VOID_CRYSTAL_PILLAR.get().defaultBlockState(), LEGEND + "void_pillar"));

    // 写字面值不引用 STRUCTURE_ID：手册校验脚本按字面值找登记处
    public static final StructurePattern STRUCTURE = StructurePatterns.register(EssentialCraft5.id("demonic_pentacle"), pattern());

    private ECDemon() {
    }

    public static void init() {
        ECEntities.attributes(DEMON, DemonEntity::createAttributes);
        ECConfig.general(Config::define);
        DemonStanding.init();
    }

    public static StructurePattern.Rule pillarRule(int index) {
        return PILLAR_RULES.get(index < 4 ? 0 : index < 12 ? 1 : 2);
    }

    private static StructurePattern pattern() {
        StructurePattern.Builder builder = StructurePattern.builder().at(0, 0, 0, PENTACLE_RULE);
        put(builder, VOID_STONE_OFFSETS, VOID_STONE_RULE);
        put(builder, PALE_PLATING_OFFSETS, PALE_PLATING_RULE);
        put(builder, GLOWSTONE_OFFSETS, GLOWSTONE_RULE);
        put(builder, MITHRILINE_PLATING_OFFSETS, MITHRILINE_PLATING_RULE);
        for (int i = 0; i < PILLAR_OFFSETS.size(); i++) {
            BlockPos offset = PILLAR_OFFSETS.get(i);
            builder.at(offset.getX(), offset.getY(), offset.getZ(), pillarRule(i));
        }
        return builder.build();
    }

    private static void put(StructurePattern.Builder builder, List<BlockPos> offsets, StructurePattern.Rule rule) {
        for (BlockPos offset : offsets) {
            builder.at(offset.getX(), offset.getY(), offset.getZ(), rule);
        }
    }

    // 默认值照原作。GameTest 用 setTestOverrides，不碰真配置，设、用、置回都在同一段同步代码里
    public static final class Config {

        public static ModConfigSpec.IntValue summonEspe;
        public static ModConfigSpec.IntValue rewardMin;
        public static ModConfigSpec.IntValue rewardMax;
        public static ModConfigSpec.IntValue clearRadius;
        public static ModConfigSpec.IntValue clearInterval;
        public static ModConfigSpec.DoubleValue explosionPower;

        @Nullable
        private static Integer testSummonEspe;
        @Nullable
        private static Integer testRewardMin;
        @Nullable
        private static Integer testRewardMax;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.comment("Demonic pentacle and demons.", "恶魔五芒星与恶魔").push("demon");
            summonEspe = builder.comment("ESPE drawn from the pentacle's 16 crystal pillars to summon a demon (raw ESPE, no pentacle discount).",
                            "召唤一只恶魔从五芒星的 16 根水晶柱里抽多少 ESPE（按柱子里的原始 ESPE 算，不打折）")
                    .defineInRange("summon_espe", 666, 0, 160_000);
            rewardMin = builder.comment("Fewest Ackronite Ingots a demon pays for a finished trade.", "成交一次最少给几个阿克罗尼特锭")
                    .defineInRange("reward_min", 3, 1, 64);
            rewardMax = builder.comment("Most Ackronite Ingots a demon pays for a finished trade.", "成交一次最多给几个阿克罗尼特锭")
                    .defineInRange("reward_max", 8, 1, 64);
            clearRadius = builder.comment("Reach (blocks) of a demon's monster clearing around itself; 0 = demons do not clear monsters.",
                            "恶魔清怪的范围（以它为中心往外几格）；0 = 不清怪")
                    .defineInRange("clear_radius", 12, 0, 16);
            clearInterval = builder.comment("Ticks between two clearing strikes of the same demon (one monster per strike).",
                            "同一只恶魔两次清怪之间隔多少 tick（每次打一只）")
                    .defineInRange("clear_interval", 20, 10, 1200);
            explosionPower = builder.comment("Power of the explosion at the struck monster's feet (2 = original; 0 = no explosion). It never breaks blocks and only hurts monsters a demon would strike.",
                            "清怪时在怪脚下爆炸的威力（原作 2；0 = 不爆炸）。不破坏方块，只伤恶魔本来就会打的那类怪")
                    .defineInRange("explosion_power", 2D, 0D, 8D);
            DemonStanding.Config.define(builder);
            builder.pop();
        }

        public static int summonEspe() {
            return testSummonEspe != null ? testSummonEspe : ECConfig.get(summonEspe);
        }

        /** 报酬下限（上下限填反时取两者中小的） */
        public static int rewardMin() {
            return Math.min(rawRewardMin(), rawRewardMax());
        }

        /** 报酬上限（上下限填反时取两者中大的） */
        public static int rewardMax() {
            return Math.max(rawRewardMin(), rawRewardMax());
        }

        private static int rawRewardMin() {
            return testRewardMin != null ? testRewardMin : ECConfig.get(rewardMin);
        }

        private static int rawRewardMax() {
            return testRewardMax != null ? testRewardMax : ECConfig.get(rewardMax);
        }

        public static int clearRadius() {
            return ECConfig.get(clearRadius);
        }

        public static int clearInterval() {
            return ECConfig.get(clearInterval);
        }

        public static float explosionPower() {
            return (float) ECConfig.get(explosionPower);
        }

        // 清怪参数不在这里，按恶魔逐只覆盖（DemonEntity.setTestClearOverrides）：恶魔跨多刻活着，全局覆盖会影响同一 batch 里别的测试
        public static void setTestOverrides(@Nullable Integer summon, @Nullable Integer minReward, @Nullable Integer maxReward) {
            testSummonEspe = summon;
            testRewardMin = minReward;
            testRewardMax = maxReward;
        }
    }
}
