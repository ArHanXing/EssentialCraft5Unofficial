package com.flameforge.essentialcraft5.worldgen;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.MRUPresenceEntity;
import com.flameforge.essentialcraft5.entity.mob.MRUGolemTrigger;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.neoforge.common.MonsterRoomHooks;

import java.util.ArrayList;
import java.util.List;

// 前面加了 rarity_filter 1/16：不加时 1.18 以后地形高，实测比原作 1.12 密一倍、几乎全是埋着的笼子，刷怪笼是原版的 8~11 倍。
// 加了以后约每 190~260 区块一座，刷怪笼约为原版的 50%~68%；海纳尔另有 elder_mrucu_hoanna（rarity 3，约每 32 区块一座）。
// 残卷池加在自己的箱子表里、引用原版地牢表，不直接注入原版地牢表，否则原版地牢也出残卷；已生成没开的箱子照旧表。
// 刷怪笼保留：原版地牢式的，笼子埋在石头里没挖空，多半刷不出怪。聚集体 alwaysStay，MRU 归零也不能消失。
public class ElderMRUCUFeature extends Feature<NoneFeatureConfiguration> {

    private static final int FLAGS = Block.UPDATE_CLIENTS;
    private static final int MIN_MRU = 5000;
    private static final int MRU_RANGE = 5000;
    public static final ResourceLocation CHEST_LOOT = EssentialCraft5.id("chests/elder_mrucu");

