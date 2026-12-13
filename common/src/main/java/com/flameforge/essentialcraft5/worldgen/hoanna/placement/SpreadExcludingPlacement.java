package com.flameforge.essentialcraft5.worldgen.hoanna.placement;

import com.flameforge.essentialcraft5.registry.ECHoannaFramework;
import com.flameforge.essentialcraft5.worldgen.hoanna.StructureForecast;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Vec3i;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;

// 原版 exclusion_zone 一个结构集只能排一个别的集，宝库、前哨都要同时离另外两种 8 区块以上，只排一个的话群系交界处会挨得很近。
// 挑中的区块还要过对方的群系判定才挡人：原版不看群系，宝库格子大半落在海里不生成也照样挡，实测只有推算的四到七成。
// 群系以外的拒绝不看：宁可多挡，不为每个候选再算别人的噪声列。
public class SpreadExcludingPlacement extends RandomSpreadStructurePlacement {

    // 前五个字段照抄 StructurePlacement.placementCodec：它返回的是五元组，接不下九个字段。
    // 先在 MapCodec 上校验再转 Codec，type 分派时字段才和 type 平铺在一层。
    @SuppressWarnings("deprecation")
    public static final Codec<SpreadExcludingPlacement> CODEC = RecordCodecBuilder.<SpreadExcludingPlacement>mapCodec(instance -> instance.group(
                    Vec3i.offsetCodec(16).optionalFieldOf("locate_offset", Vec3i.ZERO).forGetter(SpreadExcludingPlacement::locateOffset),
                    StructurePlacement.FrequencyReductionMethod.CODEC.optionalFieldOf("frequency_reduction_method",
                            StructurePlacement.FrequencyReductionMethod.DEFAULT).forGetter(SpreadExcludingPlacement::frequencyReductionMethod),
                    Codec.floatRange(0F, 1F).optionalFieldOf("frequency", 1F).forGetter(SpreadExcludingPlacement::frequency),
                    ExtraCodecs.NON_NEGATIVE_INT.fieldOf("salt").forGetter(SpreadExcludingPlacement::salt),
                    StructurePlacement.ExclusionZone.CODEC.optionalFieldOf("exclusion_zone").forGetter(SpreadExcludingPlacement::exclusionZone),
                    Codec.intRange(0, 4096).fieldOf("spacing").forGetter(RandomSpreadStructurePlacement::spacing),
                    Codec.intRange(0, 4096).fieldOf("separation").forGetter(RandomSpreadStructurePlacement::separation),
                    RandomSpreadType.CODEC.optionalFieldOf("spread_type", RandomSpreadType.LINEAR).forGetter(RandomSpreadStructurePlacement::spreadType),
                    StructurePlacement.ExclusionZone.CODEC.listOf().fieldOf("exclusion_zones").forGetter(SpreadExcludingPlacement::exclusionZones))
            .apply(instance, SpreadExcludingPlacement::new))
            .flatXmap(SpreadExcludingPlacement::validate, SpreadExcludingPlacement::validate).codec();

    // 海纳尔七个群系的深度参数都是 [0, 1]、偏移都是 0，群系和 y 无关；结构放置状态里没有生成器，拿不到海平面，只能写成常量
    public static final int BIOME_SAMPLE_Y = 63;

    /** {@code ChunkGeneratorStructureState.biomeSource}（私有、没有取值方法；SRG 名 f_254681_，开发环境由 Forge 映射成明文名） */
    private static final Field BIOME_SOURCE = ObfuscationReflectionHelper.findField(ChunkGeneratorStructureState.class, "f_254681_");

    private final List<StructurePlacement.ExclusionZone> exclusionZones;

