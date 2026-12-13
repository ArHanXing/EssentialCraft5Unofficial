package com.flameforge.essentialcraft5.client.guide;

import com.flameforge.essentialcraft5.client.render.ArcEffect;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

// 形状照原作 DummyCore Lightning 的步骤生成，颜色用原作电弧预设；不做镜像折叠，镜像过的弧像下划线顶着几个「^」
// 只在开场、收场、翻页、悬停、打勾这些事件上放，加上偶尔的环境电弧，都不进阅读栏和左栏
// 闪烁安全：每道只亮一次、中途不闪；任意 WINDOW_MS 里至多 MAX_PER_WINDOW 次，普通事件之间至少隔 MIN_GAP_MS
// 翻页只受次数限制、不受间隔限制：移上格子马上点是最常见的翻法，悬停火花刚亮过，翻页电弧就会被间隔吃掉
@OnlyIn(Dist.CLIENT)
final class GuideArcs {

    // 原作 TileMRUCoil 打向目标的放电预设；开场劈向四角用它的 curve
    static final ArcEffect.Style STRIKE = ArcEffect.Style.COIL_STRIKE;
    // 原作 TileMRUCoil 的线圈待机电弧预设；翻页前沿用它的 curve
    static final ArcEffect.Style IDLE = ArcEffect.Style.COIL_IDLE;
    static final int SHORT_BRANCHES = 5;

    private static final int SEG = ArcEffect.MAX_SEGMENTS;
    /** 开场：0~3 劈向四角，4、5 是左右起笔点的火花 */
    private static final int INTRO = 6;
    // 坐标相对前沿，画的时候加上前沿的 x
    private static final int WIPE = INTRO;
    private static final int FIRST_EVENT = INTRO + 1;
    private static final int EVENTS = 6;
    private static final int SLOTS = FIRST_EVENT + EVENTS;

    // 翻页优先时只收掉悬停火花，要认得出是哪种
    private static final byte TAG_HOVER = 1;
    private static final byte TAG_STEP = 2;
    private static final byte TAG_AMBIENT = 3;

    static final int SITE_HEADER = 0;
    static final int SITE_FOOTER = 1;
    static final int SITE_EDGE = 2;
    static final int SITE_OUTSIDE = 3;
    private static final int SITE_COUNT = 4;
    /** 面板外留白至少这么宽才在外面放（1280×720、界面缩放 2 时只有 10~12，弧贴着屏幕边、几乎看不出来） */
    static final int OUTSIDE_MIN = 14;
    private static final int GAP_MIN = 40;

    static final float SIDE_SPARK_AT = 900f;
    static final float SIDE_SPARK_MS = 150f;
    static final float STRIKE_AT = 960f;
    static final float STRIKE_MS = 210f;
    static final float CLOSE_SPARK_AT = 600f;
    static final float HOVER_MS = 170f;
    static final float STEP_MS = 230f;
    static final int AMBIENT_MIN_MS = 8000;
    static final int AMBIENT_MAX_MS = 12000;

    static final int ATTACK = 12;
    static final int HOLD = 40;

    static final long MIN_GAP_MS = 350L;
    static final long WINDOW_MS = 1000L;
    static final int MAX_PER_WINDOW = 3;
    private static final long[] onsets = {Long.MIN_VALUE / 4, Long.MIN_VALUE / 4, Long.MIN_VALUE / 4};
    private static int onsetNext;

    // 展示厅截图用，只在开发展示厅里设，正常游戏恒为 -1
    static volatile float showroomFreezeAge = -1f;

    private final float[] seg = new float[SLOTS * SEG * 4];
    private final byte[] kinds = new byte[SLOTS * SEG];
    private final int[] count = new int[SLOTS];
    private final byte[] tag = new byte[SLOTS];
    private final long[] born = new long[SLOTS];
    private final float[] life = new float[SLOTS];
    private final float[] peak = new float[SLOTS];
    private final float[] thick = new float[SLOTS];
    private final int[] core = new int[SLOTS];
    private final int[] glow = new int[SLOTS];
    private final int[] hot = new int[SLOTS];
    private final RandomSource random = RandomSource.createNewThreadLocalInstance();
    private int nextEvent;
    private long nextAmbient;
    private int introState;
    private int closeState;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;

    static boolean allow(long now) {
        return admit(now, MIN_GAP_MS, 1);
    }

    // 不管间隔：点下去的那一下常常紧跟着悬停火花
    static boolean allowPriority(long now) {
        return admit(now, 0L, 1);
    }

