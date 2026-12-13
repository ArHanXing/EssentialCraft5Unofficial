package com.flameforge.essentialcraft5.client.guide;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import com.flameforge.essentialcraft5.client.guide.GuideContent.Block;
import com.flameforge.essentialcraft5.client.guide.GuideContent.BlockType;
import com.flameforge.essentialcraft5.client.guide.GuideMarkup.Rich;
import com.flameforge.essentialcraft5.client.guide.GuideTextLayout.Line;
import com.flameforge.essentialcraft5.client.guide.GuideView.EntryView;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

// layout 在宽度定了时把行折好、列宽算好、配方查好；render 每帧只按结果画，不解析、不测宽、不分配
// 块里不放常驻动画：阅读栏是读字的地方
@OnlyIn(Dist.CLIENT)
final class GuideBlocks {

    private static final int LH = GuideTheme.LINE_H;
    private static final int TAIL = GuideTheme.LINE_TAIL;

    private GuideBlocks() {}

    abstract static class Laid {
        int height;
        @Nullable
        BlockType type;

        abstract void render(GuideRender r, int x, int y, int w);

        boolean mouseClicked(double mx, double my, int button, int x, int y, int w) {
            return false;
        }

        boolean mouseScrolled(double mx, double my, double delta, int x, int y, int w) {
            return false;
        }

        boolean mouseDragged(double mx, double my, int button, double dx, double dy, int x, int y, int w) {
            return false;
        }

        boolean mouseReleased(double mx, double my, int button, int x, int y, int w) {
            return false;
        }
    }

    static final class Ctx {
        final GuideView view;
        final GuideTextLayout text;
        final GuideMedia media;
        final int width;
        // 同一段里的几张键值表共用一个标签列宽，不然各按各的最长标签定宽，上下几张表的中缝错开
        // 由 GuideReader 在排每张键值表前按所在的那一段设置，其余块为 0
        int kvLabelHint;

        Ctx(GuideView view, GuideTextLayout text, GuideMedia media, int width) {
            this.view = view;
            this.text = text;
            this.media = media;
            this.width = width;
        }

        Line[] wrap(@Nullable String raw, int color, boolean bold, int w) {
            return text.wrap(view.rich(raw, color, bold), w);
        }
    }

    @Nullable
    static Laid layout(Block b, Ctx c) {
        Laid laid = switch (b.type) {
            case H -> new Heading(c.wrap(b.text, GuideTheme.HEADING, false, c.width - 7));
            case P -> new Paragraph(c.wrap(b.text, GuideTheme.BODY, false, c.width));
            case LIST -> ListLaid.of(b, c, b.ordered ? ListLaid.ORDERED : ListLaid.BULLET);
            case STEPS -> ListLaid.of(b, c, ListLaid.STEPS);
            case KV -> KvLaid.of(b, c);
            case TABLE -> TableLaid.of(b, c);
            case TIP -> TipLaid.of(b, c);
            case FORMULA -> new FormulaLaid(c.wrap(b.text, GuideTheme.PEARL, false, c.width - 24));
            case ITEMS -> ItemsLaid.of(b, c);
            case RECIPE, STRUCTURE, RITUAL, IMAGE -> FigureBlocks.layout(b, c);
            case ENTITY -> new EntityLaid(b.entity, b.entityNbt, b.entityName, b.entityScale, b.height, c);
            case DIVIDER -> new Divider();
            case QUOTE -> QuoteLaid.of(b, c);
        };
        if (laid != null) {
            laid.type = b.type;
        }
        return laid;
    }

    static int kvNaturalLabelWidth(Block b, Ctx c) {
        int natural = 0;
        for (List<String> row : b.rows) {
            natural = Math.max(natural, c.text.naturalWidth(c.view.rich(row.get(0), GuideTheme.LABEL, false)));
        }
        return natural;
    }

    static Laid pager(@Nullable GuideView.EntryView prev, @Nullable GuideView.EntryView next, GuideView.EntryView here, Ctx c) {
        return new PagerLaid(prev, next, here, c);
    }

    static Laid title(EntryView ev, Ctx c) {
        return new TitleLaid(ev, c);
    }

    static Laid message(String text, Ctx c) {
        return new Paragraph(c.text.wrap(GuideMarkup.literal(text, GuideTheme.MIST), c.width));
    }

    static Laid richMessage(String raw, Ctx c) {
        return new Paragraph(c.wrap(raw, GuideTheme.MIST, false, c.width));
    }

    static Laid lines(Line[] lines) {
        return new Paragraph(lines);
    }

    private static final class TitleLaid extends Laid {
        private static final int ICON = 26;
        final EntryView ev;
        final ItemStack icon;
        final String crumb;
        final int crumbW;
        final Line[] title;
        final Line[] summary;
        final int summaryY;
        final String chipDone;
        final String chipNext;
        final String chipOptional;
        final boolean step;

