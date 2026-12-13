package com.flameforge.essentialcraft5.client.screen;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// 纯函数：渲染、点击判定、展示厅量测和 GameTest 都只用这里算出的矩形，不另外凑坐标；常量照原型量的。
// 坐标全是整数，居中向下取整，多出的 1 像素留右下；等分用 split，除不尽的从左边起每份多给 1。
// 同一行控件上沿、高度一致；字只给框，在框里量了再省略或折行，不出框。
// 窄窗口（台子宽不到 WIDE_MIN）左栏缩窄、窄列从 96 缩到 80，高度不够先去形状说明；比 MIN_FRAME_W × MIN_FRAME_H 还小只写「窗口太小」
public final class BuilderPanelLayout {

    public static final int MARGIN = 6;
    public static final int MAX_W = 520;
    public static final int MAX_H = 300;
    public static final int MIN_FRAME_W = 300;
    public static final int MIN_FRAME_H = 200;
    // 对应界面宽 427 以下（415 加两边各 6）
    public static final int WIDE_MIN = 415;
    public static final int PAD = 7;
    public static final int TITLE_TOP = 5;
    public static final int TITLE_H = 11;
    public static final int RULE1 = 19;
    public static final int MAIN_TOP = 23;
    public static final int BOTTOM_ROOM = 38;
    public static final int BAR_H = 30;
    public static final int BAR_BTN_H = 20;
    public static final int GAP = 6;
    public static final int TAB_MIN_W = 40;
    public static final int TAB_H = 13;
    public static final int TAB_GAP = 2;
    public static final int CONTENT_TOP = 17;
    // 字高 8 + 1
    public static final int HEAD_H = 9;
    public static final int HEAD_GAP = 11;
    // 字高 8 + 2
    public static final int LINE = 10;
    public static final int ROW = 22;
    public static final int SHAPE_H = 28;
    public static final int SHAPE_GAP = 2;
    public static final int MODE_H = 13;
    public static final int MODE_PITCH = 14;
    public static final int SIDE_W = 96;
    public static final int SIDE_W_NARROW = 80;
    public static final int COL_GAP = 7;
    public static final int MIX_PITCH = 18;
    public static final int SLOT = 18;
    public static final int SLOT_PITCH = 19;
    public static final int MINI = 9;
    public static final int CLOSE = 11;
    public static final int TOGGLE_W = 16;
    public static final int TOGGLE_H = 9;
    public static final int MRU_BAR_W = 40;
    public static final int MRU_BAR_H = 5;
    public static final int UNDO_MIN_W = 66;
    public static final int STOP_MIN_W = 40;
    public static final int PROGRESS_MAX_W = 168;
    public static final int NOTE_MIN_W = 80;
    public static final int INFO_H = 34;
    public static final int SCROLLBAR = 3;
    public static final int SCROLL_ROOM = 5;

    public enum Page {
        RANGE,
        BLOCK,
        MODULES
    }

    public record Rect(int x, int y, int w, int h) {
        public int right() {
            return x + w;
        }

        public int bottom() {
            return y + h;
        }

        public boolean contains(double px, double py) {
            return px >= x && py >= y && px < x + w && py < y + h;
        }

        public boolean intersects(Rect o) {
            return x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h;
        }

        public boolean inside(Rect o) {
            return x >= o.x && y >= o.y && x + w <= o.x + o.w && y + h <= o.y + o.h;
        }
    }

    public record Inputs(int width, int height, Page page, int shapes, int modes, int slots, boolean running,
                         int titleWidth, int mruLabelWidth, int mruTextWidth, int tabLabelWidth, int modeLabelWidth,
                         int undoLabelWidth, int stopLabelWidth, int sizeLabelWidth, int discardCandidates) {
    }

    // 测试和展示厅量测按名字认框；同一块（parent）里的框不许重叠，row 相同的中线一致
    public record Box(String id, Rect rect, String parent, @Nullable String row) {
    }

    public record MixRow(Rect row, Rect icon, Rect minus, Rect value, Rect plus, Rect percent, Rect remove, Rect add) {
    }

    public record ModuleRow(Rect row, Rect icon, Rect name, Rect desc, Rect toggle, Rect remove) {
    }