    private static boolean admit(long now, long gap, int k) {
        long newest = onsets[(onsetNext + MAX_PER_WINDOW - 1) % MAX_PER_WINDOW];
        if (now - newest < gap || recent(now) + k > MAX_PER_WINDOW) {
            return false;
        }
        for (int i = 0; i < k; i++) {
            record(now);
        }
        return true;
    }

    private static int recent(long now) {
        int n = 0;
        for (int i = 0; i < MAX_PER_WINDOW; i++) {
            if (now - onsets[i] < WINDOW_MS) {
                n++;
            }
        }
        return n;
    }

    private static void record(long at) {
        onsets[onsetNext] = at;
        onsetNext = (onsetNext + 1) % MAX_PER_WINDOW;
    }

    private void build(int s, int color, float x0, float y0, float x1, float y1, float curve, float reach, int branches,
                       float cl, float ct, float cr, float cb) {
        int first = s * SEG;
        int n = ArcEffect.planar(random, x0, y0, x1, y1, curve, reach, branches, seg, kinds, first);
        if (cr > cl) {
            int from = first * 4;
            int to = (first + n) * 4;
            for (int i = from; i < to; i += 2) {
                seg[i] = Math.max(cl, Math.min(cr, seg[i]));
                seg[i + 1] = Math.max(ct, Math.min(cb, seg[i + 1]));
            }
        }
        count[s] = n;
        core[s] = color;
        glow[s] = CodexTheme.arcGlow(color);
        hot[s] = CodexTheme.arcHot(color);
    }

    // 原作的 curve 是按约 0.7 格长的电弧定的，这里按长度等比换算再封顶：横跨半屏的弧照比例抖会晃出几十像素
    private static float curvePx(ArcEffect.Style style, float len, float cap) {
        return Math.min(cap, style.curve() / 0.7f * len);
    }

    private int eventSlot() {
        int s = FIRST_EVENT + nextEvent;
        nextEvent = (nextEvent + 1) % EVENTS;
        return s;
    }

    void layoutIntro(int px, int py, int pw, int ph) {
        panelX = px;
        panelY = py;
        panelW = pw;
        panelH = ph;
        float cx = px + pw / 2;
        float cy = py + ph / 2;
        float[] ends = {px, py, px + pw - 1, py, px, py + ph - 1, px + pw - 1, py + ph - 1};
        for (int k = 0; k < 4; k++) {
            float ex = ends[k * 2];
            float ey = ends[k * 2 + 1];
            float len = (float) Math.sqrt((ex - cx) * (ex - cx) + (ey - cy) * (ey - cy));
            build(k, CodexTheme.ARC_STRIKE, cx, cy, ex, ey, curvePx(STRIKE, len, 8f), Math.min(len / 4f, 16f), ArcEffect.BRANCHES, 0, 0, 0, 0);
            peak[k] = 0.95f;
            thick[k] = 1f;
            life[k] = STRIKE_MS;
        }
        // 起笔点：骑在外框那一列上竖着噼啪一小道（这时面板还没展开，框里是空的；界面缩放大时框外只有几像素，放外面会出屏幕）
        build(4, CodexTheme.ARC_SPARK, px, cy - 14, px, cy + 14, 1.8f, 4f, ArcEffect.BRANCHES, 0, 0, 0, 0);
        build(5, CodexTheme.ARC_SPARK, px + pw - 1, cy - 14, px + pw - 1, cy + 14, 1.8f, 4f, ArcEffect.BRANCHES, 0, 0, 0, 0);
        for (int k = 4; k <= 5; k++) {
            peak[k] = 0.9f;
            thick[k] = 0.85f;
            life[k] = SIDE_SPARK_MS;
        }
        introState = 0;
    }

    void drawIntro(GuiGraphics g, float openT, float fade, boolean quick, boolean frozen, long now) {
        if (quick || fade >= 0.99f || openT < SIDE_SPARK_AT || openT > STRIKE_AT + STRIKE_MS) {
            return;
        }
        if (introState == 0) {
            // 左右起笔点、劈向四角是两次亮起（相隔 24ms，位置不同），一起问限速；关了马上又开、前一秒的事件还占着名额时，这次开场不放电弧
            if (frozen) {
                introState = 1;
            } else if (admit(now, 0L, 2)) {
                introState = 1;
            } else {
                introState = 2;
            }
        }
        if (introState != 1) {
            return;
        }
        for (int s = 0; s < INTRO; s++) {
            float start = s < 4 ? STRIKE_AT : SIDE_SPARK_AT;
            float a = envelope((openT - start) / life[s]) * peak[s] * (1f - fade);
            if (a > 0.01f && count[s] > 0) {
                drawSlot(g, s, a, 0f);
            }
        }
    }

