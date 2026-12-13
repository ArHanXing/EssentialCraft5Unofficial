package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECBlocks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;

// 顺序照原作 createFancyBlock 的调用；ordinal() 只在 values() 遍历里用，没存盘、没走网络，中间插行不影响旧存档。
// 加底材时 tools/gen/fancy_recipes.py 的表里加同一行再重跑。花纹比底材弱是原作设计。
// 抗爆照原作先 setResistance 后 setHardness，用 legacyResistance(硬度, 抗爆, true) 换算。
// 霜冻石：1.12 的 GLASS 不要求工具、不算不透明材料，所以空手可挖、不导红石；地图色取冰（原作是 AIR，地图上透明）。
public enum FancyMaterial {

    MRU("mru", "mru", "magical_slag", 1F, 100F, MapColor.STONE, false),
    CONCRETE("concrete", "concrete", "concrete", 1F, 5F, MapColor.STONE, false),
    FORTIFIED_STONE("fortified_stone", "fortifiedstone", "fortified_stone", 1.5F, 8F, MapColor.STONE, false),
    COLD_STONE("cold_stone", "coldstone", "cold_stone", 0.7F, 1F, MapColor.ICE, true),
    MAGIC_PLATING("magic_plating", "magicplating", "magic_plating", 2F, 8F, MapColor.STONE, false),
    PALE_PLATING("pale_plating", "paleplating", "pale_plating", 2F, 8F, MapColor.STONE, false),
    // 抗爆 16.8 比虚空石本身的 90 弱得多，照原作
    VOID_STONE("void_stone", "voidstone", "void_stone", 3F, 28F, MapColor.STONE, false),
    MITHRILINE_PLATING("mithriline_plating", "mithrilineplating", "mithriline_plating", 3F, 100F, MapColor.STONE, false),
    DEMONIC_PLATING("demonic_plating", "demonicplating", "demonic_plating", 3F, 100F, MapColor.STONE, false);

    /** 花纹霜冻石给冷凝器的冷值（原作 BlockFancy.getColdModifier 对霜冻石那一行返回 0.5） */
    public static final float COLD_STONE_COLD = 0.5F;

    private final String id;
    private final String texture;
    private final ResourceLocation source;
    private final float hardness;
    private final float legacyResistance;
    private final MapColor mapColor;
    private final boolean glassy;

    FancyMaterial(String id, String texture, String source, float hardness, float legacyResistance, MapColor mapColor, boolean glassy) {
        this.id = id;
        this.texture = texture;
        this.source = EssentialCraft5.id(source);
        this.hardness = hardness;
        this.legacyResistance = legacyResistance;
        this.mapColor = mapColor;
        this.glassy = glassy;
    }

    public String id() {
        return id;
    }

    public String texture() {
        return "block/fancyblocks/" + texture;
    }

    // 配方由 tools/gen/fancy_recipes.py 生成，两边的表要一致
    public ResourceLocation source() {
        return source;
    }

    public float hardness() {
        return hardness;
    }

    public float resistance() {
        return ECBlocks.legacyResistance(hardness, legacyResistance, true);
    }

    public boolean glassy() {
        return glassy;
    }

    public float coldModifier() {
        return this == COLD_STONE ? COLD_STONE_COLD : 0F;
    }

    public BlockBehaviour.Properties properties() {
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
                .mapColor(mapColor)
                .strength(hardness, resistance());
        if (glassy) {
            return properties
                    .instrument(NoteBlockInstrument.HAT)
                    .sound(SoundType.GLASS)
                    .isValidSpawn((state, level, pos, type) -> false)
                    .isRedstoneConductor((state, level, pos) -> false);
        }
        return properties
                .instrument(NoteBlockInstrument.BASEDRUM)
                .sound(SoundType.STONE)
                .requiresCorrectToolForDrops();
    }
}
