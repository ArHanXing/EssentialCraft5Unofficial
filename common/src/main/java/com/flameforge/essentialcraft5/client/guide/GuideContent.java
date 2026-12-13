package com.flameforge.essentialcraft5.client.guide;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.function.Predicate;

// 只存 JSON 原文、不做解析：同一份内容要在不同的配置快照下渲染出不同的数值，服务端热重载配置后书要跟着变，
// 所以解析放在界面那一层按快照版本做
@OnlyIn(Dist.CLIENT)
public final class GuideContent {

    private GuideContent() {}

    public enum BlockType {
        H, P, LIST, STEPS, KV, TABLE, TIP, FORMULA, ITEMS, RECIPE, ENTITY, DIVIDER,
        STRUCTURE,
        RITUAL,
        IMAGE,
        QUOTE;

        @Nullable
        public static BlockType of(@Nullable String name) {
            if (name == null) {
                return null;
            }
            return switch (name) {
                case "h" -> H;
                case "p" -> P;
                case "list" -> LIST;
                case "steps" -> STEPS;
                case "kv" -> KV;
                case "table" -> TABLE;
                case "tip" -> TIP;
                case "formula" -> FORMULA;
                case "items" -> ITEMS;
                case "recipe" -> RECIPE;
                case "entity" -> ENTITY;
                case "divider" -> DIVIDER;
                case "structure" -> STRUCTURE;
                case "ritual" -> RITUAL;
                case "image" -> IMAGE;
                case "quote" -> QUOTE;
                default -> null;
            };
        }
    }

    public enum TipStyle {
        INFO, WARN, GOOD, BAD,
        // 讲原作里的来历，不承载玩法信息，没玩过原作的玩家可以跳过
        LORE;

        @Nonnull
        public static TipStyle of(@Nullable String name) {
            if ("warn".equals(name)) {
                return WARN;
            }
            if ("good".equals(name)) {
                return GOOD;
            }
            if ("bad".equals(name)) {
                return BAD;
            }
            if ("lore".equals(name)) {
                return LORE;
            }
            return INFO;
        }

        public int color() {
            return switch (this) {
                case INFO -> GuideTheme.TIP_INFO;
                case WARN -> GuideTheme.TIP_WARN;
                case GOOD -> GuideTheme.TIP_GOOD;
                case BAD -> GuideTheme.TIP_BAD;
                case LORE -> GuideTheme.TIP_LORE;
            };
        }
    }

    public static final class Book {
        public final List<Category> categories;
        public final Map<String, Category> byId;
        public final String language;

        public Book(@Nonnull List<Category> categories, @Nonnull String language) {
            this.categories = List.copyOf(categories);
            Map<String, Category> map = new LinkedHashMap<>();
            for (Category c : this.categories) {
                map.put(c.id, c);
            }
            this.byId = Collections.unmodifiableMap(map);
            this.language = language;
        }

        public static Book empty(String language) {
            return new Book(List.of(), language);
        }
    }

    public enum Group {
        START, MAIN, SIDE;

        // 不认识或没写时归到支线：排在末尾，不会冒充主线的章号
        @Nonnull
        public static Group of(@Nullable String name) {
            if ("start".equals(name)) {
                return START;
            }
            if ("main".equals(name)) {
                return MAIN;
            }
            return SIDE;
        }
    }

    public static final class Category {
        public final String id;
        public final int order;
        public final Group group;
        public final String title;
        public final String subtitle;
        @Nullable
        public final String icon;
        @Nullable
        public final ResourceLocation advancement;
        @Nullable
        public final String lockedHint;
        public final boolean draft;
        public final List<String> cond;
        public final List<Entry> entries;

        public Category(String id, int order, Group group, String title, String subtitle, @Nullable String icon,
                        @Nullable ResourceLocation advancement, @Nullable String lockedHint, boolean draft, List<String> cond,
                        List<Entry> entries) {
            this.id = id;
            this.order = order;
            this.group = group;
            this.title = title;
            this.subtitle = subtitle;
            this.icon = icon;
            this.advancement = advancement;
            this.lockedHint = lockedHint;
            this.draft = draft;
            this.cond = List.copyOf(cond);
            this.entries = List.copyOf(entries);
        }
    }

    public static final class Entry {
        public final String id;
        public final String title;
        @Nullable
        public final String icon;
        public final String summary;
        public final List<String> cond;
        public final List<Block> blocks;
        @Nullable
        public final ResourceLocation complete;
        // 可以按条件可选，是不是可选要按当前配置求值（GuideView.EntryView#optional），这里只存规则
        public final GuideSteps.OptionalRule optional;
        @Nullable
        public final ResourceLocation advancement;
        // 隐藏进度没有 display，默认只能说「完成某个进度」，玩家不知道去哪做，所以给它们写一句去哪找
        @Nullable
        public final String lockedHint;
        public final EntryItems items;