    public final Inputs in;
    public final boolean tooSmall;
    public final boolean narrow;
    public final Rect frame;
    @Nullable
    public final Rect title;
    @Nullable
    public final Rect close;
    @Nullable
    public final Rect mruLabel;
    @Nullable
    public final Rect mruBar;
    @Nullable
    public final Rect mruText;
    @Nullable
    public final Rect lockNote;
    public final int rule1Y;
    @Nullable
    public final Rect left;
    @Nullable
    public final Rect blueprint;
    @Nullable
    public final Rect info;
    public final List<Rect> infoLines;
    public final List<Rect> sizeMinus;
    public final List<Rect> sizePlus;
    public final List<Rect> sizeLabels;
    @Nullable
    public final Rect sizeText;
    public final List<Rect> tabs;
    @Nullable
    public final Rect tabRule;
    @Nullable
    public final Rect content;
    @Nullable
    public final Rect shapeHead;
    public final List<Rect> shapeButtons;
    @Nullable
    public final Rect shapeTip;
    @Nullable
    public final Rect modeHead;
    public final List<Rect> modeRows;
    public final List<Rect> modeDescs;
    @Nullable
    public final Rect onlyFill;
    @Nullable
    public final Rect listHead;
    @Nullable
    public final Rect listWell;
    @Nullable
    public final Rect listView;
    @Nullable
    public final Rect columnRule;
    @Nullable
    public final Rect mixHead;
    @Nullable
    public final Rect mixBar;
    public final List<MixRow> mixRows;
    @Nullable
    public final Rect moduleHead;
    public final List<ModuleRow> moduleRows;
    @Nullable
    public final Rect limits;
    public final boolean limitsFull;
    @Nullable
    public final Rect discardHead;
    @Nullable
    public final Rect discardGrid;
    public final int discardCols;
    @Nullable
    public final Rect discardNote;
    public final int rule2Y;
    @Nullable
    public final Rect bar;
    @Nullable
    public final Rect undo;
    @Nullable
    public final Rect undoNote;
    @Nullable
    public final Rect progress;
    @Nullable
    public final Rect stop;
    @Nullable
    public final Rect tooSmallNote;

    private final List<Box> boxes = new ArrayList<>();

