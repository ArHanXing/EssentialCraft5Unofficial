package com.flameforge.essentialcraft5.worldgen.hoanna.feature;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

// 放在 surface_structures 这一步、在植被之前：营地中间的雪地上不长草，陨坑里照常长枯树、仙人掌
public class MidscapeFeature extends Feature<NoneFeatureConfiguration> {

    public static final int GROUND_SEARCH = 16;

    public MidscapeFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        ChunkPos chunk = new ChunkPos(context.origin());
        int x = HoannaMidscape.centerX(chunk);
        int z = HoannaMidscape.centerZ(chunk);
        int seaLevel = context.chunkGenerator().getSeaLevel();
        HoannaMidscape.Kind kind = HoannaMidscape.kindFor(sampleBiome(level, x, z, seaLevel), chunk.x, chunk.z);
        if (kind == null || HoannaMidscape.blockedByStructures(level, chunk, 1)) {
            return false;
        }
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
        int ground = FeatureSupport.groundY(level, x, z, top, top - GROUND_SEARCH);
        if (ground == Integer.MIN_VALUE) {
            return false;
        }
        BoundingBox box = FeatureSupport.writableBox(level, context.origin());
        return HoannaMidscape.place(kind, level, box, new BlockPos(x, ground, z), HoannaMidscape.seedFor(level.getSeed(), chunk), seaLevel);
    }

    // 和普查、结构预测采样同一个点，结论才一致
    public static Holder<Biome> sampleBiome(WorldGenLevel level, int x, int z, int seaLevel) {
        return level.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(seaLevel), QuartPos.fromBlock(z));
    }
}
