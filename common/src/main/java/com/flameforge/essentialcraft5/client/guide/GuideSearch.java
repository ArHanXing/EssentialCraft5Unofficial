package com.flameforge.essentialcraft5.client.guide;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import com.flameforge.essentialcraft5.client.guide.GuideContent.Block;
import com.flameforge.essentialcraft5.client.guide.GuideView.EntryView;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

// 每个词都要出现才算命中；排序照旧手册：标题 > 物品名 > 摘要 > 只在正文，同档按书中顺序，讲灵魂石的那篇要排在顺带提一句的前面。
// 索引只在第一次搜索时建；新查询以旧查询开头时只在上次结果里筛，不含「暴」的篇一定不含「暴击」。正文按当前配置快照解析，被条件藏掉的块不进索引。
@OnlyIn(Dist.CLIENT)
final class GuideSearch {

    private static final class Doc {
        final EntryView entry;
        final String title;
        final String items;
        final String summary;
        final String body;
        final String bodyRaw;

        Doc(EntryView entry, String title, String items, String summary, String bodyRaw) {
            this.entry = entry;
            this.title = title.toLowerCase(Locale.ROOT);
            this.items = items.toLowerCase(Locale.ROOT);
            this.summary = summary.toLowerCase(Locale.ROOT);
            this.bodyRaw = bodyRaw;
            this.body = bodyRaw.toLowerCase(Locale.ROOT);
        }
    }

    static final class Hit {
        final EntryView entry;
        // 0 标题、1 物品名、2 摘要、3 只在正文
        final int rank;
        final String snippet;
        private final Doc doc;

        Hit(Doc doc, int rank, String snippet) {
            this.doc = doc;
            this.entry = doc.entry;
            this.rank = rank;
            this.snippet = snippet;
        }
    }

    /** 全角空格（U+3000）。用强转写而不写 Unicode 转义：转义在编辑工具链里会被提前解成字符，看不出是哪个空格 */
    private static final char FULLWIDTH_SPACE = (char) 0x3000;

    private final GuideView view;
    private final GuideMedia media;
    private List<Doc> docs;
    private String lastQuery = "";
    private List<Hit> lastHits = List.of();

    GuideSearch(GuideView view, GuideMedia media) {
        this.view = view;
        this.media = media;
    }

    // 中文输入法全角状态下按空格打出来的是 U+3000，trim() 去不掉，正则的空白类默认也不认，「暴击　元素」会被当成一个词，一条都搜不到。
    // 界面判断查询是否为空也必须走这里，两边才一致。
    static String normalize(String query) {
        return query.replace(FULLWIDTH_SPACE, ' ').trim();
    }

