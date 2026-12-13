package com.flameforge.essentialcraft5.demon;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECDemonic;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

// 读数据包 demon_trades/ 下的 json：item + count（默认 1）+ any_damage，或 soul + min / max（默认 1~7，同原作）；weight 默认 1，0 等于删掉。
// remove 按物品 id、灵魂实体 id 删所有文件里的同类条目，先收齐再删，和读入顺序无关；字段写错、没注册的只跳过那一条并警告，一处笔误不能让专用服开不了。
// 灵魂条目的实体不在 soul_capturable 标签里也只警告，标签要等数据加载完才绑定，在 TagsUpdatedEvent 里查。需求只在服务端召唤时掷一次，存进恶魔的 NBT。
// 熟客的第二样从原池里乘得下的条目换个价；乘不下的物品条目不进贵价池，不然一半的第二样会变成几个灵魂，比第一样还便宜。
public final class DemonTrades extends SimpleJsonResourceReloadListener {

    public static final String DIRECTORY = "demon_trades";
    // 标签文件在灵魂刻刀那边，这里只用来提醒服主
    public static final TagKey<EntityType<?>> SOUL_CAPTURABLE =
            TagKey.create(Registries.ENTITY_TYPE, EssentialCraft5.id("soul_capturable"));
    public static final int DEFAULT_SOUL_MIN = 1;
    public static final int DEFAULT_SOUL_MAX = 7;
    public static final int MAX_SOUL_COUNT = 64;
    // 45 条默认池全按上限算也才 4500 万，int 放得下；抽签另用 long 累加兜底
    public static final int MAX_WEIGHT = 1_000_000;
    public static final int PREMIUM_SOUL_COUNT = 2;

    /** 要写在 {@link #INSTANCE} 前面：静态字段按书写顺序初始化，构造器里要用到它 */
    private static final Gson GSON = new GsonBuilder().create();
    public static final DemonTrades INSTANCE = new DemonTrades();

    private static volatile List<Entry> entries = List.of();
    @Nullable
    private static List<Entry> testOverride;

    private DemonTrades() {
        super(GSON, DIRECTORY);
    }

    public record Entry(@Nullable Item item, @Nullable ResourceLocation soul, int count, int min, int max, boolean anyDamage, int weight) {

        public static Entry item(Item item, int count, boolean anyDamage, int weight) {
            return new Entry(item, null, count, 0, 0, anyDamage, weight);
        }

        public static Entry soul(ResourceLocation entity, int min, int max, int weight) {
            return new Entry(null, entity, 0, min, max, false, weight);
        }

        public boolean isSoul() {
            return soul != null;
        }

        public DemonWant roll(RandomSource random) {
            if (soul != null) {
                return DemonWant.soul(soul, min + random.nextInt(max - min + 1));
            }
            Item wanted = item == null ? Items.AIR : item;
            // 文件读入时标签还没绑定，只按一组夹过；掷的时候再按「一次交得上几件」夹（已填充地图这类只要 1 件）
            return DemonWant.item(wanted, Math.min(count, DemonWant.deliverLimit(wanted)), anyDamage);
        }

        @Nullable
        public ResourceLocation id() {
            return soul != null ? soul : BuiltInRegistries.ITEM.getKey(item);
        }
    }

    public record Result(List<Entry> entries, List<String> warnings) {
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Result result = parse(files);
        result.warnings().forEach(warning -> EssentialCraft5.LOGGER.warn("[恶魔交易] {}", warning));
        entries = result.entries();
        EssentialCraft5.LOGGER.info("[恶魔交易] 交易池 {} 条（{} 个文件）", entries.size(), files.size());
    }

    public static Result parse(Map<ResourceLocation, JsonElement> files) {
        List<String> warnings = new ArrayList<>();
        List<Entry> collected = new ArrayList<>();
        List<ResourceLocation> removedItems = new ArrayList<>();
        List<ResourceLocation> removedSouls = new ArrayList<>();
        for (Map.Entry<ResourceLocation, JsonElement> file : new TreeMap<>(files).entrySet()) {
            String where = file.getKey().toString();
            if (!file.getValue().isJsonObject()) {
                warnings.add(where + "：文件不是 JSON 对象，整个跳过");
                continue;
            }
            JsonObject root = file.getValue().getAsJsonObject();
            JsonArray list = arrayField(root, "entries", where, warnings);
            for (int i = 0; i < list.size(); i++) {
                String at = where + " entries[" + i + "]";
                try {
                    Entry entry = parseEntry(list.get(i), at, warnings);
                    if (entry != null) {
                        collected.add(entry);
                    }
                } catch (RuntimeException e) {
                    // GsonHelper 遇到类型不对（"8"、数组、null）抛 JsonSyntaxException；只跳这一条
                    warnings.add(at + "：" + e.getMessage() + "，跳过");
                }
            }
            JsonArray remove = arrayField(root, "remove", where, warnings);
            for (int i = 0; i < remove.size(); i++) {
                String at = where + " remove[" + i + "]";
                try {
                    parseRemove(remove.get(i), at, removedItems, removedSouls, warnings);
                } catch (RuntimeException e) {
                    warnings.add(at + "：" + e.getMessage() + "，跳过");
                }
            }
        }
        List<Entry> out = new ArrayList<>();
        for (Entry entry : collected) {
            boolean removed = entry.isSoul() ? removedSouls.contains(entry.soul()) : removedItems.contains(entry.id());
            if (!removed) {
                out.add(entry);
            }
        }
        return new Result(Collections.unmodifiableList(out), Collections.unmodifiableList(warnings));
    }

