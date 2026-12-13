package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.common.IPlantable;
import com.flameforge.essentialcraft5.shim.event.level.BlockEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.HitResult;

public interface IForgeBlockState {
    private BlockState state() {
        return (BlockState) this;
    }

    default float getEnchantPowerBonus(LevelReader level, BlockPos pos) {
        return state().getBlock().getEnchantPowerBonus(state(), level, pos);
    }

    default float getExplosionResistance(BlockGetter level, BlockPos pos, Explosion explosion) {
        return state().getBlock().getExplosionResistance();
    }

    default boolean canSustainPlant(BlockGetter level, BlockPos pos, Direction face, IPlantable plant) {
        return state().getBlock().canSustainPlant(state(), level, pos, face, plant);
    }

    default boolean canRedstoneConnectTo(BlockGetter level, BlockPos pos, Direction direction) {
        return state().getBlock().canConnectRedstone(state(), level, pos, direction);
    }

    default BlockPathTypes getBlockPathType(BlockGetter level, BlockPos pos, Mob mob) {
        return state().getBlock().getBlockPathType(state(), level, pos, mob);
    }

    default BlockPathTypes getAdjacentBlockPathType(BlockGetter level, BlockPos pos, Mob mob, BlockPathTypes type) {
        return state().getBlock().getAdjacentBlockPathType(state(), level, pos, mob, type);
    }

    default int getExpDrop(LevelReader level, RandomSource random, BlockPos pos, int fortune, int silkTouch) {
        return BlockEvent.BreakEvent.sampleExperience(state(), random, silkTouch);
    }

    default ItemStack getCloneItemStack(HitResult target, BlockGetter level, BlockPos pos, Player player) {
        return state().getBlock().getCloneItemStack(state(), target, level, pos, player);
    }

    default boolean isPortalFrame(BlockGetter level, BlockPos pos) {
        return state().is(Blocks.OBSIDIAN);
    }

    default SoundType getSoundType(LevelReader level, BlockPos pos, Entity entity) {
        return state().getBlock().getSoundType(state(), level, pos, entity);
    }

    default void onNeighborChange(LevelReader level, BlockPos pos, BlockPos neighbor) {
        state().getBlock().onNeighborChange(state(), level, pos, neighbor);
    }
}
