package com.flameforge.essentialcraft5.worldgen.hoanna.underground;

import com.flameforge.essentialcraft5.worldgen.hoanna.HoannaStructurePiece;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

import java.util.Optional;

// 高度 6~32 沿用原作 1.12 的绝对高度，海纳尔 min_y −64，不用抬。
// 出口烟囱的地面高度只在布局后算一次，不在 postProcess 里按区块各算：原作跨两个区块的房间只有一边搜得到地面，出半截烟囱。
public class OldCatacombsStructure extends Structure {

    public static final MapCodec<OldCatacombsStructure> CODEC = Structure.simpleCodec(OldCatacombsStructure::new);

    public OldCatacombsStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        WorldgenRandom random = context.random();
        int x = chunk.getMinBlockX() + 2;
        int z = chunk.getMinBlockZ() + 2;
        int y = random.nextIntBetweenInclusive(OldCatacombsPieces.MIN_Y, OldCatacombsPieces.MAX_Y);
        StructurePiecesBuilder builder = new StructurePiecesBuilder();
        OldCatacombsPieces.layout(builder, random, x, y, z);
        OldCatacombsPieces.addExits(builder,
                (px, pz) -> HoannaStructurePiece.groundYAt(context, px, pz, Heightmap.Types.WORLD_SURFACE_WG));
        return Optional.of(new GenerationStub(new BlockPos(x + 2, y, z + 2), Either.right(builder)));
    }

    @Override
    public StructureType<?> type() {
        return UndergroundStructures.OLD_CATACOMBS.get();
    }
}
