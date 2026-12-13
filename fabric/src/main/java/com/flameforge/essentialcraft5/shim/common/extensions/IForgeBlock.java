package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.common.IPlantable;
import net.fabricmc.fabric.api.registry.LandPathNodeTypesRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.HitResult;

public interface IForgeBlock {
    default boolean canSustainPlant(BlockState state, BlockGetter level, BlockPos pos, Direction face, IPlantable plant) {
        return face == Direction.UP && plant.getPlant(level, pos.above()).getBlock() instanceof CactusBlock
                && (state.is(Blocks.CACTUS) || state.is(BlockTags.SAND));
    }

    default BlockPathTypes getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, Mob mob) {
        if (state.is(Blocks.LAVA)) {
            return BlockPathTypes.LAVA;
        }
        return WalkNodeEvaluator.isBurningBlock(state) ? BlockPathTypes.DAMAGE_FIRE : null;
    }

    default BlockPathTypes getAdjacentBlockPathType(BlockState state, BlockGetter level, BlockPos pos, Mob mob, BlockPathTypes type) {
        if (state.is(Blocks.SWEET_BERRY_BUSH)) {
            return BlockPathTypes.DANGER_OTHER;
        }
        return WalkNodeEvaluator.isBurningBlock(state) ? BlockPathTypes.DANGER_FIRE : null;
    }

    static void registerPathTypes(Block block) {
        LandPathNodeTypesRegistry.registerDynamic(block, (state, level, pos, adjacent) -> adjacent
                ? block.getAdjacentBlockPathType(state, level, pos, null, null)
                : block.getBlockPathType(state, level, pos, null));
    }

    default ItemStack getCloneItemStack(BlockState state, HitResult target, BlockGetter level, BlockPos pos, Player player) {
        return state.getBlock().getCloneItemStack(level, pos, state);
    }

    default boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (state.is(Blocks.REDSTONE_WIRE)) {
            return true;
        }
        if (state.is(Blocks.REPEATER)) {
            Direction facing = state.getValue(RepeaterBlock.FACING);
            return facing == direction || facing.getOpposite() == direction;
        }
        if (state.is(Blocks.OBSERVER)) {
            return state.getValue(ObserverBlock.FACING) == direction;
        }
        return direction != null && state.isSignalSource();
    }

    default MapColor getMapColor(BlockState state, BlockGetter level, BlockPos pos, MapColor original) {
        return original;
    }

    default SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
        return state.getSoundType();
    }

    default float getEnchantPowerBonus(BlockState state, LevelReader level, BlockPos pos) {
        return state.is(BlockTags.ENCHANTMENT_POWER_PROVIDER) ? 1F : 0F;
    }

    default void onNeighborChange(BlockState state, LevelReader level, BlockPos pos, BlockPos neighbor) {
    }
}
