package com.flameforge.essentialcraft5.shim.common.util;

import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

public final class RecipeMatcher {
    private RecipeMatcher() {
    }

    public static <T> int[] findMatches(List<T> inputs, List<? extends Predicate<? super T>> ingredients) {
        int size = inputs.size();
        if (ingredients.size() != size) {
            return null;
        }
        boolean[][] accepts = new boolean[size][size];
        for (int row = 0; row < size; row++) {
            for (int column = 0; column < size; column++) {
                accepts[row][column] = ingredients.get(column).test(inputs.get(row));
            }
        }
        int[] slots = new int[size];
        Arrays.fill(slots, -1);
        for (int row = 0; row < size; row++) {
            if (!place(row, slots, accepts, new boolean[size])) {
                return null;
            }
        }
        int[] result = new int[size];
        for (int i = 0; i < size; i++) {
            result[slots[i]] = i;
        }
        return result;
    }

    // 两个原料都接受同一件物品时，先给旧的匹配找另一个空位。
    private static boolean place(int row, int[] slots, boolean[][] accepts, boolean[] visited) {
        for (int i = 0; i < slots.length; i++) {
            if (visited[i] || !accepts[row][i]) {
                continue;
            }
            visited[i] = true;
            if (slots[i] == -1 || place(slots[i], slots, accepts, visited)) {
                slots[i] = row;
                return true;
            }
        }
        return false;
    }
}