        TitleLaid(EntryView ev, Ctx c) {
            this.ev = ev;
            this.icon = ev.icon();
            this.step = ev.entry.isStep();
            this.chipDone = net.minecraft.client.resources.language.I18n.get("guide.essentialcraft5.step.done");
            this.chipNext = net.minecraft.client.resources.language.I18n.get("guide.essentialcraft5.step.next");
            this.chipOptional = net.minecraft.client.resources.language.I18n.get("guide.essentialcraft5.step.optional");
            int chipRoom = step ? GuideTheme.chipWidth(c.text.font(), longest(c)) + 6 : 0;
            this.crumb = GuideTheme.ellipsize(c.text.font(), ev.cat.title(), c.width - ICON - 8 - chipRoom);
            this.crumbW = c.text.font().width(crumb);
            // 标题照纯文字排（写成 {item:…} 的标题不做成指向自己的物品链接）
            this.title = c.text.wrap(GuideMarkup.literal(ev.title(), GuideTheme.PEARL), c.width - ICON - 8);
            String s = ev.summary();
            this.summary = s.isEmpty() ? new Line[0] : c.text.wrap(c.view.rich(ev.entry.summary, GuideTheme.MIST, false), c.width);
            int head = Math.max(ICON, 12 + title.length * LH);
            this.summaryY = head + 5;
            this.height = summaryY + summary.length * LH + (summary.length > 0 ? 4 : 0) + 3;
        }

        private String longest(Ctx c) {
            String best = chipDone;
            for (String s : new String[] {chipNext, chipOptional}) {
                if (c.text.font().width(s) > c.text.font().width(best)) {
                    best = s;
                }
            }
            return best;
        }

        @Override
        void render(GuideRender r, int x, int y, int w) {
            GuiGraphics g = r.g;
            GuideTheme.emblem(g, x, y, ICON, r.fill(GuideTheme.SLOT), r.fill(GuideTheme.withAlpha(GuideTheme.GLOW, 0xB0)));
            // 左上角一枚紫罗兰角标（和顶栏书徽同款）。不用品红：每一篇都有它，算不上焦点，品红留给左栏那根「当前」竖条
            CodexTheme.cornerTab(g, x + 1, y + 1, 5, r.fill(GuideTheme.ACCENT));
            if (r.solidReady()) {
                g.renderItem(icon, x + (ICON - 16) / 2, y + (ICON - 16) / 2);
            }

            int tx = x + ICON + 8;
            // 面包屑用不透明的薰衣草，对护板最低 5.8:1
            g.drawString(r.font, crumb, tx, y + 1, r.text(GuideTheme.GLOW), false);
            if (step) {
                GuideView.Progress progress = ev.view.progress();
                String chip = null;
                int color = GuideTheme.MIST;
                if (progress.done(ev)) {
                    chip = chipDone;
                    color = GuideTheme.ON;
                } else if (progress.next() == ev) {
                    chip = chipNext;
                    color = GuideTheme.LINK;
                } else if (ev.optional) {
                    chip = chipOptional;
                }
                if (chip != null) {
                    GuideTheme.chip(g, r.font, chip, tx + crumbW + 6, y - 1, color, r.alpha);
                }
            }
            r.lines(title, tx, y + 12, LH, true);
            r.lines(summary, x, y + summaryY, LH, false);

            int ly = y + height - 1;
            g.fill(x, ly, x + w, ly + 1, r.fill(GuideTheme.withAlpha(GuideTheme.EDGE, 0xE0)));
        }
    }

    private static final class Heading extends Laid {
        final Line[] lines;

        Heading(Line[] lines) {
            this.lines = lines;
            this.height = Math.max(1, lines.length) * LH;
        }

        @Override
        void render(GuideRender r, int x, int y, int w) {
            GuiGraphics g = r.g;
            // 左侧一道短竖条（上薰衣草、下紫罗兰）：扫视时一眼找到段落起点。
            // 不用品红：一屏常有好几个小标题，品红竖条会和左栏「当前条目」那根品红竖条同形同色，焦点就找不到了
            g.fillGradient(x, y, x + 2, y + 9, r.fill(GuideTheme.GLOW), r.fill(GuideTheme.ACCENT));
            r.lines(lines, x + 7, y, LH, true);
            if (lines.length > 0) {
                Line last = lines[lines.length - 1];
                int lx = x + 7 + last.width + 6;
                int ly = y + (lines.length - 1) * LH + 4;
                if (lx < x + w - 8) {
                    g.fill(lx, ly, x + w, ly + 1, r.fill(GuideTheme.withAlpha(GuideTheme.EDGE, 0xB0)));
                }
            }
        }
    }

    private static final class Paragraph extends Laid {
        final Line[] lines;

        Paragraph(Line[] lines) {
            this.lines = lines;
            this.height = lines.length * LH - (lines.length > 0 ? TAIL : 0);
        }

        @Override
        void render(GuideRender r, int x, int y, int w) {
            r.lines(lines, x, y, LH, false);
        }
    }

    private static final class ListLaid extends Laid {
        static final int BULLET = 0;
        static final int ORDERED = 1;
        static final int STEPS = 2;

        final int kind;
        final Line[][] items;
        final int[] itemY;
        final int[] itemH;
        final String[] numbers;
        final int[] numberW;
        final int indent;

        private ListLaid(int kind, Line[][] items, int[] itemY, int[] itemH, String[] numbers, int[] numberW,
                         int indent, int height) {
            this.kind = kind;
            this.items = items;
            this.itemY = itemY;
            this.itemH = itemH;
            this.numbers = numbers;
            this.numberW = numberW;
            this.indent = indent;
            this.height = height;
        }

