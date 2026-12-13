package com.flameforge.essentialcraft5.item;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// 只撤放置：清除类拆下来的已经进了背包，掉落和原方块不对等（石头掉圆石、玻璃什么都不掉），撤回去就是凭空造方块。
// 第一次放成时才压栈，全被拒的任务不挤掉旧记录；方块变了（被挖、氧化、作物长了、台阶补成双层）的不动也不退。
// 每次真实删除最多退一次，同一格被两个人的记录同时认领时先撤的删、后撤的不退，总量守恒；不退 MRU，只在服务端线程上用。
public final class BuilderUndo {

    private static final Map<UUID, Deque<Record>> STACKS = new HashMap<>();

    private BuilderUndo() {
    }

    public static final class Record {
        final ResourceKey<Level> dimension;
        final long createdTick;
        long[] positions = new long[16];
        BlockState[] states = new BlockState[16];
        Item[] materials = new Item[16];
        int size;
        int depth;
        @Nullable
        BuilderShape shape;
        // 记在记录上、不按时刻比：排队时建的记录比排在它前面的清除结束得早，按时刻比会把清除之后才放的这单当成在清除之前。
        // 三阶多条时撤掉清除之后放的那条，下面这条照样标着，不会越过清除接着撤。
        boolean clearedAfter;
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        Record(ResourceKey<Level> dimension, long createdTick) {
            this.dimension = dimension;
            this.createdTick = createdTick;
        }

        void add(BlockPos pos, BlockState state, @Nullable Item material) {
            if (size == positions.length) {
                int grown = size * 2;
                positions = Arrays.copyOf(positions, grown);
                states = Arrays.copyOf(states, grown);
                materials = Arrays.copyOf(materials, grown);
            }
            positions[size] = pos.asLong();
            states[size] = state;
            materials[size] = material;
            size++;
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }

        public int size() {
            return size;
        }

        public ResourceKey<Level> dimension() {
            return dimension;
        }

        public long createdTick() {
            return createdTick;
        }

        @Nullable
        public BuilderShape shape() {
            return shape;
        }

        public boolean clearedAfter() {
            return clearedAfter;
        }

        @Nullable
        public BoundingBox bounds() {
            return size == 0 ? null : new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
        }

        BlockPos pos(int index) {
            return BlockPos.of(positions[index]);
        }

        void truncate(int count) {
            size = Math.max(0, Math.min(size, count));
        }
    }

    static Record create(ResourceKey<Level> dimension, long tick) {
        return new Record(dimension, tick);
    }

    // 栈每人一条、不分魔杖，所以栈深记在每条记录上，不按这一次用的魔杖整条截：从最早一条看起，压在它上面的条数到了它自己的栈深就挤掉。
    // 只从最早一端挤、不从中间抽（撤销要按先后倒着来），低档的一条夹在两条三阶中间时，会留到下面那条三阶被挤掉为止。
    static void push(UUID player, Record record, int depth) {
        if (record.depth <= 0) {
            record.depth = Math.max(1, depth);
        }
        Deque<Record> stack = STACKS.computeIfAbsent(player, id -> new ArrayDeque<>());
        stack.remove(record);
        stack.push(record);
        while (stack.size() > stack.peekLast().depth) {
            stack.removeLast();
        }
    }

    @Nullable
    public static Record peek(UUID player) {
        Deque<Record> stack = STACKS.get(player);
        return stack == null ? null : stack.peek();
    }

    @Nullable
    static Record pop(UUID player) {
        Deque<Record> stack = STACKS.get(player);
        if (stack == null) {
            return null;
        }
        Record record = stack.poll();
        if (stack.isEmpty()) {
            STACKS.remove(player);
        }
        return record;
    }

    // 没撤的部分压回栈顶，时间、栈深不变，不按撤它的那根魔杖算
    static void putBack(UUID player, Record record, int remaining, int depth) {
        record.truncate(remaining);
        if (record.size > 0) {
            push(player, record, depth);
        }
    }

    public static int count(UUID player) {
        Deque<Record> stack = STACKS.get(player);
        return stack == null ? 0 : stack.size();
    }

    static void forget(UUID player) {
        STACKS.remove(player);
    }

    static void clearAll() {
        STACKS.clear();
    }

    // 放下以后会自己变的整数属性，按名字认（模组方块常照原版起名）：红石线的 power、树叶和脚手架的 distance、耕地的 moisture。
    // 比了它们，红石线、树叶放下以后就撤不掉了。
    private static final Set<String> DRIFTING = Set.of(
            BlockStateProperties.POWER.getName(),
            BlockStateProperties.DISTANCE.getName(),   // 脚手架的 STABILITY_DISTANCE 也叫 distance
            BlockStateProperties.MOISTURE.getName());

    // 方向、连接、含水这类不比，栅栏连上邻居、楼梯拐了角不算变了。
    // 多面方块（发光地衣、幽匿脉络、藤蔓）的面是布尔属性，玩家往同一格又贴了几面时整格删掉只退 1 个，所以这类要整个状态都相同。
    public static boolean unchanged(BlockState now, BlockState placed) {
        if (now.getBlock() != placed.getBlock()) {
            return false;
        }
        if (placed.getBlock() instanceof MultifaceBlock || placed.getBlock() instanceof VineBlock) {
            return now == placed;
        }
        for (Property<?> property : placed.getProperties()) {
            boolean compared = property instanceof IntegerProperty ? !DRIFTING.contains(property.getName()) : property == BlockStateProperties.SLAB_TYPE;
            if (compared && (!now.hasProperty(property) || !now.getValue(property).equals(placed.getValue(property)))) {
                return false;
            }
        }
        return true;
    }
}