    // 先判断再取，不靠异常：entries 已经收进来、remove 才写错时，不会只收下半个文件
    private static JsonArray arrayField(JsonObject root, String name, String where, List<String> warnings) {
        JsonElement value = root.get(name);
        if (value == null) {
            return new JsonArray();
        }
        if (!value.isJsonArray()) {
            warnings.add(where + "：" + name + " 不是数组，跳过这一项");
            return new JsonArray();
        }
        return value.getAsJsonArray();
    }

    @Nullable
    private static Entry parseEntry(JsonElement element, String where, List<String> warnings) {
        if (!element.isJsonObject()) {
            warnings.add(where + "：不是对象，跳过");
            return null;
        }
        JsonObject obj = element.getAsJsonObject();
        int weight = GsonHelper.getAsInt(obj, "weight", 1);
        if (weight <= 0) {
            return null;
        }
        if (weight > MAX_WEIGHT) {
            warnings.add(where + "：weight " + weight + " 超过上限 " + MAX_WEIGHT + "，按 " + MAX_WEIGHT + " 算");
            weight = MAX_WEIGHT;
        }
        if (obj.has("soul")) {
            ResourceLocation id = ResourceLocation.tryParse(GsonHelper.getAsString(obj, "soul", ""));
            if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
                warnings.add(where + "：实体 " + GsonHelper.getAsString(obj, "soul", "") + " 没有注册，跳过");
                return null;
            }
            int min = clamp(GsonHelper.getAsInt(obj, "min", DEFAULT_SOUL_MIN), 1, MAX_SOUL_COUNT);
            int max = clamp(GsonHelper.getAsInt(obj, "max", DEFAULT_SOUL_MAX), 1, MAX_SOUL_COUNT);
            return Entry.soul(id, Math.min(min, max), Math.max(min, max), weight);
        }
        if (obj.has("item")) {
            ResourceLocation id = ResourceLocation.tryParse(GsonHelper.getAsString(obj, "item", ""));
            Item item = id == null || !BuiltInRegistries.ITEM.containsKey(id) ? null : BuiltInRegistries.ITEM.get(id);
            if (item == null || item == Items.AIR) {
                warnings.add(where + "：物品 " + GsonHelper.getAsString(obj, "item", "") + " 没有注册，跳过");
                return null;
            }
            if (item == ECDemonic.CAPTURED_SOUL.get()) {
                // 物品条目不知道要哪种实体：服务端收下任意灵魂，客户端界面却显示「它什么都不要」
                warnings.add(where + "：" + id + " 是被俘灵魂，请改用 {\"soul\": 实体 id} 写，跳过");
                return null;
            }
            int wanted = GsonHelper.getAsInt(obj, "count", 1);
            int stackLimit = new ItemStack(item).getMaxStackSize();
            int count = clamp(wanted, 1, stackLimit);
            if (count != wanted) {
                warnings.add(where + "：" + id + " 的数量 " + wanted + " 超出一组（" + stackLimit + "），按 " + count + " 算");
            }
            return Entry.item(item, count, GsonHelper.getAsBoolean(obj, "any_damage", false), weight);
        }
        warnings.add(where + "：既没有 item 也没有 soul，跳过");
        return null;
    }

    private static void parseRemove(JsonElement element, String where, List<ResourceLocation> items, List<ResourceLocation> souls,
                                    List<String> warnings) {
        if (element.isJsonPrimitive()) {
            ResourceLocation id = ResourceLocation.tryParse(element.getAsString());
            if (id != null) {
                items.add(id);
                return;
            }
        } else if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            ResourceLocation soul = obj.has("soul") ? ResourceLocation.tryParse(GsonHelper.getAsString(obj, "soul", "")) : null;
            ResourceLocation item = obj.has("item") ? ResourceLocation.tryParse(GsonHelper.getAsString(obj, "item", "")) : null;
            if (soul != null) {
                souls.add(soul);
            }
            if (item != null) {
                items.add(item);
            }
            if (soul != null || item != null) {
                return;
            }
        }
        warnings.add(where + "：看不懂要删什么，跳过");
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static List<Entry> entries() {
        List<Entry> override = testOverride;
        return override != null ? override : entries;
    }

    // 权重用 long 累加：单条虽然夹到了 MAX_WEIGHT，条目极多（或测试直接塞的）时 int 还是会溢出成负数，那样就永远抽不出东西
    @Nullable
    public static DemonWant roll(RandomSource random) {
        Entry entry = pick(random);
        return entry == null ? null : entry.roll(random);
    }

    // 先抽条目、掷数量那次留给调用方，随机数的消耗顺序和 roll 一样
    @Nullable
    public static Entry pick(RandomSource random) {
        return pick(entries(), random);
    }

    @Nullable
    private static Entry pick(List<Entry> pool, RandomSource random) {
        long total = 0L;
        for (Entry entry : pool) {
            total += Math.max(0, entry.weight());
        }
        if (total <= 0L) {
            return null;
        }
        // 合计放得进 int 时照旧用 nextInt（和以前同一串随机数）；放不进时取模，偏差小到可以不管
        long pick = total <= Integer.MAX_VALUE ? random.nextInt((int) total) : Math.floorMod(random.nextLong(), total);
        for (Entry entry : pool) {
            pick -= Math.max(0, entry.weight());
            if (pick < 0L) {
                return entry;
            }
        }
        return null;
    }

    public static List<DemonWant> rollFor(@Nullable Player player, RandomSource random) {
        return rollFor(DemonStanding.atLeast(player, DemonStanding.Tier.REGULAR), random);
    }

    public static List<DemonWant> rollFor(boolean regular, RandomSource random) {
        Entry first = pick(random);
        if (first == null) {
            return List.of();
        }
        DemonWant want = first.roll(random);
        if (!regular) {
            return List.of(want);
        }
        double factor = DemonStanding.Config.premiumMultiplier();
        Entry second = pickPremium(random, first, factor);
        return List.of(want, second == null ? DemonWant.anySoul(PREMIUM_SOUL_COUNT) : premium(second, random, factor));
    }

    @Nullable
    private static Entry pickPremium(RandomSource random, Entry first, double factor) {
        List<Entry> fits = new ArrayList<>();
        for (Entry entry : entries()) {
            if (!sameThing(entry, first) && premiumFits(entry, factor)) {
                fits.add(entry);
            }
        }
        Entry picked = pick(fits, random);
        if (picked != null) {
            return picked;
        }
        return premiumFits(first, factor) ? first : null;
    }

    private static boolean sameThing(Entry a, Entry b) {
        return a.isSoul() == b.isSoul() && Objects.equals(a.id(), b.id());
    }

    public static boolean premiumFits(Entry entry, double multiplier) {
        if (entry.isSoul()) {
            return true;
        }
        Item item = entry.item() == null ? Items.AIR : entry.item();
        return scaled(entry.count(), Math.max(1D, multiplier)) <= DemonWant.deliverLimit(item);
    }

    public static DemonWant premium(Entry entry, RandomSource random, double multiplier) {
        double factor = Math.max(1D, multiplier);
        if (entry.isSoul()) {
            int base = entry.min() + random.nextInt(entry.max() - entry.min() + 1);
            return DemonWant.soul(entry.soul(), Math.min(MAX_SOUL_COUNT, scaled(base, factor)));
        }
        Item item = entry.item() == null ? Items.AIR : entry.item();
        int count = scaled(entry.count(), factor);
        int limit = DemonWant.deliverLimit(item);
        if (count > limit) {
            return DemonWant.anySoul(PREMIUM_SOUL_COUNT);
        }
        return DemonWant.item(item, count, entry.anyDamage());
    }

    // 先减一点再向上取整，免得浮点误差把正好整除的结果多取一（8 × 1.5 = 12 不能变成 13）
    private static int scaled(int count, double factor) {
        long scaled = (long) Math.ceil(count * factor - 1.0E-9D);
        return (int) Math.max(count, Math.min(Integer.MAX_VALUE, scaled));
    }

    // 只在同一段同步代码里设、用、置回，别跨刻
    public static void setTestOverride(@Nullable List<Entry> pool) {
        testOverride = pool;
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class DemonTradesEvents {

        private DemonTradesEvents() {
        }

        @SubscribeEvent
        public static void demonTradesReload(AddReloadListenerEvent event) {
            event.addListener(INSTANCE);
        }

        @SubscribeEvent
        public static void demonTradesTagCheck(TagsUpdatedEvent event) {
            if (event.getUpdateCause() != TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) {
                return;
            }
            for (Entry entry : entries) {
                if (!entry.isSoul()) {
                    continue;
                }
                EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(entry.soul());
                if (type != null && !type.is(SOUL_CAPTURABLE)) {
                    EssentialCraft5.LOGGER.warn("[恶魔交易] 灵魂条目 {} 不在 {} 标签里，灵魂刻刀收不到它的灵魂，这一单交不出来",
                            entry.soul(), SOUL_CAPTURABLE.location());
                }
            }
        }
    }
}