        static ListLaid of(Block b, Ctx c, int kind) {
            int n = b.items.size();
            String[] numbers = new String[n];
            int[] numberW = new int[n];
            int indent;
            if (kind == ORDERED) {
                int maxW = 0;
                for (int i = 0; i < n; i++) {
                    numbers[i] = (i + 1) + ".";
                    maxW = Math.max(maxW, c.text.width(numbers[i]));
                }
                indent = maxW + 5;
            } else if (kind == STEPS) {
                for (int i = 0; i < n; i++) {
                    numbers[i] = String.valueOf(i + 1);
                    numberW[i] = c.text.width(numbers[i]);
                }
                indent = 21;
            } else {
                indent = 10;
            }
            int gap = kind == STEPS ? 7 : 3;
            Line[][] items = new Line[n][];
            int[] ys = new int[n];
            int[] hs = new int[n];
            int y = 0;
            for (int i = 0; i < n; i++) {
                items[i] = c.wrap(b.items.get(i), GuideTheme.BODY, false, c.width - indent);
                int h = Math.max(1, items[i].length) * LH - TAIL;
                if (kind == STEPS) {
                    h = Math.max(h, 11);
                }
                ys[i] = y;
                hs[i] = h;
                y += h + (i < n - 1 ? gap : 0);
            }
            // 步骤徽记比字高，最后一个徽记的下沿会露出块外一点，补回来
            return new ListLaid(kind, items, ys, hs, numbers, numberW, indent, y + (kind == STEPS ? 2 : 0));
        }

        @Override
        void render(GuideRender r, int x, int y, int w) {
            GuiGraphics g = r.g;
            for (int i = 0; i < items.length; i++) {
                int iy = y + itemY[i];
                if (!r.visible(iy - 3, itemH[i] + 10)) {
                    continue;
                }
                switch (kind) {
                    case ORDERED -> g.drawString(r.font, numbers[i], x, iy, r.text(GuideTheme.TAG_T), false);
                    case STEPS -> {
                        if (i < items.length - 1) {
                            int top = iy + 11;
                            int bottom = y + itemY[i + 1] - 2;
                            if (bottom > top) {
                                g.fill(x + 6, top, x + 7, bottom, r.fill(GuideTheme.withAlpha(GuideTheme.GLOW, 0x55)));
                            }
                        }
                        int bx = x;
                        int by = iy - 2;
                        CodexTheme.chamferFill(g, bx, by, 13, 13, 3, r.fill(GuideTheme.PLATE_HI));
                        CodexTheme.chamferOutline(g, bx, by, 13, 13, 3, r.fill(GuideTheme.withAlpha(GuideTheme.GLOW, 0xC0)));
                        // 13×13 的徽记，中心在第 6 列 / 第 6 行；7 行高的点阵从第 3 行画起正好上下各留 3 格
                        GuideTheme.digits(g, numbers[i], bx + 6, by + 3, r.text(GuideTheme.GLOW));
                    }
                    default -> g.fill(x + 2, iy + 3, x + 5, iy + 6, r.fill(GuideTheme.withAlpha(GuideTheme.GLOW, 0xC0)));
                }
                r.lines(items[i], x + indent, iy, LH, false);
            }
        }
    }

    private static final class KvLaid extends Laid {
        private static final int PAD_X = 6;
        private static final int PAD_Y = 3;
        private static final int GAP = 10;

        final Line[][] labels;
        final Line[][] values;
        final int[] rowY;
        final int[] rowH;
        final int labelW;

        private KvLaid(Line[][] labels, Line[][] values, int[] rowY, int[] rowH, int labelW, int height) {
            this.labels = labels;
            this.values = values;
            this.rowY = rowY;
            this.rowH = rowH;
            this.labelW = labelW;
            this.height = height;
        }

        static KvLaid of(Block b, Ctx c) {
            int n = b.rows.size();
            Rich[] lr = new Rich[n];
            Rich[] vr = new Rich[n];
            int natural = 0;
            for (int i = 0; i < n; i++) {
                lr[i] = c.view.rich(b.rows.get(i).get(0), GuideTheme.LABEL, false);
                vr[i] = c.view.rich(b.rows.get(i).get(1), GuideTheme.PEARL, false);
                natural = Math.max(natural, c.text.naturalWidth(lr[i]));
            }
            // 标签列按最长标签定宽，但最多占一半：值（尤其是列表类配置）往往更长，需要更多地方折行
            natural = Math.max(natural, c.kvLabelHint);
            int inner = c.width - PAD_X * 2 - GAP;
            int labelW = Math.max(24, Math.min(natural, inner / 2));
            int valueW = Math.max(24, inner - labelW);
            Line[][] labels = new Line[n][];
            Line[][] values = new Line[n][];
            int[] ys = new int[n];
            int[] hs = new int[n];
            int y = 0;
            for (int i = 0; i < n; i++) {
                labels[i] = c.text.wrap(lr[i], labelW);
                values[i] = c.text.wrap(vr[i], valueW);
                int lines = Math.max(1, Math.max(labels[i].length, values[i].length));
                hs[i] = lines * LH - TAIL + PAD_Y * 2;
                ys[i] = y;
                y += hs[i];
            }
            return new KvLaid(labels, values, ys, hs, labelW, y + 1);
        }

