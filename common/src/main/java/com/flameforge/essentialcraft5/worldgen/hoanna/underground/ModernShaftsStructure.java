package com.flameforge.essentialcraft5.worldgen.hoanna.underground;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

import java.util.Optional;

// 布局完整座挪到海平面以下，高度只在这里定一次，跨区块才一致。
// 原作每区块 0.4% × 离原点打折，/locate 扫 1 000 圈会卡死，改用数据包 random_spread 16 / 8。
public class ModernShaftsStructure extends Structure {

    public static final MapCodec<ModernShaftsStructure> CODEC = Structure.simpleCodec(ModernShaftsStructure::new);

    public ModernShaftsStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        WorldgenRandom random = context.random();
        ChunkGenerator generator = context.chunkGenerator();
        StructurePiecesBuilder builder = new StructurePiecesBuilder();
        ModernShaftPieces.layout(builder, random, chunk.getBlockX(2), chunk.getBlockZ(2));
        int dy = ModernShaftPieces.moveBelowSeaLevel(builder, generator.getSeaLevel(), generator.getMinY(), random);
        return Optional.of(new GenerationStub(new BlockPos(chunk.getMiddleBlockX(), ModernShaftPieces.START_Y + dy, chunk.getMinBlockZ()),
                Either.right(builder)));
    }

    @Override
    public StructureType<?> type() {
        return UndergroundStructures.MODERN_SHAFTS.get();
    }
}
