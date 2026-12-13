package com.flameforge.essentialcraft5.worldgen.hoanna.underground;

import com.flameforge.essentialcraft5.registry.ECHoannaStructures;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.neoforge.registries.DeferredHolder;

// 注册名上线后不能改：结构类型 id 写在数据包的 type 里，拼件类型 id 写进区块存档的结构起点，改名后旧存档读不回这些拼件。
// 由 ECHoannaStructures.init() 调 init()，静态字段赶在 RegisterEvent 之前登记。
public final class UndergroundStructures {

    public static final DeferredHolder<StructureType<?>, StructureType<OldCatacombsStructure>> OLD_CATACOMBS =
            ECHoannaStructures.structureType("old_catacombs", OldCatacombsStructure.CODEC);
    public static final DeferredHolder<StructureType<?>, StructureType<ModernShaftsStructure>> MODERN_SHAFTS =
            ECHoannaStructures.structureType("modern_shafts", ModernShaftsStructure.CODEC);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> CATACOMB_ROOM =
            ECHoannaStructures.contextlessPiece("catacomb_room", OldCatacombsPieces.Room::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> CATACOMB_CORRIDOR =
            ECHoannaStructures.contextlessPiece("catacomb_corridor", OldCatacombsPieces.Corridor::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> CATACOMB_EXIT =
            ECHoannaStructures.contextlessPiece("catacomb_exit", OldCatacombsPieces.Exit::new);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> SHAFT_ROOM =
            ECHoannaStructures.contextlessPiece("shaft_room", ModernShaftPieces.Room::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> SHAFT_CORRIDOR =
            ECHoannaStructures.contextlessPiece("shaft_corridor", ModernShaftPieces.Corridor::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> SHAFT_CROSSING =
            ECHoannaStructures.contextlessPiece("shaft_crossing", ModernShaftPieces.Crossing::new);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> SHAFT_STAIRS =
            ECHoannaStructures.contextlessPiece("shaft_stairs", ModernShaftPieces.Stairs::new);

    private UndergroundStructures() {
    }

    // 空方法，只为触发本类加载、登记静态字段
    public static void init() {
    }

    // 展示厅、测试用，正常生成不走这里。同 /place structure：群系谓词恒真，只算布局不放方块
    public static StructureStart generateAt(ServerLevel level, ResourceLocation structureId, ChunkPos chunk, long seed) {
        Structure structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(structureId);
        if (structure == null) {
            return StructureStart.INVALID_START;
        }
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        return structure.generate(level.registryAccess(), generator, generator.getBiomeSource(), level.getChunkSource().randomState(),
                level.getStructureManager(), seed, chunk, 0, level, biome -> true);
    }

    // 会同步加载 (2r + 1)² 个区块，只在主线程上调。
    // 用世界的随机，同 /place：箱子、刷怪笼的内容每次不同，方块摆法按拼件种子定死。
    public static int placeAround(ServerLevel level, StructureStart start, ChunkPos chunk, int radius) {
        if (!start.isValid()) {
            return 0;
        }
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        int placed = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                ChunkPos pos = new ChunkPos(chunk.x + dx, chunk.z + dz);
                level.getChunk(pos.x, pos.z);
                BoundingBox chunkBox = new BoundingBox(pos.getMinBlockX(), level.getMinBuildHeight(), pos.getMinBlockZ(), pos.getMaxBlockX(),
                        level.getMaxBuildHeight(), pos.getMaxBlockZ());
                start.placeInChunk(level, level.structureManager(), generator, level.getRandom(), chunkBox, pos);
                placed++;
            }
        }
        return placed;
    }
}