        @Override
        void render(GuideRender r, int x, int y, int w) {
            GuiGraphics g = r.g;
            int sepX = x + PAD_X + labelW + GAP / 2;
            g.fill(x, y, x + w, y + 1, r.fill(GuideTheme.withAlpha(GuideTheme.EDGE, 0xE0)));
            for (int i = 0; i < labels.length; i++) {
                int ry = y + 1 + rowY[i];
                if (!r.visible(ry, rowH[i])) {
                    continue;
                }
                if (i % 2 == 0) {
                    g.fill(x, ry, x + w, ry + rowH[i], r.fill(GuideTheme.withAlpha(GuideTheme.PLATE_HI, 0xC0)));
                }
                r.lines(labels[i], x + PAD_X, ry + PAD_Y, LH, false);
                r.lines(values[i], sepX + GAP / 2, ry + PAD_Y, LH, false);
            }
            g.fill(sepX, y + 1, sepX + 1, y + height - 1, r.fill(GuideTheme.withAlpha(GuideTheme.EDGE, 0x70)));
            g.fill(x, y + height - 1, x + w, y + height, r.fill(GuideTheme.withAlpha(GuideTheme.EDGE, 0xE0)));
        }
    }

    private static final class TableLaid extends Laid {
        private static final int PAD_X = 4;
        private static final int PAD_Y = 3;
        private static final int SOFT_MIN = 36;

        final int[] colX;
        final int[] colW;
        final Line[][] header;
        final int headerH;
        final Line[][][] cells;
        final int[] rowY;
        final int[] rowH;

        private TableLaid(int[] colX, int[] colW, Line[][] header, int headerH, Line[][][] cells,
                          int[] rowY, int[] rowH, int height) {
            this.colX = colX;
            this.colW = colW;
            this.header = header;
            this.headerH = headerH;
            this.cells = cells;
            this.rowY = rowY;
            this.rowH = rowH;
            this.height = height;
        }

        static TableLaid of(Block b, Ctx c) {
            int cols = b.header.size();
            int rows = b.rows.size();
            Rich[] hr = new Rich[cols];
            Rich[][] cr = new Rich[rows][cols];
            for (int j = 0; j < cols; j++) {
                hr[j] = c.view.rich(b.header.get(j), GuideTheme.TABLE_HEAD, false);
            }
            for (int i = 0; i < rows; i++) {
                for (int j = 0; j < cols; j++) {
                    cr[i][j] = c.view.rich(b.rows.get(i).get(j), GuideTheme.BODY, false);
                }
            }
            int[] colW = columnWidths(b, c, hr, cr, cols, rows);
            int[] colX = new int[cols];
            int acc = 0;
            for (int j = 0; j < cols; j++) {
                colX[j] = acc;
                acc += colW[j];
            }
            Line[][] header = new Line[cols][];
            int headerLines = 1;
            for (int j = 0; j < cols; j++) {
                header[j] = c.text.wrap(hr[j], Math.max(8, colW[j] - PAD_X * 2));
                headerLines = Math.max(headerLines, header[j].length);
            }
            int headerH = headerLines * LH - TAIL + PAD_Y * 2 + 1;
            Line[][][] cells = new Line[rows][cols][];
            int[] rowY = new int[rows];
            int[] rowH = new int[rows];
            int y = headerH;
            for (int i = 0; i < rows; i++) {
                int lines = 1;
                for (int j = 0; j < cols; j++) {
                    cells[i][j] = c.text.wrap(cr[i][j], Math.max(8, colW[j] - PAD_X * 2));
                    lines = Math.max(lines, cells[i][j].length);
                }
                rowY[i] = y;
                rowH[i] = lines * LH - TAIL + PAD_Y * 2;
                y += rowH[i];
            }
            return new TableLaid(colX, colW, header, headerH, cells, rowY, rowH, y + 1);
        }

        // 给了 widths 也先保底：权重按阅读栏最宽时定，窄屏上权重 1 的「顺序」列只剩 16px，两个字会拆成两行
        // 中文逐字可断，严格的最小宽度只有一个字，按它分列时「顺序」这种两字表头在窄屏上会竖着拆成两行
        // 所以短内容整格不折，长内容最多压到 SOFT_MIN 或它最长的英文单词
        private static int softMin(Ctx c, Rich r) {
            return Math.min(c.text.naturalWidth(r), Math.max(c.text.minWidth(r), SOFT_MIN));
        }

        private static int[] columnWidths(Block b, Ctx c, Rich[] hr, Rich[][] cr, int cols, int rows) {
            int total = c.width;
            int[] min = new int[cols];
            int[] max = new int[cols];
            for (int j = 0; j < cols; j++) {
                min[j] = softMin(c, hr[j]);
                max[j] = c.text.naturalWidth(hr[j]);
                for (int i = 0; i < rows; i++) {
                    min[j] = Math.max(min[j], softMin(c, cr[i][j]));
                    max[j] = Math.max(max[j], c.text.naturalWidth(cr[i][j]));
                }
                min[j] = Math.min(min[j], total / 2) + PAD_X * 2 + 1;
                max[j] = Math.max(min[j], max[j] + PAD_X * 2 + 1);
            }
            long sumMin = 0;
            long sumMax = 0;
            for (int j = 0; j < cols; j++) {
                sumMin += min[j];
                sumMax += max[j];
            }
            double[] w = new double[cols];
            if (sumMin >= total) {
                // 连最小宽度都放不下：只能按最小宽度等比压缩，长词会被劈开
                for (int j = 0; j < cols; j++) {
                    w[j] = min[j] * (double) total / sumMin;
                }
            } else if (b.widths != null) {
                boolean[] fixed = new boolean[cols];
                double remaining = total;
                double pool = 0;
                for (float f : b.widths) {
                    pool += f;
                }
                boolean changed = true;
                while (changed && pool > 0) {
                    changed = false;
                    for (int j = 0; j < cols; j++) {
                        if (!fixed[j]) {
                            w[j] = remaining * b.widths[j] / pool;
                        }
                    }
                    for (int j = 0; j < cols; j++) {
                        if (!fixed[j] && w[j] < min[j]) {
                            fixed[j] = true;
                            w[j] = min[j];
                            remaining -= min[j];
                            pool -= b.widths[j];
                            changed = true;
                        }
                    }
                }
            } else if (sumMax <= total) {
                for (int j = 0; j < cols; j++) {
                    w[j] = max[j] * (double) total / sumMax;
                }
            } else {
                double extra = total - sumMin;
                double flex = sumMax - sumMin;
                for (int j = 0; j < cols; j++) {
                    w[j] = min[j] + extra * (max[j] - min[j]) / flex;
                }
            }
            int[] out = new int[cols];
            int used = 0;
            for (int j = 0; j < cols; j++) {
                out[j] = j == cols - 1 ? total - used : (int) Math.round(w[j]);
                used += out[j];
            }
            return out;
        }

