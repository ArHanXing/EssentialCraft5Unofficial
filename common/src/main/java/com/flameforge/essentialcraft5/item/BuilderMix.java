package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.registry.ECBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// 两端共用，预览、确认、施工每格选的一样：种子是表里的 seed 和锚点坐标打散，下标按外框里的位置算，和施工先后无关。
// 挨着的小种子喂给 LegacyRandomSource，第一次 nextFloat 几乎一样，所以全程不用随机数对象，mix64 打散后对总权重取余。
public final class BuilderMix {

    public static final String TAG = "builder_mix";
    public static final int HARD_MAX_KINDS = 4;
    public static final int MIN_WEIGHT = 1;
    public static final int MAX_WEIGHT = 9;
    // 黄金分割的大奇数
    public static final long GOLDEN = 0x9E3779B97F4A7C15L;
    static final int SCAN_LIMIT = 16;

    private BuilderMix() {
    }

    public record Entry(Block block, int weight) {
    }

    public record Table(List<Entry> entries, int seed) {

        public int size() {
            return entries.size();
        }

        public Block block(int index) {
            return entries.get(index).block();
        }

        public int totalWeight() {
            int sum = 0;
            for (Entry entry : entries) {
                sum += entry.weight();
            }
            return sum;
        }

        public boolean contains(BlockState state) {
            for (Entry entry : entries) {
                if (state.is(entry.block())) {
                    return true;
                }
            }
            return false;
        }
    }

    @Nullable
    public static Table forWand(ItemStack wand, @Nullable BuilderMode mode) {
        if (mode == null || !mode.bottomUp() || !BuilderModules.has(wand, BuilderModules.Kind.MIX)) {
            return null;
        }
        return read(wand);
    }

    // 读的时候再筛一遍，手改 NBT 改不出别的效果；这里不看模块装没装
    @Nullable
    public static Table read(ItemStack wand) {
        CompoundTag tag = wand.getTag();
        if (tag == null || !tag.contains(TAG, Tag.TAG_COMPOUND)) {
            return null;
        }
        CompoundTag mix = tag.getCompound(TAG);
        ListTag list = mix.getList("entries", Tag.TAG_COMPOUND);
        int max = ECBuilder.Config.mixMaxKinds();
        List<Entry> entries = new ArrayList<>(Math.min(list.size(), max));
        // 手改 NBT 塞了一长串没用的项时也只看前 SCAN_LIMIT 项（这里客户端每刻都会读）
        int scan = Math.min(list.size(), SCAN_LIMIT);
        for (int i = 0; i < scan && entries.size() < max; i++) {
            CompoundTag entry = list.getCompound(i);
            Block block = usableBlock(ResourceLocation.tryParse(entry.getString("block")));
            if (block == null || sameItem(entries, block)) {
                continue;
            }
            int weight = Math.max(MIN_WEIGHT, Math.min(MAX_WEIGHT, entry.getInt("weight")));
            entries.add(new Entry(block, weight));
        }
        return entries.isEmpty() ? null : new Table(Collections.unmodifiableList(entries), mix.getInt("seed"));
    }

    public static void write(ItemStack wand, List<Entry> entries, int seed) {
        if (entries.isEmpty()) {
            CompoundTag tag = wand.getTag();
            if (tag != null) {
                tag.remove(TAG);
            }
            return;
        }
        ListTag list = new ListTag();
        for (Entry entry : entries) {
            CompoundTag one = new CompoundTag();
            one.putString("block", String.valueOf(ForgeRegistries.BLOCKS.getKey(entry.block())));
            one.putInt("weight", entry.weight());
            list.add(one);
        }
        CompoundTag mix = new CompoundTag();
        mix.putInt("seed", seed);
        mix.put("entries", list);
        wand.getOrCreateTag().put(TAG, mix);
    }

    // 物品放下去得是它自己：墙上的火把这类和别的方块共用一个物品，两种用同一叠料，「持有」和确认会数两遍
    @Nullable
    public static Block usableBlock(@Nullable ResourceLocation id) {
        if (id == null || !ForgeRegistries.BLOCKS.containsKey(id)) {
            return null;
        }
        Block block = ForgeRegistries.BLOCKS.getValue(id);
        if (block == null || block == Blocks.AIR || !(block.asItem() instanceof BlockItem item) || item.getBlock() != block) {
            return null;
        }
        return MagicalBuilderItem.recordFailure(block.defaultBlockState(), EmptyBlockGetter.INSTANCE, BlockPos.ZERO) == null ? block : null;
    }

    public static boolean sameItem(List<Entry> entries, Block block) {
        for (Entry entry : entries) {
            if (entry.block() == block || entry.block().asItem() == block.asItem()) {
                return true;
            }
        }
        return false;
    }

    // 准星下的红字和开工前确认同一个口径；任一种不够就算缺、不比合计，一种用完会换别的顶上，铺出来的比例就不对了。
    // 返回 -1 是有持有数不知道的，调用方退回比合计。
    public static int shortByKind(int[] need, long[] held) {
        if (need.length != held.length) {
            return -1;
        }
        boolean shortage = false;
        for (int k = 0; k < need.length; k++) {
            if (need[k] <= 0) {
                continue;
            }
            if (held[k] < 0L) {
                return -1;
            }
            shortage |= held[k] < need[k];
        }
        return shortage ? 1 : 0;
    }

    public static long seedFor(Table table, BuilderArea area) {
        return seedFor(table, area.anchor());
    }

    public static long seedFor(Table table, BlockPos anchor) {
        return mix64(((long) table.seed() << 32) ^ anchor.asLong());
    }

    public static int cellIndex(BoundingBox box, BlockPos pos) {
        int xs = box.getXSpan();
        int zs = box.getZSpan();
        return (pos.getX() - box.minX()) + xs * ((pos.getZ() - box.minZ()) + zs * (pos.getY() - box.minY()));
    }

    public static int pick(Table table, long seed, int index) {
        int n = table.size();
        if (n <= 1) {
            return 0;
        }
        long hashed = mix64(seed * GOLDEN + index);
        int roll = (int) Long.remainderUnsigned(hashed, table.totalWeight());
        for (int k = 0; k < n; k++) {
            roll -= table.entries().get(k).weight();
            if (roll < 0) {
                return k;
            }
        }
        return n - 1;
    }

    public static int kindAt(Table table, long seed, BoundingBox box, BlockPos pos) {
        return pick(table, seed, cellIndex(box, pos));
    }

    public static Block blockAt(Table table, long seed, BoundingBox box, BlockPos pos) {
        return table.block(kindAt(table, seed, box, pos));
    }

    /** SplitMix64 的收尾一步：把相邻的输入打散到整个 64 位 */
    static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