    // 形状每次重新生成，不和开场那两道一模一样
    void drawClose(GuiGraphics g, float closeT, boolean frozen, long now) {
        if (closeT < CLOSE_SPARK_AT || closeT > CLOSE_SPARK_AT + SIDE_SPARK_MS || panelW <= 0) {
            return;
        }
        if (closeState == 0) {
            if (frozen || admit(now, 0L, 1)) {
                closeState = 1;
                float cy = panelY + panelH / 2;
                // 和开场同一处、同一种火花（槽 4、5）：这时开场早已走完，槽空着
                build(4, CodexTheme.ARC_SPARK, panelX, cy - 14, panelX, cy + 14, 1.8f, 4f, ArcEffect.BRANCHES, 0, 0, 0, 0);
                build(5, CodexTheme.ARC_SPARK, panelX + panelW - 1, cy - 14, panelX + panelW - 1, cy + 14, 1.8f, 4f, ArcEffect.BRANCHES, 0, 0, 0, 0);
                for (int k = 4; k <= 5; k++) {
                    peak[k] = 0.9f;
                    thick[k] = 0.85f;
                    life[k] = SIDE_SPARK_MS;
                }
            } else {
                closeState = 2;
            }
        }
        if (closeState != 1) {
            return;
        }
        float a = envelope((closeT - CLOSE_SPARK_AT) / SIDE_SPARK_MS);
        for (int s = 4; s <= 5; s++) {
            if (a * peak[s] > 0.01f && count[s] > 0) {
                drawSlot(g, s, a * peak[s], 0f);
            }
        }
    }

    void startWipe(long now, int top, int bottom) {
        count[WIPE] = 0;
        if (bottom - top < 16 || !allowPriority(now)) {
            return;
        }
        clearTag(TAG_HOVER);
        float len = bottom - top;
        build(WIPE, CodexTheme.ARC_IDLE, 0f, top + 2, 0f, bottom - 2, curvePx(IDLE, len, 7f), Math.min(len / 4f, 10f),
                ArcEffect.BRANCHES, 0, 0, 0, 0);
        peak[WIPE] = 0.9f;
        thick[WIPE] = 1f;
        life[WIPE] = GuideIntro.WIPE_MS;
    }

    boolean hasWipeArc() {
        return count[WIPE] > 0;
    }

    // progress 传线性的擦除进度，不是缓动后的
    void drawWipe(GuiGraphics g, float front, float progress) {
        if (count[WIPE] == 0) {
            return;
        }
        float a = envelope(progress) * peak[WIPE];
        if (a > 0.01f) {
            drawSlot(g, WIPE, a, front + 0.5f);
        }
    }

    boolean hoverSpark(long now, int x, int top, int w, int room) {
        if (w < 10 || !allow(now)) {
            return false;
        }
        int s = eventSlot();
        cornerSpark(s, CodexTheme.ARC_SPARK, x, top, w, room);
        spawn(s, TAG_HOVER, now, HOVER_MS, 1f, 1f);
        return true;
    }

    private void cornerSpark(int s, int color, int x, int top, int w, int room) {
        int r = Math.max(3, room);
        float sx = x + 1.5f;
        float sy = top + 3f;
        float len = Math.max(12f, Math.min(22f, w * 0.3f));
        float ex = sx + len;
        float ey = top - r + 2;
        build(s, color, sx, sy, ex, ey, 1.9f, 3f, SHORT_BRANCHES, x - 1, top - r + 1, x + w - 1, top + 4);
    }

    // 不经过限速：调用方已经为这一批问过 allow
    void stepSpark(long now, int markX, int rowY, int rowLeft, int rowRight) {
        int s = eventSlot();
        build(s, CodexTheme.ARC_IDLE, markX + 8f, rowY + 3f, markX - 12f, rowY - 1f, 1.2f, 2.5f, SHORT_BRANCHES,
                rowLeft, rowY - 2, rowRight - 1, rowY + 3);
        spawn(s, TAG_STEP, now, STEP_MS, 1f, 0.85f);
    }

    void stepSparkCorner(long now, int x, int top, int w, int room) {
        int s = eventSlot();
        cornerSpark(s, CodexTheme.ARC_IDLE, x, top, w, room);
        spawn(s, TAG_STEP, now, STEP_MS, 1f, 0.85f);
    }