        @Override
        void render(GuideRender r, int x, int y, int w) {
            GuiGraphics g = r.g;
            int edge = r.fill(GuideTheme.withAlpha(GuideTheme.EDGE, 0xE0));
            int grid = r.fill(GuideTheme.withAlpha(GuideTheme.EDGE, 0x60));
            if (r.visible(y, headerH)) {
                g.fill(x, y, x + w, y + headerH, r.fill(GuideTheme.PLATE_HI));
                for (int j = 0; j < header.length; j++) {
                    r.lines(header[j], x + colX[j] + PAD_X, y + PAD_Y, LH, false);
                }
                g.fill(x, y + headerH - 1, x + w, y + headerH, r.fill(GuideTheme.withAlpha(GuideTheme.GLOW, 0x90)));
            }
            for (int i = 0; i < cells.length; i++) {
                int ry = y + rowY[i];
                if (!r.visible(ry, rowH[i])) {
                    continue;
                }
                if (i % 2 == 1) {
                    g.fill(x, ry, x + w, ry + rowH[i], r.fill(GuideTheme.withAlpha(GuideTheme.PLATE_HI, 0x90)));
                }
                for (int j = 0; j < cells[i].length; j++) {
                    r.lines(cells[i][j], x + colX[j] + PAD_X, ry + PAD_Y, LH, false);
                }
                if (i < cells.length - 1) {
                    g.fill(x, ry + rowH[i] - 1, x + w, ry + rowH[i], grid);
                }
            }
            for (int j = 1; j < colX.length; j++) {
                g.fill(x + colX[j], y, x + colX[j] + 1, y + height - 1, grid);
            }
            CodexTheme.border(g, x, y, w, height, edge);
        }
    }

    // 底不叠提示色：大块彩色底读久了累，冷色叠在灰紫上也发脏；颜色只放在细条和标题上
    private static final class TipLaid extends Laid {
        private static final int PAD_L = 9;
        private static final int PAD_R = 7;
        private static final int PAD_Y = 5;

        final int color;
        final Line[] title;
        final Line[] text;
        final int textY;

        private TipLaid(int color, Line[] title, Line[] text) {
            this.color = color;
            this.title = title;
            this.text = text;
            this.textY = PAD_Y + (title.length > 0 ? title.length * LH + 2 : 0);
            this.height = textY + Math.max(1, text.length) * LH - TAIL + PAD_Y;
        }

        static TipLaid of(Block b, Ctx c) {
            int color = b.style.color();
            int w = c.width - PAD_L - PAD_R;
            String t = b.title;
            if ((t == null || t.isEmpty()) && b.style == GuideContent.TipStyle.LORE) {
                // 小知识框不写标题时给一个固定标题，玩家一眼就知道这段是原作背景、可以跳过
                t = net.minecraft.client.resources.language.I18n.get("guide.essentialcraft5.ui.tip_lore");
            }
            Line[] title = t == null || t.isEmpty() ? new Line[0] : c.wrap(t, color, false, w);
            return new TipLaid(color, title, c.wrap(b.text, GuideTheme.BODY, false, w));
        }

        @Override
        void render(GuideRender r, int x, int y, int w) {
            GuiGraphics g = r.g;
            g.fill(x, y, x + w, y + height, r.fill(GuideTheme.TIP_BG));
            g.fill(x, y, x + 2, y + height, r.fill(color));
            // 右上角一枚同色小切角：不透明的提示色（往亮白提一点），半透明叠在底上会混出灰褐、灰青这种脏色
            int corner = r.fill(GuideTheme.lerpColor(color, GuideTheme.PEARL, 0.2f));
            for (int i = 0; i < 5; i++) {
                g.fill(x + w - 5 + i, y + i, x + w, y + i + 1, corner);
            }
            r.lines(title, x + PAD_L, y + PAD_Y, LH, true);
            r.lines(text, x + PAD_L, y + textY, LH, false);
        }
    }

    // 入门指南是按顺序写的教程，读完一篇该去哪要一眼可见；下一篇按全书顺序接，一路点下去能读完整本书
    // 标题本身是普通链接，悬停、跳转、历史记录都走现成的链接逻辑
    private static final class PagerLaid extends Laid {
        private static final int GAP = 8;
        private static final int PAD = 6;
        private static final int ICON = 16;

        @Nullable
        final Card prev;
        @Nullable
        final Card next;

