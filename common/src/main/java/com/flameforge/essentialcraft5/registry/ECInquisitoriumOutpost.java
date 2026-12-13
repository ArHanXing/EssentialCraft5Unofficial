package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.InquisitoriumBeaconBlock;
import com.flameforge.essentialcraft5.block.InquisitoriumDaisBlock;
import com.flameforge.essentialcraft5.command.ECCommands;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.worldgen.hoanna.outpost.OutpostCommands;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredBlock;
import org.jetbrains.annotations.Nullable;

// 信标座生存里只在前哨挖得到；场地里能削平、铺地板的天然方块走 outpost_clearable 标签，数据包可改。
// 结构类型和 4 种拼件在 worldgen/hoanna/outpost/OutpostStructures，由 ECHoannaStructures.init() 调；
// 结构、结构集 JSON 在数据包里，战利品表由 tools/gen/hoanna_loot_outpost.py 出。
// 第十九章解码器改指前哨在 blockentity/GlitchyCoreDecoder.SiteSearch。
public final class ECInquisitoriumOutpost {

    /** 信标座：硬度照审判庭信标（1 / 1），亮度同信标 */
    public static final DeferredBlock<InquisitoriumDaisBlock> INQUISITORIUM_DAIS = ECBlocks.register("inquisitorium_dais",
            () -> new InquisitoriumDaisBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).instrument(NoteBlockInstrument.BASEDRUM)
                    .sound(SoundType.STONE).lightLevel(state -> InquisitoriumBeaconBlock.LIGHT).strength(1F, ECBlocks.legacyResistance(1F, 1F, true))),
            BlockSpec.of(BlockSpec.cubeAll("block/inquisitorium_dais")));

    /** 生成前哨时能削平、铺地板、补地基的天然方块（另外「可替换、不含液体」的一律算，有方块实体的一律不算，见 {@code OutpostPieces.clearable}） */
    public static final TagKey<Block> OUTPOST_CLEARABLE = TagKey.create(Registries.BLOCK, EssentialCraft5.id("outpost_clearable"));

    private ECInquisitoriumOutpost() {
    }

    public static void init() {
        ECConfig.general(Config::define);
        ECCommands.addSubcommand(OutpostCommands::build);
    }

    public static final class Config {

        public static final boolean DEFAULT_DECODER_TARGETS_OUTPOST = true;

        private static ModConfigSpec.BooleanValue decoderTargetsOutpost;
        @Nullable
        private static volatile Boolean testDecoderTargetsOutpost;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.comment("Inquisitorium Outposts in Hoanna's Shadow Corrupted Land.", "海纳尔暗影腐化之地里的审判庭前哨").push("inquisitorium_outpost");
            decoderTargetsOutpost = builder.comment("When a Radiating Chamber decodes a Glitchy Core, the coordinates point at the nearest Inquisitorium Outpost "
                                    + "within the search radius first; only if there is none do they fall back to the nearest Shadow Corrupted Land. "
                                    + "Turn off to always point at the nearest Shadow Corrupted Land.",
                            "辐射仓解码故障核心时，坐标先指搜索半径内最近的一座审判庭前哨，没有才退回最近的暗影腐化之地；关掉就一律指最近的暗影腐化之地")
                    .define("decoder_targets_outpost", DEFAULT_DECODER_TARGETS_OUTPOST);
            builder.pop();
        }

        public static boolean decoderTargetsOutpost() {
            Boolean override = testDecoderTargetsOutpost;
            if (override != null) {
                return override;
            }
            return decoderTargetsOutpost == null ? DEFAULT_DECODER_TARGETS_OUTPOST : ECConfig.get(decoderTargetsOutpost);
        }

        /** GameTest 用：null = 回到配置。同一段同步代码里设、测、置回 */
        public static void setTestDecoderTargetsOutpost(@Nullable Boolean value) {
            testDecoderTargetsOutpost = value;
        }
    }
}