    private BuilderPanelLayout(Inputs in) {
        this.in = in;
        int fw = Math.min(in.width - 2 * MARGIN, MAX_W);
        int fh = Math.min(in.height - 2 * MARGIN, MAX_H);
        this.tooSmall = fw < MIN_FRAME_W || fh < MIN_FRAME_H;
        this.narrow = fw < WIDE_MIN;
        if (tooSmall) {
            int w = Math.max(1, Math.min(in.width - 4, 200));
            int h = Math.max(1, Math.min(in.height - 4, 40));
            this.frame = new Rect((in.width - w) / 2, (in.height - h) / 2, w, h);
            int d = Math.max(0, Math.min(4, Math.min((w - 1) / 2, (h - 1) / 2)));
            this.tooSmallNote = new Rect(frame.x + d, frame.y + d, w - 2 * d, h - 2 * d);
            add("frame", frame, "screen", null);
            add("tooSmallNote", tooSmallNote, "frame", null);
            title = close = mruLabel = mruBar = mruText = lockNote = null;
            rule1Y = rule2Y = 0;
            left = blueprint = info = sizeText = tabRule = content = null;
            infoLines = sizeMinus = sizePlus = sizeLabels = tabs = shapeButtons = modeRows = modeDescs = List.of();
            shapeHead = shapeTip = modeHead = onlyFill = listHead = listWell = listView = columnRule = mixHead = mixBar = null;
            mixRows = List.of();
            moduleHead = limits = discardHead = discardGrid = discardNote = null;
            moduleRows = List.of();
            limitsFull = false;
            discardCols = 0;
            bar = undo = undoNote = progress = stop = null;
            return;
        }
        this.tooSmallNote = null;
        int x0 = (in.width - fw) / 2;
        int y0 = (in.height - fh) / 2;
        this.frame = new Rect(x0, y0, fw, fh);
        add("frame", frame, "screen", null);

        int rowY = y0 + TITLE_TOP;
        this.close = new Rect(x0 + fw - PAD - CLOSE, rowY, CLOSE, CLOSE);
        int mruRight = close.x - 5;
        int mruTextW = Math.max(0, in.mruTextWidth);
        this.mruText = new Rect(mruRight - mruTextW, rowY, mruTextW, TITLE_H);
        this.mruBar = new Rect(mruText.x - 4 - MRU_BAR_W, rowY + (TITLE_H - MRU_BAR_H) / 2, MRU_BAR_W, MRU_BAR_H);
        this.mruLabel = new Rect(mruBar.x - 3 - in.mruLabelWidth, rowY, in.mruLabelWidth, TITLE_H);
        int titleX = x0 + PAD + 2;
        int titleW = Math.max(0, Math.min(in.titleWidth, mruLabel.x - 8 - titleX));
        this.title = new Rect(titleX, rowY, titleW, TITLE_H);
        int noteX = title.right() + 6;
        int noteW = mruLabel.x - 6 - noteX;
        this.lockNote = noteW >= 30 ? new Rect(noteX, rowY, noteW, TITLE_H) : null;
        add("title", title, "frame", "titleRow");
        if (lockNote != null) {
            add("lockNote", lockNote, "frame", "titleRow");
        }
        add("mruLabel", mruLabel, "frame", "titleRow");
        add("mruBar", mruBar, "frame", "titleRow");
        add("mruText", mruText, "frame", "titleRow");
        add("close", close, "frame", "titleRow");
        this.rule1Y = y0 + RULE1;

        int mainY = y0 + MAIN_TOP;
        int mainH = fh - MAIN_TOP - BOTTOM_ROOM;
        int px = x0 + PAD;
        int pw = narrow ? clamp(fw * 34 / 100, 104, 150) : clamp(fw * 40 / 100, 150, 200);
        int rx = px + pw + GAP;
        int rw = x0 + fw - PAD - rx;
        this.left = new Rect(px, mainY, pw, mainH);
        add("left", left, "frame", null);
        this.blueprint = new Rect(px + 4, mainY + 4, pw - 8, mainH - 8 - INFO_H - 2);
        this.info = new Rect(px + 5, mainY + mainH - INFO_H - 3, pw - 10, INFO_H);
        add("blueprint", blueprint, "left", null);
        add("info", info, "left", null);
        this.infoLines = List.of(new Rect(info.x, info.y + 1, info.w, HEAD_H), new Rect(info.x, info.y + 11, info.w, 11),
                new Rect(info.x, info.y + 24, info.w, HEAD_H));
        for (int i = 0; i < infoLines.size(); i++) {
            add("infoLine" + i, infoLines.get(i), "info", null);
        }
        Rect sizeLine = infoLines.get(1);
        List<Rect> minus = new ArrayList<>(2);
        List<Rect> plus = new ArrayList<>(2);
        List<Rect> labels = new ArrayList<>(2);
        int cx = sizeLine.right();
        int by = sizeLine.y + 1;
        // 窄版不写单字标签（悬停提示照样有），把地方让给左边的「12 × 12」
        int labelW = narrow ? 0 : in.sizeLabelWidth;
        for (int k = 1; k >= 0; k--) {
            cx -= MINI;
            Rect p = new Rect(cx, by, MINI, MINI);
            cx -= MINI + 1;
            Rect m = new Rect(cx, by, MINI, MINI);
            cx -= labelW + (narrow ? 0 : 1);
            Rect lab = new Rect(cx, by, labelW, MINI);
            cx -= narrow ? 3 : 5;
            minus.add(0, m);
            plus.add(0, p);
            labels.add(0, lab);
        }
        this.sizeMinus = List.copyOf(minus);
        this.sizePlus = List.copyOf(plus);
        this.sizeLabels = List.copyOf(labels);
        this.sizeText = new Rect(sizeLine.x, sizeLine.y, Math.max(0, cx - sizeLine.x), sizeLine.h);
        for (int k = 0; k < 2; k++) {
            add("sizeLabel" + k, sizeLabels.get(k), "infoLine1", "sizeRow");
            add("sizeMinus" + k, sizeMinus.get(k), "infoLine1", "sizeRow");
            add("sizePlus" + k, sizePlus.get(k), "infoLine1", "sizeRow");
        }
        add("sizeText", sizeText, "infoLine1", null);

        int tabW = Math.max(TAB_MIN_W, in.tabLabelWidth + 8);
        if (3 * tabW + 2 * TAB_GAP > rw) {
            tabW = (rw - 2 * TAB_GAP) / 3;
        }
        List<Rect> tabList = new ArrayList<>(3);
        for (int i = 0; i < 3; i++) {
            Rect t = new Rect(rx + i * (tabW + TAB_GAP), mainY, tabW, TAB_H);
            tabList.add(t);
            add("tab" + i, t, "frame", "tabRow");
        }
        this.tabs = List.copyOf(tabList);
        int tabsRight = tabList.get(2).right() + TAB_GAP;
        this.tabRule = new Rect(tabsRight, mainY + TAB_H - 1, Math.max(0, rx + rw - tabsRight), 1);
        int cy = mainY + CONTENT_TOP;
        int ch = mainH - CONTENT_TOP;
        this.content = new Rect(rx, cy, rw, ch);
        add("content", content, "frame", null);

        Rect shapeHeadR = null;
        Rect shapeTipR = null;
        Rect modeHeadR = null;
        Rect onlyFillR = null;
        List<Rect> shapeBtns = new ArrayList<>();
        List<Rect> modeRowList = new ArrayList<>();
        List<Rect> modeDescList = new ArrayList<>();
        Rect listHeadR = null;
        Rect listWellR = null;
        Rect listViewR = null;
        Rect columnRuleR = null;
        Rect mixHeadR = null;
        Rect mixBarR = null;
        List<MixRow> mixRowList = new ArrayList<>();
        Rect moduleHeadR = null;
        List<ModuleRow> moduleRowList = new ArrayList<>();
        Rect limitsR = null;
        boolean full = false;
        Rect discardHeadR = null;
        Rect discardGridR = null;
        Rect discardNoteR = null;
        int cols = 0;
        int sideW = narrow ? SIDE_W_NARROW : SIDE_W;
        int w1 = rw - sideW - COL_GAP;
        int sideX = rx + w1 + COL_GAP;
        switch (in.page) {
            case RANGE -> {
                shapeHeadR = new Rect(rx, cy, rw, HEAD_H);
                add("shapeHead", shapeHeadR, "content", null);
                int n = Math.max(1, in.shapes);
                for (int[] part : split(rx, rw, n, SHAPE_GAP)) {
                    Rect b = new Rect(part[0], cy + HEAD_GAP, part[1], SHAPE_H);
                    shapeBtns.add(b);
                    add("shape" + (shapeBtns.size() - 1), b, "content", "shapeRow");
                }
                int afterShapes = cy + HEAD_GAP + SHAPE_H;
                int modesH = HEAD_GAP + (in.modes > 1 ? (in.modes - 1) * MODE_PITCH + MODE_H : 14);
                boolean tip = ch - (afterShapes + 2 + 20 + 5 - cy) >= modesH;
                if (tip) {
                    shapeTipR = new Rect(rx, afterShapes + 2, rw, 20);
                    add("shapeTip", shapeTipR, "content", null);
                }
                int modeY = tip ? shapeTipR.bottom() + 5 : afterShapes + 2;
                modeHeadR = new Rect(rx, modeY, rw, HEAD_H);
                add("modeHead", modeHeadR, "content", null);
                if (in.modes > 1) {
                    int descX = rx + 4 + 9 + 4 + in.modeLabelWidth + 8;
                    int descW = rx + rw - 4 - descX;
                    for (int i = 0; i < in.modes; i++) {
                        Rect r = new Rect(rx, modeY + HEAD_GAP + i * MODE_PITCH, rw, MODE_H);
                        modeRowList.add(r);
                        add("mode" + i, r, "content", null);
                        if (descW >= 40) {
                            Rect d = new Rect(descX, r.y, descW, MODE_H);
                            modeDescList.add(d);
                            add("modeDesc" + i, d, "mode" + i, null);
                        }
                    }
                } else {
                    onlyFillR = new Rect(rx, modeY + HEAD_GAP, rw, 14);
                    add("onlyFill", onlyFillR, "content", null);
                }
            }
            case BLOCK -> {
                columnRuleR = new Rect(rx + w1 + COL_GAP / 2, cy, 1, ch);
                listHeadR = new Rect(rx, cy, w1, HEAD_H);
                listWellR = new Rect(rx, cy + HEAD_GAP, w1, ch - HEAD_GAP);
                listViewR = new Rect(rx + 1, cy + HEAD_GAP + 1, w1 - 2, ch - HEAD_GAP - 2);
                add("listHead", listHeadR, "content", null);
                add("listWell", listWellR, "content", null);
                add("columnRule", columnRuleR, "content", null);
                mixHeadR = new Rect(sideX, cy, sideW, HEAD_H);
                mixBarR = new Rect(sideX, cy + HEAD_GAP, sideW, 6);
                add("mixHead", mixHeadR, "content", null);
                add("mixBar", mixBarR, "content", null);
                for (int i = 0; i < 4; i++) {
                    int ry = cy + 20 + i * MIX_PITCH;
                    Rect row = new Rect(sideX, ry, sideW, MIX_PITCH - 1);
                    Rect icon = new Rect(sideX, ry, 16, 16);
                    Rect minusR = new Rect(sideX + 20, ry + 4, MINI, MINI);
                    Rect value = new Rect(minusR.right(), ry + 4, MINI, MINI);
                    Rect plusR = new Rect(value.right(), ry + 4, MINI, MINI);
                    Rect remove = new Rect(sideX + sideW - MINI, ry + 4, MINI, MINI);
                    Rect pct = new Rect(plusR.right() + 4, ry + 4, Math.max(0, remove.x - 3 - plusR.right() - 4), MINI);
                    Rect addR = new Rect(sideX, ry + 2, sideW, 13);
                    MixRow mixRow = new MixRow(row, icon, minusR, value, plusR, pct, remove, addR);
                    mixRowList.add(mixRow);
                    String rowId = "mixRow" + i;
                    add(rowId, row, "content", null);
                    add(rowId + "Icon", icon, rowId, null);
                    add(rowId + "Minus", minusR, rowId, rowId);
                    add(rowId + "Value", value, rowId, rowId);
                    add(rowId + "Plus", plusR, rowId, rowId);
                    add(rowId + "Pct", pct, rowId, rowId);
                    add(rowId + "Remove", remove, rowId, rowId);
                }
            }
            case MODULES -> {
                columnRuleR = new Rect(rx + w1 + COL_GAP / 2, cy, 1, ch);
                add("columnRule", columnRuleR, "content", null);
                moduleHeadR = new Rect(rx, cy, w1, HEAD_H);
                add("moduleHead", moduleHeadR, "content", null);
                int slots = Math.max(0, in.slots);
                for (int i = 0; i < slots; i++) {
                    int ry = cy + HEAD_GAP + i * (ROW + 1);
                    Rect row = new Rect(rx, ry, w1, ROW);
                    Rect remove = new Rect(rx + w1 - 4 - MINI, ry + (ROW - MINI) / 2, MINI, MINI);
                    Rect toggle = new Rect(remove.x - 3 - TOGGLE_W, ry + (ROW - TOGGLE_H) / 2, TOGGLE_W, TOGGLE_H);
                    Rect icon = new Rect(rx + 3, ry + 3, 16, 16);
                    Rect name = new Rect(rx + 23, ry + 2, Math.max(0, toggle.x - 3 - rx - 23), HEAD_H);
                    Rect desc = new Rect(rx + 23, ry + 12, Math.max(0, toggle.x - 3 - rx - 23), HEAD_H);
                    ModuleRow moduleRow = new ModuleRow(row, icon, name, desc, toggle, remove);
                    moduleRowList.add(moduleRow);
                    String rowId = "moduleRow" + i;
                    add(rowId, row, "content", null);
                    add(rowId + "Icon", icon, rowId, null);
                    add(rowId + "Name", name, rowId, null);
                    add(rowId + "Desc", desc, rowId, null);
                    add(rowId + "Toggle", toggle, rowId, rowId);
                    add(rowId + "Remove", remove, rowId, rowId);
                }
                int ly = cy + HEAD_GAP + slots * (ROW + 1) + 4;
                int room = cy + ch - ly;
                if (room >= HEAD_GAP + 5 * LINE - 2 && w1 >= 150) {
                    limitsR = new Rect(rx, ly, w1, HEAD_GAP + 5 * LINE - 2);
                    full = true;
                } else if (room >= 2 * LINE - 1) {
                    limitsR = new Rect(rx, ly, w1, 2 * LINE - 1);
                }
                if (limitsR != null) {
                    add("limits", limitsR, "content", null);
                }
                discardHeadR = new Rect(sideX, cy, sideW, HEAD_H);
                add("discardHead", discardHeadR, "content", null);
                cols = Math.max(1, (sideW - SCROLL_ROOM + 1) / SLOT_PITCH);
                int rows = Math.max(1, (Math.max(0, in.discardCandidates) + cols - 1) / cols);
                int gh = Math.max(SLOT, Math.min(rows * SLOT_PITCH - 1, ch - HEAD_GAP - 12));
                discardGridR = new Rect(sideX, cy + HEAD_GAP, sideW, gh);
                discardNoteR = new Rect(sideX, discardGridR.bottom() + 3, sideW, HEAD_H);
                add("discardGrid", discardGridR, "content", null);
                add("discardNote", discardNoteR, "content", null);
            }
            default -> {
            }
        }
        this.shapeHead = shapeHeadR;
        this.shapeButtons = List.copyOf(shapeBtns);
        this.shapeTip = shapeTipR;
        this.modeHead = modeHeadR;
        this.modeRows = List.copyOf(modeRowList);
        this.modeDescs = List.copyOf(modeDescList);
        this.onlyFill = onlyFillR;
        this.listHead = listHeadR;
        this.listWell = listWellR;
        this.listView = listViewR;
        this.columnRule = columnRuleR;
        this.mixHead = mixHeadR;
        this.mixBar = mixBarR;
        this.mixRows = List.copyOf(mixRowList);
        this.moduleHead = moduleHeadR;
        this.moduleRows = List.copyOf(moduleRowList);
        this.limits = limitsR;
        this.limitsFull = full;
        this.discardHead = discardHeadR;
        this.discardGrid = discardGridR;
        this.discardNote = discardNoteR;
        this.discardCols = cols;

        this.rule2Y = y0 + fh - BAR_H - 6;
        this.bar = new Rect(x0 + PAD, y0 + fh - BAR_H - 4, fw - 2 * PAD, BAR_H);
        add("bar", bar, "frame", null);
        int btnY = bar.y + (BAR_H - BAR_BTN_H) / 2;
        int undoW = Math.max(UNDO_MIN_W, in.undoLabelWidth + 10);
        int stopW = Math.max(STOP_MIN_W, in.stopLabelWidth + 10);
        this.undo = new Rect(bar.x, btnY, undoW, BAR_BTN_H);
        this.stop = new Rect(bar.right() - stopW, btnY, stopW, BAR_BTN_H);
        int mx = undo.right() + 5;
        int mw = stop.x - 5 - mx;
        int pwidth = in.running ? Math.max(0, Math.min(PROGRESS_MAX_W, mw - NOTE_MIN_W)) : 0;
        int dw = mw - (pwidth > 0 ? pwidth + 6 : 0);
        this.undoNote = new Rect(mx, bar.y, Math.max(0, dw), BAR_H);
        this.progress = pwidth > 0 ? new Rect(mx + dw + 6, bar.y, pwidth, BAR_H) : null;
        add("undo", undo, "bar", "barRow");
        add("undoNote", undoNote, "bar", null);
        if (progress != null) {
            add("progress", progress, "bar", null);
        }
        add("stop", stop, "bar", "barRow");
    }