        private static final class Card {
            final ItemStack icon;
            final String label;
            /** label 的字宽：前进卡要右对齐，排版时量好，渲染路径不测宽 */
            final int labelW;
            final Line title;
            @Nullable
            final GuideMarkup.Link link;

            Card(ItemStack icon, String label, int labelW, Line title) {
                this.icon = icon;
                this.label = label;
                this.labelW = labelW;
                this.title = title;
                GuideMarkup.Link l = null;
                for (GuideTextLayout.Piece p : title.pieces) {
                    if (p.link != null) {
                        l = p.link;
                        break;
                    }
                }
                this.link = l;
            }
        }

        PagerLaid(@Nullable GuideView.EntryView prev, @Nullable GuideView.EntryView next, GuideView.EntryView here, Ctx c) {
            int textW = textW((c.width - GAP) / 2);
            this.prev = prev == null ? null : card(prev, here, false, textW, c);
            this.next = next == null ? null : card(next, here, true, textW, c);
            this.height = PAD * 2 + LH * 2 - TAIL;
        }

        // 排版截断和绘制对齐必须用同一个值：差几像素，截好的最长标题就会越过内边距贴到卡边上
        private static int textW(int cardW) {
            return cardW - PAD * 2 - ICON - 8;
        }

        private static Card card(GuideView.EntryView target, GuideView.EntryView here, boolean forward, int textW, Ctx c) {
            String label;
            if (target.cat != here.cat) {
                label = net.minecraft.client.resources.language.I18n.get(forward ? "guide.essentialcraft5.ui.pager.next_chapter" : "guide.essentialcraft5.ui.pager.prev_chapter", target.cat.title());
            } else {
                label = net.minecraft.client.resources.language.I18n.get(forward ? "guide.essentialcraft5.ui.pager.next" : "guide.essentialcraft5.ui.pager.prev");
            }
            label = GuideTheme.ellipsize(c.text.font(), label, textW);
            String title = GuideTheme.ellipsize(c.text.font(), target.title(), textW);
            String markup = "[[" + target.key + "|" + escape(title) + "]]";
            Line[] lines = c.text.wrap(c.view.rich(markup, GuideTheme.PEARL, false), textW + 40);
            return new Card(target.icon(), label, c.text.font().width(label), lines.length > 0 ? lines[0] : new Line(Line.NONE, 0));
        }

        private static String escape(String s) {
            StringBuilder sb = new StringBuilder(s.length() + 4);
            for (int i = 0; i < s.length(); i++) {
                char ch = s.charAt(i);
                if (ch == '{' || ch == '[' || ch == '<' || ch == '\\') {
                    sb.append('\\');
                }
                sb.append(ch);
            }
            return sb.toString();
        }

        @Override
        void render(GuideRender r, int x, int y, int w) {
            int cardW = (w - GAP) / 2;
            if (prev != null) {
                card(r, prev, x, y, cardW, false);
            }
            if (next != null) {
                card(r, next, x + w - cardW, y, cardW, true);
            }
        }

        private void card(GuideRender r, Card cd, int x, int y, int w, boolean forward) {
            GuiGraphics g = r.g;
            boolean over = cd.link != null && r.over(x, y, w, height);
            if (over) {
                r.nextHoverLink = cd.link;
            }
            boolean hot = cd.link != null && cd.link == r.hoverLink;
            g.fill(x, y, x + w, y + height, r.fill(hot ? (r.mouseDown ? GuideTheme.TILE_BG_PRESS : GuideTheme.TILE_BG_HOVER) : GuideTheme.TILE_BG));
            GuideTheme.glassSheen(g, x, y, w, 1, r.alpha);
            CodexTheme.border(g, x, y, w, height, r.fill(hot ? GuideTheme.FOCUS : GuideTheme.withAlpha(GuideTheme.EDGE, 0xE0)));
            int ex = forward ? x + w - 2 : x;
            g.fill(ex, y, ex + 2, y + height, r.fill(hot ? GuideTheme.FOCUS : GuideTheme.GLOW));
            int iconX = forward ? x + w - PAD - ICON - 2 : x + PAD + 2;
            if (r.solidReady()) {
                g.renderItem(cd.icon, iconX, y + (height - ICON) / 2);
            }
            int tx = forward ? x + PAD : x + PAD + 2 + ICON + 6;
            int textW = textW(w);
            if (forward) {
                g.drawString(r.font, cd.label, tx + textW - cd.labelW, y + PAD, r.text(GuideTheme.MIST), false);
                r.line(cd.title, tx + textW - cd.title.width, y + PAD + LH, false);
            } else {
                g.drawString(r.font, cd.label, tx, y + PAD, r.text(GuideTheme.MIST), false);
                r.line(cd.title, tx, y + PAD + LH, false);
            }
        }
    }

    private static final class QuoteLaid extends Laid {
        private static final int INDENT = 12;
        private static final int PAD = 3;
        final Line[] lines;
        @Nullable
        final Line[] by;

        private QuoteLaid(Line[] lines, @Nullable Line[] by) {
            this.lines = lines;
            this.by = by;
            int h = lines.length * LH - TAIL;
            if (by != null && by.length > 0) {
                h += 3 + by.length * LH - TAIL;
            }
            this.height = Math.max(LH - TAIL, h) + PAD * 2;
        }

