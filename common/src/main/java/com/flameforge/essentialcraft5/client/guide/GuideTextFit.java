package com.flameforge.essentialcraft5.client.guide;

import java.util.function.ToIntFunction;

// 纯函数、不引用客户端类，GameTest 直接调；宽度由调用方传量法。
// 下角格徽标放不下（英文 Stage 2 · full 约 35 像素）就挪到网格下面单独一行，不压在物品图标底下只露半截。
public final class GuideTextFit {

    /** 两个下角格的物品图标之间有多宽：格框之间 18 像素，图标各往格子里缩 1 像素 */
    public static final int CORNER_GAP = 20;
    public static final String ELLIPSIS = "…";

    private GuideTextFit() {
    }

    public static boolean fitsBetweenCorners(int halfWidth) {
        return halfWidth <= CORNER_GAP;
    }

    public static String clip(String text, int avail, ToIntFunction<String> width) {
        if (width.applyAsInt(text) <= avail) {
            return text;
        }
        int room = avail - width.applyAsInt(ELLIPSIS);
        if (room < 0) {
            return "";
        }
        int end = text.length();
        while (end > 0 && width.applyAsInt(text.substring(0, end)) > room) {
            end = text.offsetByCodePoints(end, -1);
        }
        return text.substring(0, end).stripTrailing() + ELLIPSIS;
    }
}
