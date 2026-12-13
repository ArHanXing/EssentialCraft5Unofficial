package com.flameforge.essentialcraft5.worldgen.hoanna;

import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;

// 一次 getBaseColumn 同时出两个高度，和分两次调 getFirstFreeHeight 一样；两个高度不同就是顶上有一层液体。
// 宝库、前哨定高本来就要取这一列，结构预测也用同一列，预测和实际对液体的结论才一样。
public record SurfaceColumn(int surface, int floor) {

    public boolean liquidTop() {
        return surface > floor;
    }

    public static SurfaceColumn of(Structure.GenerationContext context, int x, int z) {
        return sample(context.chunkGenerator(), x, z, context.heightAccessor(), context.randomState());
    }

    public static SurfaceColumn sample(ChunkGenerator generator, int x, int z, LevelHeightAccessor height, RandomState random) {
        NoiseColumn column = generator.getBaseColumn(x, z, height, random);
        int min = height.getMinBuildHeight();
        int surface = min;
        int floor = min;
        boolean surfaceFound = false;
        for (int y = height.getMaxBuildHeight() - 1; y >= min; y--) {
            BlockState state = column.getBlock(y);
            if (!surfaceFound && Heightmap.Types.WORLD_SURFACE_WG.isOpaque().test(state)) {
                surface = y + 1;
                surfaceFound = true;
            }
            if (Heightmap.Types.OCEAN_FLOOR_WG.isOpaque().test(state)) {
                floor = y + 1;
                break;
            }
        }
        return new SurfaceColumn(surface, floor);
    }
}