        static QuoteLaid of(Block b, Ctx c) {
            Line[] lines = c.wrap(b.text, GuideTheme.TIP_LORE, false, c.width - INDENT);
            Line[] by = b.caption == null || b.caption.isBlank() ? null
                    : c.wrap("—— " + b.caption, GuideTheme.TEXT_DIM, false, c.width - INDENT);
            return new QuoteLaid(lines, by);
        }

        @Override
        void render(GuideRender r, int x, int y, int w) {
            r.g.fill(x + 3, y, x + 4, y + height, r.fill(GuideTheme.withAlpha(GuideTheme.TIP_LORE, 0x90)));
            int ly = r.lines(lines, x + INDENT, y + PAD, LH, false);
            if (by != null) {
                ly += 3 - TAIL;
                for (Line l : by) {
                    if (r.visible(ly, LH)) {
                        r.line(l, x + w - l.width, ly, false);
                    }
                    ly += LH;
                }
            }
        }
    }

    private static final class FormulaLaid extends Laid {
        final Line[] lines;

        FormulaLaid(Line[] lines) {
            this.lines = lines;
            this.height = Math.max(1, lines.length) * LH - TAIL + 14;
        }

        @Override
        void render(GuideRender r, int x, int y, int w) {
            GuiGraphics g = r.g;
            g.fill(x, y, x + w, y + height, r.fill(GuideTheme.PLATE_DEEP));
            CodexTheme.border(g, x, y, w, height, r.fill(GuideTheme.withAlpha(GuideTheme.EDGE, 0xA0)));
            CodexTheme.brackets(g, x, y, w, height, 5, r.fill(GuideTheme.GLOW));
            r.linesCentered(lines, x, w, y + 7, LH, false);
        }
    }

    private static final class ItemsLaid extends Laid {
        private static final int SLOT = 18;
        private static final int ROW_H = 22;

        final ItemStack[] stacks;
        final String[] names;
        final int[] cx;
        final int[] cy;
        final int[] cw;
        final Line[] caption;
        final int captionY;

        private ItemsLaid(ItemStack[] stacks, String[] names, int[] cx, int[] cy, int[] cw, Line[] caption, int captionY, int height) {
            this.stacks = stacks;
            this.names = names;
            this.cx = cx;
            this.cy = cy;
            this.cw = cw;
            this.caption = caption;
            this.captionY = captionY;
            this.height = height;
        }

        @Nullable
        static ItemsLaid of(Block b, Ctx c) {
            List<ItemStack> list = new ArrayList<>();
            for (String id : b.items) {
                ItemStack s = GuideStacks.display(GuideView.stack(id));
                if (!s.isEmpty()) {
                    list.add(s);
                }
            }
            if (list.isEmpty()) {
                return null;
            }
            int n = list.size();
            ItemStack[] stacks = list.toArray(new ItemStack[0]);
            String[] names = new String[n];
            int[] xs = new int[n];
            int[] ys = new int[n];
            int[] ws = new int[n];
            int x = 0;
            int y = 0;
            int perRow = b.perRow > 0 ? Math.min(b.perRow, n) : 0;
            int colW = perRow > 0 ? c.width / perRow : 0;
            for (int i = 0; i < n; i++) {
                int nameRoom = perRow > 0 ? colW - SLOT - 5 - 6 : c.width - SLOT - 6;
                String name = GuideTheme.ellipsize(c.text.font(), stacks[i].getHoverName().getString(), Math.max(8, nameRoom));
                int w = perRow > 0 ? colW : SLOT + 5 + c.text.font().width(name) + 10;
                if (perRow > 0 ? i > 0 && i % perRow == 0 : x > 0 && x + w > c.width) {
                    x = 0;
                    y += ROW_H;
                }
                names[i] = name;
                xs[i] = x;
                ys[i] = y;
                ws[i] = Math.min(w, c.width);
                x += w;
            }
            int gridH = y + SLOT;
            Line[] caption = b.caption == null ? new Line[0] : c.wrap(b.caption, GuideTheme.MIST, false, c.width);
            int captionY = gridH + 4;
            int height = caption.length > 0 ? captionY + caption.length * LH - TAIL : gridH;
            return new ItemsLaid(stacks, names, xs, ys, ws, caption, captionY, height);
        }

        @Override
        void render(GuideRender r, int x, int y, int w) {
            GuiGraphics g = r.g;
            for (int i = 0; i < stacks.length; i++) {
                int sx = x + cx[i];
                int sy = y + cy[i];
                if (!r.visible(sy, SLOT)) {
                    continue;
                }
                boolean over = r.over(sx, sy, cw[i] - 6, SLOT);
                GuideTheme.slot(g, sx, sy, over ? 1f : 0f, r.alpha);
                if (r.solidReady()) {
                    g.renderItem(stacks[i], sx + 1, sy + 1);
                }
                g.drawString(r.font, names[i], sx + SLOT + 5, sy + 5, r.text(over ? GuideTheme.PEARL : GuideTheme.BODY), false);
                if (over) {
                    r.hoverStack = stacks[i];
                }
            }
            r.lines(caption, x, y + captionY, LH, false);
        }
    }

    private static final class EntityLaid extends Laid {
        final String id;
        @Nullable
        final String nbt;
        final float zoom;
        final int boxH;
        final String name;
        final int nameW;
        final int qW;