    private void spawn(int s, byte kind, long now, float lifeMs, float pk, float th) {
        tag[s] = kind;
        born[s] = now;
        life[s] = lifeMs;
        peak[s] = pk;
        thick[s] = th;
    }

    void ambient(long now, boolean active, int px, int py, int pw, int ph, int cut, int headerH, int footerH,
                 int headL, int headR, int footL, int footR, int screenW, int screenH, int force) {
        if (force < 0) {
            if (!active || showroomFreezeAge >= 0f) {
                nextAmbient = 0L;
                return;
            }
            if (nextAmbient == 0L) {
                nextAmbient = now + AMBIENT_MIN_MS + random.nextInt(AMBIENT_MAX_MS - AMBIENT_MIN_MS + 1);
                return;
            }
            if (now < nextAmbient) {
                return;
            }
        }
        int outside = Math.max(Math.max(py, screenH - (py + ph)), Math.max(px, screenW - (px + pw)));
        int valid = 0;
        if (headR - headL >= GAP_MIN) {
            valid |= 1 << SITE_HEADER;
        }
        if (footR - footL >= GAP_MIN) {
            valid |= 1 << SITE_FOOTER;
        }
        if (pw - cut * 2 - 12 >= GAP_MIN) {
            valid |= 1 << SITE_EDGE;
        }
        if (outside >= OUTSIDE_MIN) {
            valid |= 1 << SITE_OUTSIDE;
        }
        if (valid == 0) {
            nextAmbient = now + AMBIENT_MIN_MS;
            return;
        }
        if (!allow(now)) {
            // 刚有别的电弧亮过：一秒后再试，不挤在一起
            nextAmbient = now + 1000L;
            return;
        }
        nextAmbient = now + AMBIENT_MIN_MS + random.nextInt(AMBIENT_MAX_MS - AMBIENT_MIN_MS + 1);
        int site;
        if (force >= 0) {
            site = (valid & (1 << force)) != 0 ? force : (valid & (1 << SITE_EDGE)) != 0 ? SITE_EDGE : Integer.numberOfTrailingZeros(valid);
        } else {
            int pick = random.nextInt(Integer.bitCount(valid));
            site = 0;
            for (int k = 0; k < SITE_COUNT; k++) {
                if ((valid & (1 << k)) != 0 && pick-- == 0) {
                    site = k;
                    break;
                }
            }
        }
        int s = eventSlot();
        if (site == SITE_HEADER || site == SITE_FOOTER) {
            boolean header = site == SITE_HEADER;
            int left = header ? headL : footL;
            int right = header ? headR : footR;
            int gap = right - left;
            float len = Math.min(60f, gap - 8f) * (0.55f + 0.45f * random.nextFloat());
            float x0 = left + 4 + random.nextFloat() * Math.max(0f, gap - 8 - len);
            if (header) {
                float y0 = py + 11 + random.nextInt(Math.max(1, headerH - 22));
                float y1 = y0 + random.nextInt(9) - 4;
                build(s, CodexTheme.ARC_IDLE, x0, y0, x0 + len, y1, 3f, 5f, ArcEffect.BRANCHES, left, py + 4, right, py + headerH - 5);
            } else {
                int fy = py + ph - footerH;
                float y0 = fy + 7 + random.nextInt(Math.max(1, footerH - 13));
                float y1 = y0 + random.nextInt(5) - 2;
                build(s, CodexTheme.ARC_IDLE, x0, y0, x0 + len, y1, 2.2f, 4f, ArcEffect.BRANCHES, left, fy + 3, right, py + ph - 3);
            }
        } else if (site == SITE_EDGE) {
            int span = pw - cut * 2 - 12;
            float len = Math.min(span, 40f + random.nextInt(31));
            float x0 = px + cut + 6 + random.nextFloat() * (span - len);
            float y0 = py + 3;
            build(s, CodexTheme.ARC_IDLE, x0, y0, x0 + len, y0 + random.nextInt(3) - 1, 1.5f, 3f, ArcEffect.BRANCHES,
                    px + cut, py + 1, px + pw - cut, py + 5);
        } else {
            int sides = 0;
            for (int k = 0; k < 4; k++) {
                if (outsideRoom(k, px, py, pw, ph, screenW, screenH) >= OUTSIDE_MIN) {
                    sides |= 1 << k;
                }
            }
            int pick = random.nextInt(Integer.bitCount(sides));
            int side = 0;
            for (int k = 0; k < 4; k++) {
                if ((sides & (1 << k)) != 0 && pick-- == 0) {
                    side = k;
                    break;
                }
            }
            int room = outsideRoom(side, px, py, pw, ph, screenW, screenH);
            float amp = (room - 3) / 2f;
            float curve = Math.min(2.5f, amp * 0.5f);
            float reach = Math.min(5f, amp);
            boolean horizontal = side <= 1;
            int span = (horizontal ? pw : ph) - cut * 2 - 12;
            float len = Math.max(20f, Math.min(span, 30f + random.nextInt(41)));
            float along = random.nextFloat() * Math.max(0f, span - len);
            if (horizontal) {
                float x0 = px + cut + 6 + along;
                float lo = side == 0 ? 1 : py + ph + 1;
                float hi = side == 0 ? py - 2 : screenH - 2;
                float y = (lo + hi) / 2f;
                build(s, CodexTheme.ARC_IDLE, x0, y, x0 + len, y, curve, reach, ArcEffect.BRANCHES, px, lo, px + pw, hi);
            } else {
                float y0 = py + cut + 6 + along;
                float lo = side == 2 ? 1 : px + pw + 1;
                float hi = side == 2 ? px - 2 : screenW - 2;
                float x = (lo + hi) / 2f;
                build(s, CodexTheme.ARC_IDLE, x, y0, x, y0 + len, curve, reach, ArcEffect.BRANCHES, lo, py, hi, py + ph);
            }
        }
        spawn(s, TAG_AMBIENT, now, 150f + random.nextInt(101), 0.62f, 0.9f);
    }

