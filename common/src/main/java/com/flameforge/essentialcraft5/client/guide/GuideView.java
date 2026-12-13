package com.flameforge.essentialcraft5.client.guide;

import com.flameforge.essentialcraft5.client.guide.GuideContent.Block;
import com.flameforge.essentialcraft5.client.guide.GuideContent.BlockType;
import com.flameforge.essentialcraft5.client.guide.GuideContent.Book;
import com.flameforge.essentialcraft5.client.guide.GuideContent.Category;
import com.flameforge.essentialcraft5.client.guide.GuideContent.Entry;
import com.flameforge.essentialcraft5.client.guide.GuideContent.Group;
import com.flameforge.essentialcraft5.client.guide.GuideMarkup.LinkTarget;
import com.flameforge.essentialcraft5.client.guide.GuideMarkup.Rich;
import com.flameforge.essentialcraft5.client.guide.data.GuideUnlocks;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 全局只有一份：手册关着时物品提示、潜行右键、查阅键也要查物品在哪一篇；内容、配置、语言、配方表、创造模式任何一样变了就整个重建，花不了一毫秒。
// 物品索引只收可见的条目和块，块序号是过滤掉 if 之后的编号，和阅读页用同一个 EntryView#blocks()，所以对得上。
@OnlyIn(Dist.CLIENT)
final class GuideView implements GuideMarkup.Resolver {

    // 进度完成后最多半秒书里就跟上
    private static final long PROGRESS_TTL_MS = 500L;

    @Nullable
    private static GuideView current;

    final Book book;
    final GuideValues values;
    final int revision;
    final int generation;
    final int recipes;
    final String language;
    final boolean creative;

    final List<CatView> categories;
    final Map<String, CatView> categoriesById;
    final Map<String, EntryView> entries;
    final List<EntryView> entryList;

    private final Map<String, ItemStack> icons = new HashMap<>();
    @Nullable
    private Map<Item, Target> index;
    private final Progress progress;

    record Target(String entryKey, int block) {}

    private GuideView(Book book, GuideValues values, int revision, int generation, int recipes, String language, boolean creative) {
        this.book = book;
        this.values = values;
        this.revision = revision;
        this.generation = generation;
        this.recipes = recipes;
        this.language = language;
        this.creative = creative;

        List<CatView> cats = new ArrayList<>();
        Map<String, CatView> catMap = new LinkedHashMap<>();
        Map<String, EntryView> entryMap = new LinkedHashMap<>();
        List<EntryView> all = new ArrayList<>();
        int chapter = 0;
        for (Category c : book.categories) {
            if (!values.test(c.cond)) {
                continue;
            }
            CatView cv = new CatView(this, c, cats.size());
            for (Entry e : c.entries) {
                if (!values.test(e.cond)) {
                    continue;
                }
                EntryView ev = new EntryView(this, cv, e, cv.entries.size(), all.size());
                cv.entries.add(ev);
                all.add(ev);
                entryMap.put(ev.key, ev);
            }
            if (cv.entries.isEmpty()) {
                // 条目全被条件藏掉的分类不显示空格子（点进去什么都没有）
                continue;
            }
            if (c.group == Group.MAIN) {
                cv.chapter = ++chapter;
            }
            cats.add(cv);
            catMap.put(c.id, cv);
        }
        this.categories = Collections.unmodifiableList(cats);
        this.categoriesById = Collections.unmodifiableMap(catMap);
        this.entries = Collections.unmodifiableMap(entryMap);
        this.entryList = Collections.unmodifiableList(all);
        this.progress = new Progress(all.size(), cats.size());
    }

    @Nonnull
    static GuideView current() {
        GuideView view = current;
        if (view == null || view.isStale()) {
            view = build();
            current = view;
        }
        return view;
    }

    private static GuideView build() {
        Book book = GuideContentLoader.get();
        int generation = GuideContentLoader.generation();
        int revision = GuideClientConfig.revision();
        boolean creative = playerCreative();
        GuideValues values = new GuideValues(GuideClientConfig.snapshot(), GuideClientConfig.isSynced(), creative);
        return new GuideView(book, values, revision, generation, GuideChecks.recipeGeneration(), GuideContentLoader.currentLanguage(), creative);
    }

    boolean isStale() {
        return revision != GuideClientConfig.revision()
                || generation != GuideContentLoader.generation()
                || recipes != GuideChecks.recipeGeneration()
                || !language.equals(GuideContentLoader.currentLanguage())
                || creative != playerCreative();
    }