    @SuppressWarnings("deprecation")
    public SpreadExcludingPlacement(Vec3i locateOffset, StructurePlacement.FrequencyReductionMethod method, float frequency, int salt,
                                    Optional<StructurePlacement.ExclusionZone> exclusionZone, int spacing, int separation, RandomSpreadType spreadType,
                                    List<StructurePlacement.ExclusionZone> exclusionZones) {
        super(locateOffset, method, frequency, salt, exclusionZone, spacing, separation, spreadType);
        this.exclusionZones = List.copyOf(exclusionZones);
    }

    public SpreadExcludingPlacement(int spacing, int separation, int salt, List<StructurePlacement.ExclusionZone> exclusionZones) {
        this(Vec3i.ZERO, StructurePlacement.FrequencyReductionMethod.DEFAULT, 1F, salt, Optional.empty(), spacing, separation, RandomSpreadType.LINEAR,
                exclusionZones);
    }

    private static DataResult<SpreadExcludingPlacement> validate(SpreadExcludingPlacement placement) {
        return placement.spacing() <= placement.separation()
                ? DataResult.error(() -> "spread_excluding 的 spacing 要大于 separation（" + placement.spacing() + " / " + placement.separation() + "）")
                : DataResult.success(placement);
    }

    public List<StructurePlacement.ExclusionZone> exclusionZones() {
        return exclusionZones;
    }

    @Override
    public boolean isStructureChunk(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
        return super.isStructureChunk(state, chunkX, chunkZ) && !excluded(state, chunkX, chunkZ);
    }

    // 对方也是 spread_excluding 时只看它的格子和原版那几步、不看它的排除列表：互相排除的两个集会回头互查，挨得近就无限递归，生成线程直接崩。
    // 这样挨得近、群系都对的一对两边都不放，和「两两中心距 ≥ 8」一致。
    public boolean excluded(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
        for (StructurePlacement.ExclusionZone zone : exclusionZones) {
            if (anyInRange(state, zone.otherSet(), chunkX, chunkZ, zone.chunkCount())) {
                return true;
            }
        }
        return false;
    }

    private static boolean anyInRange(ChunkGeneratorStructureState state, Holder<StructureSet> otherSet, int chunkX, int chunkZ, int range) {
        StructurePlacement other = otherSet.value().placement();
        for (int x = chunkX - range; x <= chunkX + range; x++) {
            for (int z = chunkZ - range; z <= chunkZ + range; z++) {
                boolean hit = other instanceof SpreadExcludingPlacement spread ? spread.baseStructureChunk(state, x, z) : other.isStructureChunk(state, x, z);
                if (hit && otherBiomeAllows(state, otherSet, x, z)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean otherBiomeAllows(ChunkGeneratorStructureState state, Holder<StructureSet> otherSet, int chunkX, int chunkZ) {
        ChunkPos chunk = new ChunkPos(chunkX, chunkZ);
        Holder<Biome> biome = biomeSource(state).getNoiseBiome(QuartPos.fromBlock(StructureForecast.sampleX(chunk)), QuartPos.fromBlock(BIOME_SAMPLE_Y),
                QuartPos.fromBlock(StructureForecast.sampleZ(chunk)), state.randomState().sampler());
        for (StructureSet.StructureSelectionEntry entry : otherSet.value().structures()) {
            if (entry.structure().value().biomes().contains(biome)) {
                return true;
            }
        }
        return false;
    }

    private static BiomeSource biomeSource(ChunkGeneratorStructureState state) {
        try {
            return (BiomeSource) BIOME_SOURCE.get(state);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("读不到 ChunkGeneratorStructureState 的群系源", e);
        }
    }

    public boolean baseStructureChunk(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
        return super.isStructureChunk(state, chunkX, chunkZ);
    }

    public boolean isCellChunk(long worldSeed, int chunkX, int chunkZ) {
        ChunkPos picked = getPotentialStructureChunk(worldSeed, chunkX, chunkZ);
        return picked.x == chunkX && picked.z == chunkZ;
    }

    @Override
    public StructurePlacementType<?> type() {
        return ECHoannaFramework.SPREAD_EXCLUDING.get();
    }
}