    @Nonnull
    List<Hit> search(String query) {
        String q = normalize(query).toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            lastQuery = "";
            lastHits = List.of();
            return lastHits;
        }
        if (q.equals(lastQuery)) {
            return lastHits;
        }
        String[] terms = q.split("\\s+");
        List<Doc> source;
        if (!lastQuery.isEmpty() && q.startsWith(lastQuery)) {
            source = new ArrayList<>(lastHits.size());
            for (Hit h : lastHits) {
                source.add(h.doc);
            }
        } else {
            source = docs();
        }
        List<Hit> hits = new ArrayList<>();
        for (Doc d : source) {
            Hit h = match(d, terms);
            if (h != null) {
                hits.add(h);
            }
        }
        hits.sort(Comparator.comparingInt((Hit h) -> h.rank).thenComparingInt(h -> h.entry.globalIndex));
        lastQuery = q;
        lastHits = hits;
        return hits;
    }

    private static Hit match(Doc d, String[] terms) {
        boolean allTitle = true;
        boolean allItems = true;
        boolean allHead = true;
        for (String t : terms) {
            boolean inTitle = d.title.contains(t);
            boolean inItems = d.items.contains(t);
            boolean inSummary = d.summary.contains(t);
            if (!inTitle && !inItems && !inSummary && !d.body.contains(t)) {
                return null;
            }
            allTitle &= inTitle;
            allItems &= inTitle || inItems;
            allHead &= inTitle || inItems || inSummary;
        }
        int rank = allTitle ? 0 : allItems ? 1 : allHead ? 2 : 3;
        return new Hit(d, rank, rank == 3 ? snippet(d, terms) : "");
    }

    private static String snippet(Doc d, String[] terms) {
        int at = -1;
        int len = 0;
        for (String t : terms) {
            int i = d.body.indexOf(t);
            if (i >= 0 && (at < 0 || i < at)) {
                at = i;
                len = t.length();
            }
        }
        if (at < 0 || d.bodyRaw.length() != d.body.length()) {
            // 转小写改变了长度（极少数字符）：下标对不上，宁可不给片段
            return "";
        }
        int from = Math.max(0, at - 6);
        int to = Math.min(d.bodyRaw.length(), at + len + 24);
        String s = d.bodyRaw.substring(from, to).trim();
        return (from > 0 ? "…" : "") + s + (to < d.bodyRaw.length() ? "…" : "");
    }

    private List<Doc> docs() {
        if (docs == null) {
            List<Doc> out = new ArrayList<>(view.entryList.size());
            for (EntryView ev : view.entryList) {
                out.add(new Doc(ev, ev.title(), itemNames(ev), ev.summary(), bodyText(ev)));
            }
            docs = out;
        }
        return docs;
    }

    // 包内可见是给 GuideIndexCheck 用的：它要核对的正是搜索真正拿去匹配的这一串
    static String itemNames(EntryView ev) {
        StringBuilder sb = new StringBuilder();
        for (ResourceLocation id : ev.items()) {
            ItemStack s = GuideView.stack(id.toString());
            if (!s.isEmpty()) {
                appendLiteral(sb, itemName(s));
            }
        }
        for (Block b : ev.blocks()) {
            if (b.figure instanceof FigureSpec.Recipes recipes) {
                for (ResourceLocation id : recipes.items()) {
                    ItemStack s = GuideView.stack(id.toString());
                    if (!s.isEmpty()) {
                        appendLiteral(sb, itemName(s));
                    }
                }
            }
        }
        return sb.toString();
    }

    private String bodyText(EntryView ev) {
        StringBuilder sb = new StringBuilder();
        // 行级条件藏掉的行 / 项、整块被藏掉的块都不进索引：搜得到却在正文里找不到，最让人困惑
        for (Block b : ev.blocks()) {
            append(sb, b.text);
            append(sb, b.title);
            if (b.type == GuideContent.BlockType.TIP && b.style == GuideContent.TipStyle.LORE
                    && (b.title == null || b.title.isEmpty())) {
                // 小知识框不写标题时界面自动补的那个标题（TipLaid），正文里看得到，就得搜得到
                appendLiteral(sb, I18n.get("guide.essentialcraft5.ui.tip_lore"));
            }
            append(sb, b.caption);
            for (String s : b.header) {
                append(sb, s);
            }
            for (List<String> row : b.rows) {
                for (String s : row) {
                    append(sb, s);
                }
            }
            switch (b.type) {
                case ITEMS -> {
                    // items 块里是物品 id，搜的是它们的名字；不存在的物品正文里直接跳过，这里也跳过（而不是拼出一个「?」）
                    for (String id : b.items) {
                        ItemStack s = GuideView.stack(id);
                        if (!s.isEmpty()) {
                            appendLiteral(sb, itemName(s));
                        }
                    }
                }
                case RECIPE -> {
                    // 配方块：画出来的每条配方的产物名（查不到配方时整块不显示，也就不进索引）
                    if (b.figure instanceof FigureSpec.Recipes spec) {
                        net.minecraft.core.RegistryAccess access = GuideRecipeViews.registryAccess();
                        for (net.minecraft.world.item.crafting.Recipe<?> recipe : media.recipes(spec)) {
                            appendLiteral(sb, itemName(RecipeFinder.result(recipe, access)));
                        }
                    }
                }
                case RITUAL, STRUCTURE -> {
                    if (b.figure instanceof FigureSpec.Structure spec) {
                        for (ResourceLocation id : new ResourceLocation[] {spec.thrown(), spec.result()}) {
                            if (id != null) {
                                ItemStack s = GuideView.stack(id.toString());
                                if (!s.isEmpty()) {
                                    appendLiteral(sb, itemName(s));
                                }
                            }
                        }
                    }
                }
                case ENTITY -> appendLiteral(sb, GuideMedia.entityName(b.entity, b.entityName));
                default -> {
                    for (String s : b.items) {
                        append(sb, s);
                    }
                }
            }
        }
        return sb.toString();
    }

    // 和正文里 getHoverName 显示的是同一个字符串；别的模组的物品取名抛异常时不收录
    private static String itemName(ItemStack s) {
        if (s.isEmpty()) {
            return "";
        }
        try {
            return s.getHoverName().getString();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private void append(StringBuilder sb, String raw) {
        if (raw == null || raw.isEmpty()) {
            return;
        }
        appendLiteral(sb, view.plain(raw));
    }

    private static void appendLiteral(StringBuilder sb, @Nullable String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        if (sb.length() > 0) {
            sb.append(' ');
        }
        sb.append(text.replace('\n', ' '));
    }
}