        public Entry(String id, String title, @Nullable String icon, String summary, List<String> cond, List<Block> blocks,
                     @Nullable ResourceLocation complete, GuideSteps.OptionalRule optional, @Nullable ResourceLocation advancement,
                     @Nullable String lockedHint, EntryItems items) {
            this.id = id;
            this.title = title;
            this.icon = icon;
            this.summary = summary;
            this.cond = List.copyOf(cond);
            this.blocks = List.copyOf(blocks);
            this.complete = complete;
            this.optional = optional;
            this.advancement = advancement;
            this.lockedHint = lockedHint;
            this.items = items;
        }

        // 是不是必做的一步跟配置有关，看 GuideView.EntryView#requiredStep
        public boolean isStep() {
            return complete != null;
        }
    }

    // 一个类装全部块类型：块只是数据，真正按类型分派的是 GuideBlocks 的排版，在那边 switch 一次比维护十二个几乎空的子类清楚
    public static final class Block {
        public final BlockType type;
        public final List<String> cond;
        public final String text;
        @Nullable
        public final String title;
        public final TipStyle style;
        public final List<String> items;
        public final List<List<String>> itemConds;
        public final boolean ordered;
        public final List<List<String>> rows;
        public final List<List<String>> rowConds;
        public final List<String> header;
        @Nullable
        public final float[] widths;
        @Nullable
        public final String caption;
        public final int perRow;
        @Nullable
        public final Object figure;
        @Nullable
        public final String entity;
        public final int height;
        @Nullable
        public final String entityNbt;
        public final float entityScale;
        // nbt 摆出来的变体自己换了名字时写，不然框下还是类型名，和页面标题对不上
        @Nullable
        public final String entityName;

        private Block(Builder b) {
            this.type = b.type;
            this.cond = List.copyOf(b.cond);
            this.text = b.text == null ? "" : b.text;
            this.title = b.title;
            this.style = b.style;
            this.items = List.copyOf(b.items);
            this.itemConds = pad(b.itemConds, this.items.size());
            this.ordered = b.ordered;
            this.rows = b.rows.stream().map(List::copyOf).toList();
            this.rowConds = pad(b.rowConds, this.rows.size());
            this.header = List.copyOf(b.header);
            this.widths = b.widths;
            this.caption = b.caption;
            this.perRow = b.perRow;
            this.figure = b.figure;
            this.entity = b.entity;
            this.height = b.height;
            this.entityNbt = b.entityNbt;
            this.entityScale = b.entityScale;
            this.entityName = b.entityName;
        }

        private static List<List<String>> pad(List<List<String>> conds, int size) {
            List<List<String>> out = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                out.add(i < conds.size() && conds.get(i) != null ? List.copyOf(conds.get(i)) : List.of());
            }
            return List.copyOf(out);
        }

        public Block visible(Predicate<List<String>> test) {
            boolean any = false;
            for (List<String> c : itemConds) {
                any |= !c.isEmpty();
            }
            for (List<String> c : rowConds) {
                any |= !c.isEmpty();
            }
            if (!any) {
                return this;
            }
            Builder b = toBuilder();
            List<String> its = new ArrayList<>();
            for (int i = 0; i < items.size(); i++) {
                if (itemConds.get(i).isEmpty() || test.test(itemConds.get(i))) {
                    its.add(items.get(i));
                }
            }
            List<List<String>> rs = new ArrayList<>();
            for (int i = 0; i < rows.size(); i++) {
                if (rowConds.get(i).isEmpty() || test.test(rowConds.get(i))) {
                    rs.add(rows.get(i));
                }
            }
            b.items = its;
            b.itemConds = List.of();
            b.rows = rs;
            b.rowConds = List.of();
            return b.build();
        }

        public boolean isHollow() {
            return switch (type) {
                case LIST, STEPS, ITEMS -> items.isEmpty();
                case KV, TABLE -> rows.isEmpty();
                default -> false;
            };
        }

        private Builder toBuilder() {
            Builder b = new Builder(type);
            b.cond = cond;
            b.text = text;
            b.title = title;
            b.style = style;
            b.items = items;
            b.itemConds = itemConds;
            b.ordered = ordered;
            b.rows = rows;
            b.rowConds = rowConds;
            b.header = header;
            b.widths = widths;
            b.caption = caption;
            b.perRow = perRow;
            b.figure = figure;
            b.entity = entity;
            b.height = height;
            b.entityNbt = entityNbt;
            b.entityScale = entityScale;
            b.entityName = entityName;
            return b;
        }

        public static final class Builder {
            public BlockType type;
            public List<String> cond = List.of();
            public String text;
            public String title;
            public TipStyle style = TipStyle.INFO;
            public List<String> items = List.of();
            public List<List<String>> itemConds = List.of();
            public boolean ordered;
            public List<List<String>> rows = List.of();
            public List<List<String>> rowConds = List.of();
            public List<String> header = List.of();
            public float[] widths;
            public String caption;
            public int perRow;
            public Object figure;
            public String entity;
            public int height = 64;
            public String entityNbt;
            public float entityScale = 1F;
            public String entityName;

            public Builder(BlockType type) {
                this.type = type;
            }

            public Block build() {
                return new Block(this);
            }
        }
    }
}
