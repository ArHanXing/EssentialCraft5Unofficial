package com.flameforge.essentialcraft5.item.attunement;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.Predicate;

// 量高度要用客户端字体，由调用方传 fits；取舍本身不碰客户端类，GameTest 能直接测。
// 附魔多的满阶武器：原版把附魔行写在同调块和属性行之间，不让的话提示框顶到屏幕外，名字和标题被截掉。
public final class AttunementTooltipFit {

    public static final String EFFECT_KEY = "tooltip.essentialcraft5.attunement.effect";

    private AttunementTooltipFit() {
    }

    public static List<Component> fit(List<Component> lines, boolean shift, Predicate<List<Component>> fits) {
        if (lines.isEmpty() || fits.test(lines)) {
            return lines;
        }
        if (!shift) {
            List<Component> brief = lines.stream().filter(line -> !isStageEffect(line)).toList();
            if (brief.size() < lines.size() && fits.test(brief)) {
                return brief;
            }
        }
        List<Component> title = List.of(lines.get(0));
        return fits.test(title) ? title : List.of();
    }

    public static boolean isStageEffect(Component line) {
        return line.getContents() instanceof TranslatableContents contents && EFFECT_KEY.equals(contents.getKey());
    }

    // 行数少一点不会更放不下（宽度只会变窄、折行只会变少），所以二分找最少要去几行；提示框每帧都要重排，fits 只调 O(log n) 次。
    public static int truncateNotes(List<Component> tooltip, int from, int to, IntFunction<Component> more, Predicate<List<Component>> fits) {
        int notes = to - from;
        if (notes <= 0 || from < 0 || to > tooltip.size() || fits.test(tooltip)) {
            return 0;
        }
        int low = 1;
        int high = notes;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (fits.test(cut(tooltip, from, to, mid, more))) {
                high = mid;
            } else {
                low = mid + 1;
            }
        }
        List<Component> result = cut(tooltip, from, to, low, more);
        tooltip.clear();
        tooltip.addAll(result);
        return low;
    }

    // 容忍某一行被别的监听器原地包了一层：按住 Shift 时 MRU 护盾盔甲的 MRU 行会被就地换成「MRU …（满电约挡 …）」
    public static int indexOfRun(List<Component> tooltip, List<Component> own) {
        int n = own.size();
        if (n == 0) {
            return -1;
        }
        String[] wanted = new String[n];
        for (int i = 0; i < n; i++) {
            wanted[i] = own.get(i).getString();
        }
        for (int start = Math.min(1, tooltip.size()); start + n <= tooltip.size(); start++) {
            boolean same = true;
            for (int i = 0; i < n && same; i++) {
                same = sameLine(tooltip.get(start + i), wanted[i]);
            }
            if (same) {
                return start;
            }
        }
        return -1;
    }

    private static boolean sameLine(Component line, String wanted) {
        if (wanted.equals(line.getString())) {
            return true;
        }
        return line.getContents() instanceof TranslatableContents contents
                && contents.getArgs().length > 0
                && contents.getArgs()[0] instanceof Component first
                && wanted.equals(first.getString());
    }

    private static List<Component> cut(List<Component> tooltip, int from, int to, int removed, IntFunction<Component> more) {
        List<Component> out = new ArrayList<>(tooltip.size() - removed + 1);
        out.addAll(tooltip.subList(0, to - removed));
        out.add(more.apply(removed));
        out.addAll(tooltip.subList(to, tooltip.size()));
        return out;
    }
}
