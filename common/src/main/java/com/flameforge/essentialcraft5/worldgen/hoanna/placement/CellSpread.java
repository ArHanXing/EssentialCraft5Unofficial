package com.flameforge.essentialcraft5.worldgen.hoanna.placement;

import com.flameforge.essentialcraft5.registry.ECHoannaFramework;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

// 中景观、里程碑只靠 rarity 会扎堆（相邻区块各掷各的），所以切成格子每格挑一个区块，挑中的两两至少隔 separation + 1 个区块。
// 哈希和原版 getPotentialStructureChunk（LINEAR）同一套；pick、isCellChunk 和世界生成时的判定一模一样，普查、勘测图直接调。
public final class CellSpread extends PlacementFilter {

    /** 先在 MapCodec 上校验再转 Codec（同原版 random_spread）：这样 type 分派时字段和 type 平铺在一层，不会要一个 value 包着 */
    public static final MapCodec<CellSpread> CODEC = RecordCodecBuilder.<CellSpread>mapCodec(instance -> instance.group(
                    ExtraCodecs.POSITIVE_INT.fieldOf("spacing").forGetter(CellSpread::spacing),
                    ExtraCodecs.NON_NEGATIVE_INT.fieldOf("separation").forGetter(CellSpread::separation),
                    Codec.INT.fieldOf("salt").forGetter(CellSpread::salt))
            .apply(instance, CellSpread::new))
            .flatXmap(CellSpread::validate, CellSpread::validate);

    /** 和原版 random_spread 的 spacing 上限一样 */
    public static final int MAX_SPACING = 4096;

    private final int spacing;
    private final int separation;
    private final int salt;

    public CellSpread(int spacing, int separation, int salt) {
        this.spacing = spacing;
        this.separation = separation;
        this.salt = salt;
    }

    private static DataResult<CellSpread> validate(CellSpread spread) {
        if (spread.spacing > MAX_SPACING) {
            return DataResult.error(() -> "cell_spread 的 spacing 不能超过 " + MAX_SPACING + "：" + spread.spacing);
        }
        if (spread.separation < 0 || spread.spacing <= spread.separation) {
            return DataResult.error(() -> "cell_spread 要 spacing > separation ≥ 0，实际 spacing " + spread.spacing + "、separation " + spread.separation);
        }
        return DataResult.success(spread);
    }

    public int spacing() {
        return spacing;
    }

    public int separation() {
        return separation;
    }

    public int salt() {
        return salt;
    }

    // 调用方保证 spacing > separation ≥ 0
    public static ChunkPos pick(long worldSeed, int cellX, int cellZ, int spacing, int separation, int salt) {
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureWithSalt(worldSeed, cellX, cellZ, salt);
        int range = spacing - separation;
        int dx = random.nextInt(range);
        int dz = random.nextInt(range);
        return new ChunkPos(cellX * spacing + dx, cellZ * spacing + dz);
    }

    public static boolean isCellChunk(long worldSeed, int chunkX, int chunkZ, int spacing, int separation, int salt) {
        ChunkPos picked = pick(worldSeed, Math.floorDiv(chunkX, spacing), Math.floorDiv(chunkZ, spacing), spacing, separation, salt);
        return picked.x == chunkX && picked.z == chunkZ;
    }

    public boolean test(long worldSeed, int chunkX, int chunkZ) {
        return isCellChunk(worldSeed, chunkX, chunkZ, spacing, separation, salt);
    }

    @Override
    protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos pos) {
        return test(context.getLevel().getSeed(), SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
    }

    @Override
    public PlacementModifierType<?> type() {
        return ECHoannaFramework.CELL_SPREAD.get();
    }
}
