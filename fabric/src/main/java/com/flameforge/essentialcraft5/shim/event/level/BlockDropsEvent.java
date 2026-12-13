package com.flameforge.essentialcraft5.shim.event.level;

import java.util.List;

import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.SculkCatalystBlock;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.SculkShriekerBlock;
import net.minecraft.world.level.block.SpawnerBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class BlockDropsEvent extends BlockEvent implements ICancellableEvent {
    private final BlockEntity blockEntity;
    private final List<ItemEntity> drops;
    private final Entity breaker;
    private final ItemStack tool;
    private int experience;

    public BlockDropsEvent(ServerLevel level, BlockPos pos, BlockState state, BlockEntity blockEntity,
                           List<ItemEntity> drops, Entity breaker, ItemStack tool) {
        super(level, pos, state);
        this.blockEntity = blockEntity;
        this.drops = drops;
        this.breaker = breaker;
        this.tool = tool;
        experience = EnchantmentHelper.processBlockExperience(level, tool, sampleExperience(state, level.getRandom()));
    }

    // 精准采集和其他附魔在抽完基础经验之后一起结算。
    public static int sampleExperience(BlockState state, RandomSource random) {
        Block block = state.getBlock();
        if (block instanceof DropExperienceBlock ore) {
            return ore.xpRange.sample(random);
        }
        if (block instanceof SpawnerBlock) {
            return 15 + random.nextInt(15) + random.nextInt(15);
        }
        if (block instanceof RedStoneOreBlock) {
            return 1 + random.nextInt(5);
        }
        if (block instanceof SculkSensorBlock || block instanceof SculkCatalystBlock || block instanceof SculkShriekerBlock) {
            return 5;
        }
        return 0;
    }

    @Override
    public ServerLevel getLevel() {
        return (ServerLevel) super.getLevel();
    }

    public List<ItemEntity> getDrops() {
        return drops;
    }

    public BlockEntity getBlockEntity() {
        return blockEntity;
    }

    public Entity getBreaker() {
        return breaker;
    }

    public ItemStack getTool() {
        return tool;
    }

    public int getDroppedExperience() {
        return experience;
    }

    public void setDroppedExperience(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Negative block experience: " + amount);
        }
        experience = amount;
    }
}
