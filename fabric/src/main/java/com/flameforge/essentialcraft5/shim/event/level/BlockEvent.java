package com.flameforge.essentialcraft5.shim.event.level;

import java.util.List;

import com.flameforge.essentialcraft5.shim.common.util.BlockSnapshot;
import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.SculkCatalystBlock;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.SculkShriekerBlock;
import net.minecraft.world.level.block.SpawnerBlock;
import net.minecraft.world.level.block.state.BlockState;

public class BlockEvent extends Event {
    private final LevelAccessor level;
    private final BlockPos pos;
    private final BlockState state;

    public BlockEvent(LevelAccessor level, BlockPos pos, BlockState state) {
        this.level = level;
        this.pos = pos;
        this.state = state;
    }

    public LevelAccessor getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    public BlockState getState() {
        return state;
    }

    @Cancelable
    public static class BreakEvent extends BlockEvent {
        private boolean fabricChecked;

        public boolean ec5$fromFabric() {
            return fabricChecked;
        }

        public BreakEvent ec5$checked() {
            fabricChecked = true;
            return this;
        }

        private final Player player;
        private int experience;
        private boolean handlesExperience;

        public BreakEvent(Level level, BlockPos pos, BlockState state, Player player) {
            super(level, pos, state);
            this.player = player;
            if (state != null && player.hasCorrectToolForDrops(state)) {
                int silk = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SILK_TOUCH, player.getMainHandItem());
                experience = sampleExperience(state, level.getRandom(), silk);
                Block block = state.getBlock();
                handlesExperience = block instanceof DropExperienceBlock || block instanceof RedStoneOreBlock
                        || block instanceof SpawnerBlock || block instanceof SculkSensorBlock
                        || block instanceof SculkCatalystBlock || block instanceof SculkShriekerBlock;
            }
        }

        // 饰品在方块破坏前就要拿到这次的经验，不能等到掉落时再掷一次。
        public static int sampleExperience(BlockState state, RandomSource random, int silkTouch) {
            Block block = state.getBlock();
            if (block instanceof SpawnerBlock) {
                return 15 + random.nextInt(15) + random.nextInt(15);
            }
            if (silkTouch != 0) {
                return 0;
            }
            if (block instanceof DropExperienceBlock ore) {
                return ore.xpRange.sample(random);
            }
            if (block instanceof RedStoneOreBlock) {
                return 1 + random.nextInt(5);
            }
            if (block instanceof SculkSensorBlock || block instanceof SculkCatalystBlock || block instanceof SculkShriekerBlock) {
                return 5;
            }
            return 0;
        }

        public Player getPlayer() {
            return player;
        }

        public int getExpToDrop() {
            return isCanceled() ? 0 : experience;
        }

        public void setExpToDrop(int experience) {
            this.experience = experience;
            handlesExperience = true;
        }

        public boolean handlesExperience() {
            return handlesExperience;
        }
    }

    @Cancelable
    public static class FarmlandTrampleEvent extends BlockEvent {
        private final float distance;
        private final Entity entity;

        public FarmlandTrampleEvent(Level level, BlockPos pos, BlockState state, float distance, Entity entity) {
            super(level, pos, state);
            this.distance = distance;
            this.entity = entity;
        }

        public float getFallDistance() {
            return distance;
        }

        public Entity getEntity() {
            return entity;
        }
    }

    @Cancelable
    public static class EntityPlaceEvent extends BlockEvent {
        private final BlockSnapshot snapshot;
        private final BlockState placedAgainst;
        private final Entity entity;

        public EntityPlaceEvent(BlockSnapshot snapshot, BlockState placedAgainst, Entity entity) {
            super(snapshot.getLevel(), snapshot.getPos(),
                    entity instanceof Player ? snapshot.getCurrentBlock() : snapshot.getReplacedBlock());
            this.snapshot = snapshot;
            this.placedAgainst = placedAgainst;
            this.entity = entity;
        }

        public Entity getEntity() {
            return entity;
        }

        public BlockSnapshot getBlockSnapshot() {
            return snapshot;
        }

        public BlockState getPlacedBlock() {
            return getState();
        }

        public BlockState getPlacedAgainst() {
            return placedAgainst;
        }
    }

    public static class EntityMultiPlaceEvent extends EntityPlaceEvent {
        private final List<BlockSnapshot> snapshots;

        public EntityMultiPlaceEvent(List<BlockSnapshot> snapshots, BlockState placedAgainst, Entity entity) {
            super(snapshots.get(0), placedAgainst, entity);
            this.snapshots = List.copyOf(snapshots);
        }

        public List<BlockSnapshot> getReplacedBlockSnapshots() {
            return snapshots;
        }
    }

    public static class CropGrowEvent extends BlockEvent {
        public CropGrowEvent(Level level, BlockPos pos, BlockState state) {
            super(level, pos, state);
        }

        @Event.HasResult
        public static class Pre extends CropGrowEvent {
            public Pre(Level level, BlockPos pos, BlockState state) {
                super(level, pos, state);
            }
        }

        public static class Post extends CropGrowEvent {
            private final BlockState originalState;

            public Post(Level level, BlockPos pos, BlockState originalState, BlockState state) {
                super(level, pos, state);
                this.originalState = originalState;
            }

            public BlockState getOriginalState() {
                return originalState;
            }
        }
    }
}