        EntityLaid(String id, @Nullable String nbt, @Nullable String nameKey, float zoom, int boxH, Ctx c) {
            this.id = id;
            this.nbt = nbt;
            this.zoom = zoom;
            this.boxH = boxH;
            this.height = boxH + 14;
            // 名字在排版时取好、量好：渲染路径上不查注册表、不测宽。nbt 摆的变体换了名字的（风暴术士），内容里写 name 键
            this.name = GuideTheme.ellipsize(c.text.font(), GuideMedia.entityName(id, nameKey), c.width);
            this.nameW = c.text.font().width(name);
            this.qW = c.text.font().width("?");
        }

        @Override
        void render(GuideRender r, int x, int y, int w) {
            GuiGraphics g = r.g;
            int bw = Math.min(w, Math.max(120, boxH * 2));
            int bx = x + (w - bw) / 2;
            CodexTheme.chamferFill(g, bx, y, bw, boxH, 6, r.fill(GuideTheme.PLATE_DEEP));
            CodexTheme.chamferOutline(g, bx, y, bw, boxH, 6, r.fill(GuideTheme.withAlpha(GuideTheme.EDGE, 0xFF)));
            int floorY = y + boxH - 7;
            GuideTheme.hairline(g, bx + 10, floorY, bw - 20, r.fill(GuideTheme.withAlpha(GuideTheme.GLOW, 0x90)));

            boolean inView = r.visible(y, boxH);
            LivingEntity entity = inView ? r.media.entity(id, nbt) : null;
            if (entity == null) {
                if (inView) {
                    g.drawString(r.font, "?", bx + (bw - qW) / 2, y + boxH / 2 - 4, r.text(GuideTheme.FAINT), false);
                }
            } else if (r.solidReady()) {
                int cx = bx + bw / 2;
                int bottom = floorY;
                float size = Math.max(0.3f, Math.max(entity.getBbHeight(), entity.getBbWidth() * 0.9f));
                int scale = Math.max(4, (int) ((boxH - 16) / size * zoom));
                float eye = entity.getEyeHeight() * scale;
                float lookX;
                float lookY;
                // 只有鼠标在这一栏阅读区里才跟着转：在左边目录栏点条目时，预览不该在余光里跟着扭身、仰头
                if (r.over(x, r.clipTop, w, r.clipBottom - r.clipTop)) {
                    lookX = cx - r.mouseX;
                    lookY = bottom - eye - r.mouseY;
                } else {
                    // 鼠标不在阅读区时停在固定角度、不自己环顾：读旁边的字时余光里会一直有东西在动
                    lookX = 24f;
                    lookY = -10f;
                }
                PoseStack.Pose top = g.pose().last();
                try {
                    renderFollowing(g, cx, bottom, scale, lookX, lookY, entity);
                } catch (Throwable t) {
                    // 渲染半途抛出会留下没弹掉的矩阵，帧末 PoseStack 自检会直接崩游戏 —— 先把栈恢复。
                    // clear() 为真表示只剩根矩阵：万一栈已经被多弹过、找不回 top，也不能弹空（弹空会再抛一次）
                    while (!g.pose().clear() && g.pose().last() != top) {
                        g.pose().popPose();
                    }
                    // 原版这个方法中途会关掉实体阴影、换成实体光照，正常走完才会还原；半途抛出时自己还原，
                    // 否则之后世界里的实体都没有影子、界面物品的光照也不对
                    Minecraft.getInstance().getEntityRenderDispatcher().setRenderShadow(true);
                    Lighting.setupFor3DItems();
                    r.media.markEntityFailed(id, nbt, t);
                }
            }
            g.drawString(r.font, name, x + (w - nameW) / 2, y + boxH + 3, r.text(GuideTheme.MIST), false);
        }
    }

    // 照抄 1.20.1 的 renderEntityInInventoryFollowsMouse：新版那个方法改成按框居中再裁切，对不上这里按地面摆的位置
    private static void renderFollowing(GuiGraphics g, int x, int y, int scale, float lookX, float lookY, LivingEntity entity) {
        float yaw = (float) Math.atan(lookX / 40F);
        float pitch = (float) Math.atan(lookY / 40F);
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf camera = new Quaternionf().rotateX(pitch * 20F * ((float) Math.PI / 180F));
        pose.mul(camera);
        float bodyRot = entity.yBodyRot;
        float yRot = entity.getYRot();
        float xRot = entity.getXRot();
        float headRotO = entity.yHeadRotO;
        float headRot = entity.yHeadRot;
        entity.yBodyRot = 180F + yaw * 20F;
        entity.setYRot(180F + yaw * 40F);
        entity.setXRot(-pitch * 20F);
        entity.yHeadRot = entity.getYRot();
        entity.yHeadRotO = entity.getYRot();
        try {
            InventoryScreen.renderEntityInInventory(g, x, y, scale / entity.getScale(), new Vector3f(), pose, camera, entity);
        } finally {
            entity.yBodyRot = bodyRot;
            entity.setYRot(yRot);
            entity.setXRot(xRot);
            entity.yHeadRotO = headRotO;
            entity.yHeadRot = headRot;
        }
    }

    private static final class Divider extends Laid {
        Divider() {
            this.height = 7;
        }

        @Override
        void render(GuideRender r, int x, int y, int w) {
            GuiGraphics g = r.g;
            int cy = y + 3;
            int half = w / 2;
            GuideTheme.hairline(g, x, cy, w, r.fill(GuideTheme.withAlpha(GuideTheme.EDGE, 0xFF)));
            CodexTheme.gem(g, x + half, cy, r.alpha);
        }
    }
}
