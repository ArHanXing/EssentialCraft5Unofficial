package com.flameforge.essentialcraft5.client.guide;

// 游戏的自动挑能塞下 320×240 的最大倍数，大屏上手册只剩一小块放大到满屏（1080p 一屏 13 行）；手册改挑虚拟屏幕至少 MIN_W×MIN_H 的最大倍数，游戏选了手动倍数就跟游戏，那是玩家明确的意愿。
// 1080p 4 → 3、1440p 6 → 4、4K 9 → 6；1080p 最大化窗口（约 1009 高）÷ 3 = 336 仍过线，和全屏同一档。
// 最小 2 倍：中日韩文走 unifont，16 像素点阵按 8 像素画，1 倍时隔行隔列取样、字糊成一团；游戏本身就是 1 倍时跟游戏。
// 强制 Unicode 字体时原版只用偶数倍（Window#calculateScale 遇奇数加 1），手册往下取偶数。纯整数、不引用客户端类，GameTest 直接调。
public final class GuideScaleMath {

    // 面板用大留白 12 时左栏 ≥ 144、正文 ≥ 369；竖屏、窄窗口不会挑出一条细长的面板
    public static final int MIN_W = 560;
    // 面板 300、正文区 247，约 17 行起
    public static final int MIN_H = 320;

    public static final int AUTO = 0;
    public static final int FOLLOW_GAME = -1;
    // 游戏倍数在 5K 屏上是 12、6K 14、8K 18（Window#calculateScale 按 320×240 挑），手册可选档一直到游戏倍数，所以要比这些都大
    public static final int MAX_FIXED = 32;

    private GuideScaleMath() {
    }

    public static int pick(int fbW, int fbH, int gameOption, int gameScale, boolean unicode) {
        if (gameOption != 0) {
            return gameScale;
        }
        int best = -1;
        for (int s = 2; s <= gameScale; s++) {
            if (fbW >= MIN_W * s && fbH >= MIN_H * s) {
                best = s;
            }
        }
        if (best < 0) {
            best = Math.min(2, gameScale);
        }
        return evenIfUnicode(best, gameScale, unicode);
    }

    public static int clamp(int want, int gameScale, boolean unicode) {
        int s = Math.max(min(gameScale), Math.min(gameScale, want));
        return evenIfUnicode(s, gameScale, unicode);
    }

    public static int min(int gameScale) {
        return gameScale <= 1 ? 1 : 2;
    }

    // 超过游戏倍数时按游戏倍数画、配置不改，换显示器回来还是原来的选择
    public static int resolve(int setting, int fbW, int fbH, int gameOption, int gameScale, boolean unicode) {
        if (setting == FOLLOW_GAME) {
            return gameScale;
        }
        if (setting <= AUTO) {
            return pick(fbW, fbH, gameOption, gameScale, unicode);
        }
        return clamp(setting, gameScale, unicode);
    }

    // 到头了就不动，不循环；强制 Unicode 时一档是 2
    public static int step(int current, int dir, int gameScale, boolean unicode) {
        int stride = unicode ? 2 : 1;
        int next = current + Integer.signum(dir) * stride;
        if (next < min(gameScale) || next > gameScale || (dir > 0 && next > MAX_FIXED)) {
            return current;
        }
        return evenIfUnicode(next, gameScale, unicode);
    }

    private static int evenIfUnicode(int s, int gameScale, boolean unicode) {
        if (!unicode || s % 2 == 0 || gameScale <= 1) {
            return s;
        }
        return Math.max(2, s - 1);
    }
}