    private static int outsideRoom(int side, int px, int py, int pw, int ph, int screenW, int screenH) {
        return switch (side) {
            case 0 -> py;
            case 1 -> screenH - (py + ph);
            case 2 -> px;
            default -> screenW - (px + pw);
        };
    }

    void clearEvents() {
        for (int s = WIPE; s < SLOTS; s++) {
            count[s] = 0;
        }
    }

    // 首页滚动时用：火花钉在屏幕上，格子已经滑走了
    void clearHover() {
        clearTag(TAG_HOVER);
    }

    private void clearTag(byte kind) {
        for (int s = FIRST_EVENT; s < SLOTS; s++) {
            if (tag[s] == kind) {
                count[s] = 0;
            }
        }
    }

    void draw(GuiGraphics g, long now, float show) {
        float freeze = showroomFreezeAge;
        for (int s = FIRST_EVENT; s < SLOTS; s++) {
            if (count[s] == 0) {
                continue;
            }
            float age = freeze >= 0f ? Math.min(freeze, life[s] * 0.99f) : now - born[s];
            if (age >= life[s]) {
                count[s] = 0;
                continue;
            }
            float a = envelope(age / life[s]) * peak[s] * show;
            if (a > 0.01f) {
                drawSlot(g, s, a, 0f);
            }
        }
    }

    static float envelope(float t) {
        if (t <= 0f || t >= 1f) {
            return 0f;
        }
        float attack = ATTACK / 100f;
        float hold = HOLD / 100f;
        if (t < attack) {
            return t / attack;
        }
        if (t < hold) {
            return 1f;
        }
        float k = 1f - (t - hold) / (1f - hold);
        return k * k;
    }

    private void drawSlot(GuiGraphics g, int s, float a, float dx) {
        int n = count[s];
        int base = s * SEG;
        float th = thick[s];
        int glowC = glow[s];
        int coreC = core[s];
        int hotC = hot[s];
        int trunk = ArcEffect.Kind.TRUNK.ordinal();
        int fork = ArcEffect.Kind.FORK.ordinal();
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < n; i++) {
                int k = kinds[base + i];
                if (pass == 2 && k != trunk) {
                    continue;
                }
                float width;
                float alpha;
                int color;
                if (pass == 0) {
                    width = (k == trunk ? 3f : k == fork ? 2.4f : 1.8f) * th;
                    alpha = a * (k == trunk ? 0.26f : k == fork ? 0.2f : 0.15f);
                    color = glowC;
                } else if (pass == 1) {
                    width = (k == trunk ? 1f : k == fork ? 0.9f : 0.7f) * th;
                    alpha = a * (k == trunk ? 0.92f : k == fork ? 0.8f : 0.62f);
                    color = coreC;
                } else {
                    width = 0.5f * th;
                    alpha = a * 0.85f;
                    color = hotC;
                }
                int c = GuideTheme.withAlpha(color, (int) (255 * alpha));
                if ((c >>> 24) <= 2) {
                    continue;
                }
                int o = (base + i) * 4;
                CodexTheme.segment(g, seg[o] + dx, seg[o + 1], seg[o + 2] + dx, seg[o + 3], width, c, c);
            }
        }
    }
}
