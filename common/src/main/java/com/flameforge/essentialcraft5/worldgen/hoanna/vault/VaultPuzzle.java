package com.flameforge.essentialcraft5.worldgen.hoanna.vault;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.vault.VaultElement;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

import java.util.Arrays;

// 宝库核心把三份数组原样存进 NBT，不只存种子：以后改了抽法，已经生成的宝库照旧。
// pedestals 下标是祭座在锁孔哪一侧的 get2DDataValue；碑文四行覆盖四个次序，合起来能唯一还原顺序。
public record VaultPuzzle(int[] pedestals, int[] order, int[] riddle) {

    public static final String[] ORDINALS = {"first", "second", "third", "last"};

    public VaultPuzzle {
        pedestals = check(pedestals);
        order = check(order);
        riddle = check(riddle);
    }

    // 种子先过一遍混合，挨着的种子抽出来也不相关
    public static VaultPuzzle of(long seed) {
        RandomSource random = RandomSource.create(mix(seed));
        return new VaultPuzzle(shuffle(random), shuffle(random), shuffle(random));
    }

    // 三份不是 0~3 的排列时整份按种子 0 重抽，不返回 null
    public static VaultPuzzle read(int[] pedestals, int[] order, int[] riddle) {
        if (isPermutation(pedestals) && isPermutation(order) && isPermutation(riddle)) {
            return new VaultPuzzle(pedestals, order, riddle);
        }
        EssentialCraft5.LOGGER.warn("[封印宝库] 核心里的谜题数据坏了，按默认重抽");
        return of(0L);
    }

    public VaultElement elementAt(Direction side) {
        return VaultElement.byId(pedestals[side.get2DDataValue()]);
    }

    public VaultElement expected(int step) {
        return VaultElement.byId(order[Math.max(0, Math.min(3, step))]);
    }

    public int lineOrdinal(int line) {
        return riddle[line];
    }

    public VaultElement lineElement(int line) {
        return VaultElement.byId(order[riddle[line]]);
    }

    public String riddleKey(int line) {
        return riddleKey(lineElement(line), lineOrdinal(line));
    }

    public static String riddleKey(VaultElement element, int ordinal) {
        return "message.essentialcraft5.vault.riddle." + element.getSerializedName() + "." + ORDINALS[ordinal];
    }

    public static int[] solveFromRiddle(VaultElement[] lineElements, int[] lineOrdinals) {
        int[] order = new int[4];
        Arrays.fill(order, -1);
        for (int i = 0; i < 4; i++) {
            int k = lineOrdinals[i];
            if (k < 0 || k > 3 || order[k] >= 0) {
                return null;
            }
            order[k] = lineElements[i].ordinal();
        }
        return order;
    }

    private static int[] shuffle(RandomSource random) {
        int[] values = {0, 1, 2, 3};
        for (int i = values.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int t = values[i];
            values[i] = values[j];
            values[j] = t;
        }
        return values;
    }

    public static boolean isPermutation(int[] values) {
        if (values == null || values.length != 4) {
            return false;
        }
        boolean[] seen = new boolean[4];
        for (int v : values) {
            if (v < 0 || v > 3 || seen[v]) {
                return false;
            }
            seen[v] = true;
        }
        return true;
    }

    private static int[] check(int[] values) {
        if (!isPermutation(values)) {
            throw new IllegalArgumentException("宝库谜题要 0~3 的排列：" + Arrays.toString(values));
        }
        return values.clone();
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof VaultPuzzle that && Arrays.equals(pedestals, that.pedestals) && Arrays.equals(order, that.order)
                && Arrays.equals(riddle, that.riddle);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * Arrays.hashCode(pedestals) + Arrays.hashCode(order)) + Arrays.hashCode(riddle);
    }

    @Override
    public String toString() {
        return "VaultPuzzle[pedestals=" + Arrays.toString(pedestals) + ", order=" + Arrays.toString(order) + ", riddle=" + Arrays.toString(riddle) + "]";
    }
}
