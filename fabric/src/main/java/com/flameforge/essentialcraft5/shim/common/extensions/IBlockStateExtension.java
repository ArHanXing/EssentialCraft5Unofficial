package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.common.util.TriState;
import com.flameforge.essentialcraft5.shim.event.level.BlockDropsEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.HitResult;

public interface IBlockStateExtension {
    private BlockState state() {
        return (BlockState) this;
    }

    default float getEnchantPowerBonus(LevelReader level, BlockPos pos) {
        return state().getBlock().getEnchantPowerBonus(state(), level, pos);
    }

    default float getExplosionResistance(BlockGetter level, BlockPos pos, Explosion explosion) {
        return state().getBlock().getExplosionResistance();
    }

    default TriState canSustainPlant(BlockGetter level, BlockPos pos, Direction face, BlockState plant) {
        return state().getBlock().canSustainPlant(state(), level, pos, face, plant);
    }

    default boolean canRedstoneConnectTo(BlockGetter level, BlockPos pos, Direction direction) {
        return state().getBlock().canConnectRedstone(state(), level, pos, direction);
    }

    default PathType getBlockPathType(BlockGetter level, BlockPos pos, Mob mob) {
        return state().getBlock().getBlockPathType(state(), level, pos, mob);
    }

    default PathType getAdjacentBlockPathType(BlockGetter level, BlockPos pos, Mob mob, PathType type) {
        return state().getBlock().getAdjacentBlockPathType(state(), level, pos, mob, type);
    }

    default int getExpDrop(LevelAccessor level, BlockPos pos, BlockEntity blockEntity, Entity breaker, ItemStack tool) {
        return BlockDropsEvent.sampleExperience(state(), level.getRandom());
    }

    default ItemStack getCloneItemStack(HitResult target, LevelReader level, BlockPos pos, Player player) {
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
