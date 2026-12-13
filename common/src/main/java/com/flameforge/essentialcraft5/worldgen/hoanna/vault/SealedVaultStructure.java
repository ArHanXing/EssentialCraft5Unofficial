package com.flameforge.essentialcraft5.worldgen.hoanna.vault;

import com.flameforge.essentialcraft5.worldgen.hoanna.StructureForecast;
import com.flameforge.essentialcraft5.worldgen.hoanna.SurfaceColumn;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePieceAccessor;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

import java.util.List;
import java.util.Optional;

// 顶上是液体（湖、河）的起点不放：井口和碑泡在水里，竖井会灌水。
// step 照旧是 surface_structures：地面上有平台和碑，不改成地下阶段。
public class SealedVaultStructure extends Structure implements StructureForecast.Vetoed {

    public static final MapCodec<SealedVaultStructure> CODEC = simpleCodec(SealedVaultStructure::new);

    public SealedVaultStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    public StructureType<?> type() {
        return VaultStructures.SEALED_VAULT.get();
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (!biomeAllows(context)) {
            return Optional.empty();
        }
        ChunkPos chunk = context.chunkPos();
        int x = chunk.getMiddleBlockX();
        int z = chunk.getMiddleBlockZ();
        // 定高只取起点 1 列（约 3 ms），别再加列；顶上是液体的不放（预测照同一列否决）
        SurfaceColumn column = SurfaceColumn.of(context, x, z);
        if (column.liquidTop()) {
            return Optional.empty();
        }
        int ground = column.surface();
        VaultLayout.Plan plan = VaultLayout.plan(x, ground, z, context.heightAccessor().getMinBuildHeight());
        WorldgenRandom random = context.random();
        long seed = random.nextLong();
        // 生成桩放在群系采样点上：原版还会按桩的位置再判一次群系，和 biomeAllows、结构预测对的是同一点
        return Optional.of(new GenerationStub(new BlockPos(StructureForecast.sampleX(chunk), ground, StructureForecast.sampleZ(chunk)),
                builder -> addPieces(builder, plan, seed)));
    }

    // 拼件顺序就是同一区块里写的顺序：前厅 → 井 → 宝库室 → 平台和碑。
    // 缺损种子、谜题种子都从 seed 派生，同一座宝库每次布局都一样。
    public static void addPieces(StructurePieceAccessor builder, VaultLayout.Plan plan, long seed) {
        RandomSource random = RandomSource.create(seed);
        long puzzle = random.nextLong();
        builder.addPiece(VaultPieces.Antechamber.of(plan, random.nextLong(), puzzle));
        builder.addPiece(VaultPieces.Shaft.of(plan, random.nextLong()));
        builder.addPiece(VaultPieces.Chamber.of(plan, random.nextLong(), puzzle));
        builder.addPiece(VaultPieces.Stele.of(plan, random.nextLong()));
    }

    // 展示厅、GameTest 用：不登记结构起点，/locate 和勘测图找不到它；会同步加载包围盒碰到的区块
    public static BlockPos placeDirect(ServerLevel level, int ox, int ground, int oz, long seed) {
        VaultLayout.Plan plan = VaultLayout.plan(ox, ground, oz, level.getMinBuildHeight());
        StructurePiecesBuilder builder = new StructurePiecesBuilder();
        addPieces(builder, plan, seed);
        List<StructurePiece> pieces = builder.build().pieces();
        BoundingBox bounds = plan.bounds();
        for (int cx = SectionPos.blockToSectionCoord(bounds.minX()); cx <= SectionPos.blockToSectionCoord(bounds.maxX()); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(bounds.minZ()); cz <= SectionPos.blockToSectionCoord(bounds.maxZ()); cz++) {
                ChunkPos chunk = new ChunkPos(cx, cz);
                level.getChunk(cx, cz);
                BoundingBox chunkBox = new BoundingBox(chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ(),
                        chunk.getMaxBlockX(), level.getMaxBuildHeight() - 1, chunk.getMaxBlockZ());
                for (StructurePiece piece : pieces) {
                    if (piece.getBoundingBox().intersects(chunkBox)) {
                        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), chunkBox, chunk,
                                new BlockPos(ox, ground, oz));
                    }
                }
            }
        }
        return plan.core();
    }

    // 和 findGenerationPoint 同一列、同一个判定
    @Override
    public StructureForecast.StartVeto forecastVeto() {
        return new StructureForecast.StartVeto((world, chunk) -> SurfaceColumn.sample(world.generator(), chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(),
                world.height(), world.randomState()).liquidTop(), true);
    }

    // 别改回区块中心：预测（勘测图、普查）按最小角 +4 采样，两点群系不同时预测会对不上实际生成
    public static boolean biomeAllows(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int y = context.chunkGenerator().getSeaLevel();
        Holder<Biome> biome = context.chunkGenerator().getBiomeSource().getNoiseBiome(QuartPos.fromBlock(StructureForecast.sampleX(chunk)), QuartPos.fromBlock(y),
                QuartPos.fromBlock(StructureForecast.sampleZ(chunk)), context.randomState().sampler());
        return context.validBiome().test(biome);
    }
}