    private static boolean playerCreative() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.getAbilities().instabuild;
    }

    Rich rich(@Nullable String raw, int color, boolean bold) {
        return GuideMarkup.parse(raw, this, color, bold);
    }

    String plain(@Nullable String raw) {
        return rich(raw, GuideTheme.BODY, false).plain();
    }

    @Override
    public GuideValues.Resolved placeholder(String token) {
        return values.placeholder(token);
    }

    // 标题里链回自己（或 A、B 互链）会无限递归，StackOverflowError 不是 RuntimeException，哪层兜底都接不住，客户端直接崩；
    // 超过一层就不再取标题，退回原始 id
    private int linkDepth;

    // 这时算出的标题里下一层链接退回了原始 id，不是它真正的样子，不能写进缓存也不能读缓存
    boolean isResolvingLink() {
        return linkDepth > 0;
    }

    @Override
    public LinkTarget link(String target) {
        if (linkDepth > 0) {
            EntryView ev = target.indexOf('/') < 0 ? null : entries.get(target);
            CatView cv = ev == null && target.indexOf('/') < 0 ? categoriesById.get(target) : null;
            String key = ev != null ? ev.key : cv != null ? cv.entries.get(0).key : null;
            return new LinkTarget(key, target);
        }
        linkDepth++;
        try {
            return resolveLink(target);
        } finally {
            linkDepth--;
        }
    }

    private LinkTarget resolveLink(String target) {
        int slash = target.indexOf('/');
        String catId = slash < 0 ? target : target.substring(0, slash);
        if (slash < 0) {
            CatView cv = categoriesById.get(catId);
            if (cv != null) {
                return new LinkTarget(cv.entries.get(0).key, cv.title());
            }
            Category c = book.byId.get(catId);
            if (c == null) {
                GuideLog.warnOnce("link:" + target, "链接目标分类不存在: [[" + target + "]]");
            }
            return new LinkTarget(null, c != null ? plain(c.title) : target);
        }
        EntryView ev = entries.get(target);
        if (ev != null) {
            return new LinkTarget(ev.key, ev.title());
        }
        // 目标存在但被条件藏掉了：返回它的标题、不给键。GuideMarkup 对这种死链不生成 Link，
        // 按外层正文原样输出（和正文同色、不可点）—— 读者看不出这里原本是个链接，又知道原文提到了什么
        Category c = book.byId.get(catId);
        if (c != null) {
            String entryId = target.substring(slash + 1);
            for (Entry e : c.entries) {
                if (e.id.equals(entryId)) {
                    return new LinkTarget(null, plain(e.title));
                }
            }
        }
        GuideLog.warnOnce("link:" + target, "链接目标条目不存在: [[" + target + "]]");
        return new LinkTarget(null, target);
    }

    ItemStack icon(@Nullable String id, @Nonnull ItemStack fallback) {
        if (id == null || id.isEmpty()) {
            return fallback;
        }
        ItemStack cached = icons.get(id);
        if (cached == null) {
            // 图标画不出来的物品（元素水晶的默认栈是全透明贴图）换成显示用的替身，见 GuideStacks
            cached = GuideStacks.display(stack(id));
            icons.put(id, cached);
        }
        return cached.isEmpty() ? fallback : cached;
    }

    static ItemStack stack(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !ForgeRegistries.ITEMS.containsKey(rl)) {
            GuideLog.warnOnce("icon:" + id, "物品不存在: " + id);
            return ItemStack.EMPTY;
        }
        Item item = ForgeRegistries.ITEMS.getValue(rl);
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    private ItemStack bookIcon;

    // 顶栏每帧都画，所以缓存
    ItemStack bookIcon() {
        if (bookIcon == null) {
            bookIcon = icon("essentialcraft5:research_book", new ItemStack(Items.BOOK));
        }
        return bookIcon;
    }

    @Nullable
    Target find(Item item) {
        if (index == null) {
            index = buildIndex();
        }
        return index.get(item);
    }

    private Map<Item, Target> buildIndex() {
        Map<Item, Target> map = new HashMap<>();
        // 优先级照旧手册：条目声明的物品 > 配方块产物 > 物品块、仪式产物，同一优先级按全书顺序取先出现的
        for (EntryView ev : entryList) {
            for (ResourceLocation id : ev.items()) {
                Item item = item(id);
                if (item != null && !map.containsKey(item)) {
                    map.put(item, new Target(ev.key, firstBlockShowing(ev, id)));
                }
            }
        }
        for (EntryView ev : entryList) {
            List<Block> blocks = ev.blocks();
            for (int i = 0; i < blocks.size(); i++) {
                if (blocks.get(i).figure instanceof FigureSpec.Recipes recipes) {
                    for (ResourceLocation id : recipes.items()) {
                        Item item = item(id);
                        if (item != null) {
                            map.putIfAbsent(item, new Target(ev.key, i));
                        }
                    }
                }
            }
        }
        for (EntryView ev : entryList) {
            List<Block> blocks = ev.blocks();
            for (int i = 0; i < blocks.size(); i++) {
                Block b = blocks.get(i);
                if (b.type == BlockType.ITEMS) {
                    for (String raw : b.items) {
                        ResourceLocation id = ResourceLocation.tryParse(raw);
                        Item item = id == null ? null : item(id);
                        if (item != null) {
                            map.putIfAbsent(item, new Target(ev.key, i));
                        }
                    }
                } else if (b.figure instanceof FigureSpec.Structure s && s.result() != null) {
                    Item item = item(s.result());
                    if (item != null) {
                        map.putIfAbsent(item, new Target(ev.key, i));
                    }
                }
            }
        }
        return map;
    }

    private static int firstBlockShowing(EntryView ev, ResourceLocation id) {
        List<Block> blocks = ev.blocks();
        for (int i = 0; i < blocks.size(); i++) {
            if (blocks.get(i).figure instanceof FigureSpec.Recipes recipes && recipes.items().contains(id)) {
                return i;
            }
        }
        String raw = id.toString();
        for (int i = 0; i < blocks.size(); i++) {
            Block b = blocks.get(i);
            if (b.type == BlockType.ITEMS && b.items.contains(raw)
                    || b.figure instanceof FigureSpec.Structure s && id.equals(s.result())) {
                return i;
            }
        }
        return -1;
    }

    @Nullable
    private static Item item(ResourceLocation id) {
        Item item = ForgeRegistries.ITEMS.containsKey(id) ? ForgeRegistries.ITEMS.getValue(id) : null;
        return item == null || item == Items.AIR ? null : item;
    }

    Progress progress() {
        progress.refresh(this);
        return progress;
    }

    void refreshProgress() {
        progress.checkedAt = 0L;
    }

    static final class Progress {
        private final boolean[] done;
        private final boolean[] locked;
        private final GuideSteps.Tally[] cats;
        private final GuideSteps.Tally book = new GuideSteps.Tally();
        private final boolean[] catLocked;
        private long checkedAt;
        @Nullable
        private EntryView next;

        Progress(int entries, int categories) {
            done = new boolean[entries];
            locked = new boolean[entries];
            cats = new GuideSteps.Tally[categories];
            for (int c = 0; c < categories; c++) {
                cats[c] = new GuideSteps.Tally();
            }
            catLocked = new boolean[categories];
        }

        void refresh(GuideView view) {
            long now = Util.getMillis();
            if (checkedAt != 0L && now - checkedAt < PROGRESS_TTL_MS) {
                return;
            }
            checkedAt = now;
            next = null;
            book.reset();
            for (CatView cv : view.categories) {
                int c = cv.index;
                GuideSteps.Tally tally = cats[c];
                tally.reset();
                catLocked[c] = !GuideUnlocks.isUnlocked(cv.category.advancement);
                for (EntryView ev : cv.entries) {
                    int i = ev.globalIndex;
                    Entry e = ev.entry;
                    locked[i] = catLocked[c] || !GuideUnlocks.isUnlocked(e.advancement);
                    done[i] = e.isStep() && GuideUnlocks.isDone(e.complete);
                    book.add(e.isStep(), ev.requiredStep, done[i]);
                    if (tally.add(e.isStep(), ev.requiredStep, done[i]) && next == null) {
                        next = ev;
                    }
                }
            }
        }

        boolean done(EntryView ev) {
            return done[ev.globalIndex];
        }

        boolean locked(EntryView ev) {
            return locked[ev.globalIndex];
        }

        boolean locked(CatView cv) {
            return catLocked[cv.index];
        }

        @Nullable
        EntryView next() {
            return next;
        }

        int required() {
            return book.required();
        }

        int requiredDone() {
            return book.requiredDone();
        }

        int total(CatView cv) {
            return cats[cv.index].total();
        }

        int doneCount(CatView cv) {
            return cats[cv.index].doneCount();
        }
    }

    @Nullable
    ResourceLocation lockedBy(EntryView ev) {
        ResourceLocation cat = ev.cat.category.advancement;
        if (cat != null && !GuideUnlocks.isUnlocked(cat)) {
            return cat;
        }
        ResourceLocation own = ev.entry.advancement;
        return own != null && !GuideUnlocks.isUnlocked(own) ? own : null;
    }

    @Nullable
    String lockedHint(EntryView ev) {
        ResourceLocation cat = ev.cat.category.advancement;
        if (cat != null && !GuideUnlocks.isUnlocked(cat)) {
            return ev.cat.category.lockedHint;
        }
        ResourceLocation own = ev.entry.advancement;
        return own != null && !GuideUnlocks.isUnlocked(own) ? ev.entry.lockedHint : null;
    }

    Component lockHint(EntryView ev, ResourceLocation lock) {
        String raw = lockedHint(ev);
        return GuideUnlocks.hint(lock, raw == null ? null : Component.literal(plain(raw)));
    }

    Component lockHint(CatView cv) {
        String raw = cv.category.lockedHint;
        return GuideUnlocks.hint(cv.category.advancement, raw == null ? null : Component.literal(plain(raw)));
    }

    static final class CatView {
        final GuideView view;
        final Category category;
        final int index;
        final List<EntryView> entries = new ArrayList<>();
        int chapter;
        private String title;
        private String shortTitle;
        private String prefix;
        private String subtitle;
        private ItemStack icon;

        CatView(GuideView view, Category category, int index) {
            this.view = view;
            this.category = category;
            this.index = index;
        }

        String id() {
            return category.id;
        }

        Group group() {
            return category.group;
        }

        String title() {
            if (view.isResolvingLink()) {
                // 见 isResolvingLink：链接取标题时现算、不碰缓存
                return view.plain(category.title);
            }
            if (title == null) {
                title = view.plain(category.title);
            }
            return title;
        }

        String shortTitle() {
            if (shortTitle == null) {
                String t = title();
                int at = t.lastIndexOf(" · ");
                shortTitle = at > 0 && at + 3 < t.length() ? t.substring(at + 3) : t;
            }
            return shortTitle;
        }

        String prefix() {
            if (prefix == null) {
                String t = title();
                int at = t.lastIndexOf(" · ");
                prefix = at > 0 ? t.substring(0, at) : "";
            }
            return prefix;
        }

        String subtitle() {
            if (subtitle == null) {
                subtitle = view.plain(category.subtitle);
            }
            return subtitle;
        }

        ItemStack icon() {
            if (icon == null) {
                icon = view.icon(category.icon, view.bookIcon());
            }
            return icon;
        }
    }

    static final class EntryView {
        final GuideView view;
        final CatView cat;
        final Entry entry;
        final String key;
        final int index;
        final int globalIndex;
        // 配置变了整个视图重建，所以建视图时求一次就够
        final boolean optional;
        final boolean requiredStep;
        private String title;
        private String summary;
        private ItemStack icon;
        @Nullable
        private List<Block> blocks;
        @Nullable
        private List<ResourceLocation> items;

        EntryView(GuideView view, CatView cat, Entry entry, int index, int globalIndex) {
            this.view = view;
            this.cat = cat;
            this.entry = entry;
            this.key = cat.category.id + "/" + entry.id;
            this.index = index;
            this.globalIndex = globalIndex;
            this.optional = entry.optional.test(view.values::test);
            this.requiredStep = entry.isStep() && !optional;
        }

        String title() {
            if (view.isResolvingLink()) {
                // 见 isResolvingLink：链接取标题时现算、不碰缓存（标题一般很短，现算的开销可以忽略）
                return view.plain(entry.title);
            }
            if (title == null) {
                title = view.plain(entry.title);
            }
            return title;
        }

        String summary() {
            if (summary == null) {
                summary = view.plain(entry.summary);
            }
            return summary;
        }

        ItemStack icon() {
            if (icon == null) {
                icon = view.icon(entry.icon, cat.icon());
            }
            return icon;
        }

        // 阅读页、查阅索引、搜索都用这一份，块序号在三处才是同一个意思
        List<Block> blocks() {
            if (blocks == null) {
                List<Block> out = new ArrayList<>();
                for (Block b : entry.blocks) {
                    if (view.values.test(b.cond)) {
                        Block vb = b.visible(view.values::test);
                        if (!vb.isHollow()) {
                            out.add(vb);
                        }
                    }
                }
                blocks = Collections.unmodifiableList(out);
            }
            return blocks;
        }

        // 查阅索引和搜索的物品名都用这一份
        List<ResourceLocation> items() {
            if (items == null) {
                items = entry.items.visible(view.values::test);
            }
            return items;
        }
    }
}