    public ElderMRUCUFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();
        return switch (random.nextInt(4)) {
            case 0 -> placePlatform(level, random, origin);
            case 1 -> placeChestPlatform(level, random, origin);
            case 2 -> placeLavaPlatform(level, random, origin);
            default -> placeCage(level, random, origin);
        };
    }

    private boolean placePlatform(WorldGenLevel level, RandomSource random, BlockPos origin) {
        if (!canGenerateAt(level, origin, 4, true)) {
            return false;
        }
        List<BlockPos> connecting = new ArrayList<>();
        for (int x = 0; x <= 4; ++x) {
            for (int z = 0; z <= 4; ++z) {
                level.setBlock(origin.offset(x, 0, z), Blocks.STONE_BRICKS.defaultBlockState(), FLAGS);
                if (x == 0 || x == 4 || z == 0 || z == 4) {
                    wall(level, origin.offset(x, 1, z), connecting);
                }
                if (x == 2 && z == 2) {
                    level.setBlock(origin.offset(x, 1, z), Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), FLAGS);
                    spawnPresence(level, random, origin, x, z);
                }
            }
        }
        updateShapes(level, connecting);
        return true;
    }

    private boolean placeChestPlatform(WorldGenLevel level, RandomSource random, BlockPos origin) {
        if (!canGenerateAt(level, origin, 8, true)) {
            return false;
        }
        List<BlockPos> connecting = new ArrayList<>();
        for (int x = 0; x <= 8; ++x) {
            for (int z = 0; z <= 8; ++z) {
                level.setBlock(origin.offset(x, 0, z), randomBricks(random), FLAGS);
                if (x == 0 || x == 8 || z == 0 || z == 8) {
                    wall(level, origin.offset(x, 1, z), connecting);
                }
                if (x == 4 && z == 4) {
                    level.setBlock(origin.offset(x, 1, z), Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), FLAGS);
                    spawnPresence(level, random, origin, x, z);
                }
                if (isInnerCorner(x, z)) {
                    chest(level, random, origin.offset(x, 1, z), Direction.WEST);
                }
            }
        }
        updateShapes(level, connecting);
        return true;
    }

    private boolean placeLavaPlatform(WorldGenLevel level, RandomSource random, BlockPos origin) {
        if (!canGenerateAt(level, origin, 8, true)) {
            return false;
        }
        List<BlockPos> connecting = new ArrayList<>();
        for (int x = 0; x <= 8; ++x) {
            for (int z = 0; z <= 8; ++z) {
                level.setBlock(origin.offset(x, 0, z), randomBricks(random), FLAGS);
                level.setBlock(origin.offset(x, 1, z), randomBricks(random), FLAGS);
                if (x == 0 || x == 8 || z == 0 || z == 8) {
                    wall(level, origin.offset(x, 2, z), connecting);
                }
                if (x == 0 && z == 0) {
                    level.setBlock(origin.offset(x, 2, z), Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), FLAGS);
                    connecting.remove(origin.offset(x, 2, z));
                    spawnPresence(level, random, origin, x, z);
                }
                if (x != 7 && x != 1 && z != 7 && z != 1 && (x == 2 || x == 6 || z == 2 || z == 6)) {
                    wall(level, origin.offset(x, 2, z), connecting);
                }
                if (x != 8 && x != 0 && z != 8 && z != 0 && (x == 1 || x == 7 || z == 1 || z == 7)) {
                    level.setBlock(origin.offset(x, 1, z), Blocks.LAVA.defaultBlockState(), FLAGS);
                }
            }
        }
        updateShapes(level, connecting);
        return true;
    }

    private boolean placeCage(WorldGenLevel level, RandomSource random, BlockPos origin) {
        if (!canGenerateAt(level, origin, 8, false)) {
            return false;
        }
        List<BlockPos> connecting = new ArrayList<>();
        for (int x = 0; x <= 8; ++x) {
            for (int z = 0; z <= 8; ++z) {
                level.setBlock(origin.offset(x, 0, z), randomBricks(random), FLAGS);
                level.setBlock(origin.offset(x, 4, z), randomBricks(random), FLAGS);
                boolean edge = x == 0 || x == 8 || z == 0 || z == 8;
                boolean corner = (x == 0 || x == 8) && (z == 0 || z == 8);
                if (edge) {
                    level.setBlock(origin.offset(x, 2, z), randomBricks(random), FLAGS);
                    if (corner) {
                        level.setBlock(origin.offset(x, 1, z), randomBricks(random), FLAGS);
                        level.setBlock(origin.offset(x, 3, z), randomBricks(random), FLAGS);
                    } else {
                        bars(level, origin.offset(x, 1, z), connecting);
                        bars(level, origin.offset(x, 3, z), connecting);
                    }
                }
                if (x == 4 && z == 4) {
                    level.setBlock(origin.offset(x, 1, z), Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), FLAGS);
                    spawnPresence(level, random, origin, x, z);
                }
                if (isInnerCorner(x, z)) {
                    // 原作 getStateFromMeta(rand.nextInt(4))，1.12 的箱子只认水平朝向，这里直接取随机水平朝向
                    chest(level, random, origin.offset(x, 1, z), Direction.Plane.HORIZONTAL.getRandomDirection(random));
                }
                if (x == 3 && z == 4 || x == 5 && z == 4 || x == 4 && z == 5 || x == 4 && z == 3) {
                    spawner(level, random, origin.offset(x, 1, z));
                }
            }
        }
        updateShapes(level, connecting);
        return true;
    }

    private static boolean canGenerateAt(WorldGenLevel level, BlockPos origin, int size, boolean needsOpenTop) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx <= size; ++dx) {
            for (int dz = 0; dz <= size; ++dz) {
                pos.setWithOffset(origin, dx, 0, dz);
                BlockState state = level.getBlockState(pos);
                if (state.isAir() || !state.isCollisionShapeFullBlock(level, pos)) {
                    return false;
                }
                if (needsOpenTop) {
                    above.setWithOffset(pos, Direction.UP);
                    if (level.getBlockState(above).isCollisionShapeFullBlock(level, above)) {
                        return false;
                    }
                } else if (!state.is(BlockTags.STONE_ORE_REPLACEABLES)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isInnerCorner(int x, int z) {
        return (x == 1 || x == 7) && (z == 1 || z == 7);
    }

    private static BlockState randomBricks(RandomSource random) {
        return switch (random.nextInt(3)) {
            case 0 -> Blocks.STONE_BRICKS.defaultBlockState();
            case 1 -> Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
            default -> Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        };
    }

    private static void wall(WorldGenLevel level, BlockPos pos, List<BlockPos> connecting) {
        level.setBlock(pos, Blocks.COBBLESTONE_WALL.defaultBlockState(), FLAGS);
        connecting.add(pos);
    }

    private static void bars(WorldGenLevel level, BlockPos pos, List<BlockPos> connecting) {
        level.setBlock(pos, Blocks.IRON_BARS.defaultBlockState(), FLAGS);
        connecting.add(pos);
    }

    // 1.12 的墙和栏杆渲染时才算连接，1.20 是方块状态，不更新就全是孤柱
    private static void updateShapes(WorldGenLevel level, List<BlockPos> positions) {
        for (BlockPos pos : positions) {
            BlockState state = level.getBlockState(pos);
            BlockState shaped = Block.updateFromNeighbourShapes(state, level, pos);
            if (shaped != state) {
                level.setBlock(pos, shaped, FLAGS);
            }
        }
    }

    private static void chest(WorldGenLevel level, RandomSource random, BlockPos pos, Direction facing) {
        level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), FLAGS);
        RandomizableContainer.setBlockEntityLootTable(level, random, pos, ResourceKey.create(Registries.LOOT_TABLE, CHEST_LOOT));
    }

    private static void spawner(WorldGenLevel level, RandomSource random, BlockPos pos) {
        level.setBlock(pos, Blocks.SPAWNER.defaultBlockState(), FLAGS);
        if (level.getBlockEntity(pos) instanceof SpawnerBlockEntity spawner) {
            spawner.setEntityId(MonsterRoomHooks.getRandomMonsterRoomMob(random), random);
        }
    }

    private static void spawnPresence(WorldGenLevel level, RandomSource random, BlockPos origin, int x, int z) {
        int mru = MIN_MRU + random.nextInt(MRU_RANGE);
        float balance = 1F + random.nextFloat() - random.nextFloat();
        MRUPresenceEntity presence = MRUPresenceEntity.create(level.getLevel(),
                origin.getX() + x + 0.5D, origin.getY() + 1.5D, origin.getZ() + z + 0.5D, mru, balance, false, true);
        // 只读种子和维度、不动 random，遗迹长相不跟着变
        presence.setGuardian(MRUGolemTrigger.ruinGuardian(level, presence.blockPosition()));
        level.addFreshEntity(presence);
    }
}