    public static BuilderPanelLayout compute(Inputs in) {
        return new BuilderPanelLayout(in);
    }

    public List<Box> boxes() {
        return Collections.unmodifiableList(boxes);
    }

    @Nullable
    public Rect box(String id) {
        for (Box box : boxes) {
            if (box.id().equals(id)) {
                return box.rect();
            }
        }
        return null;
    }

    public String describe() {
        StringBuilder out = new StringBuilder();
        out.append(in.width).append('x').append(in.height).append(' ').append(in.page).append(' ')
                .append(tooSmall ? "tooSmall" : narrow ? "narrow" : "wide").append(" |");
        for (Box box : boxes) {
            Rect r = box.rect();
            out.append(' ').append(box.id()).append(' ').append(r.x).append(',').append(r.y).append(',').append(r.w).append(',').append(r.h).append(';');
        }
        return out.toString();
    }

    private void add(String id, Rect rect, String parent, @Nullable String row) {
        boxes.add(new Box(id, rect, parent, row));
    }

    public static List<int[]> split(int x, int w, int n, int gap) {
        int total = w - gap * (n - 1);
        int base = Math.floorDiv(total, n);
        int rem = total - base * n;
        List<int[]> out = new ArrayList<>(n);
        int cx = x;
        for (int i = 0; i < n; i++) {
            int cw = base + (i < rem ? 1 : 0);
            out.add(new int[] {cx, cw});
            cx += cw + gap;
        }
        return out;
    }

    public static int center(int x, int w, int inner) {
        return x + Math.floorDiv(w - inner, 2);
    }

    // 字距 1 加中文字形右边留的 1，都不着墨；按字宽直接居中，中文偏左 1 像素（截图量：两字页签左 11 右 13）。
    // 减掉这 2 像素再居中，中文正好居中，英文和数字左右留白相差也不超过 1 像素
    public static final int TEXT_TAIL = 2;

    public static int centerText(int x, int w, int textWidth) {
        return Math.max(x, center(x, w, Math.max(0, textWidth - TEXT_TAIL)));
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
