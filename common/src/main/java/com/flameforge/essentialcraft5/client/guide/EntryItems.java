package com.flameforge.essentialcraft5.client.guide;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

// 条件组不成立时，组里的物品不进查阅索引、也不进搜索的物品名；组不能嵌套
// 不带 @OnlyIn：GameTest 服务器上直接拿它解析手册文件，按真实配置求值
public final class EntryItems {

    public static final EntryItems EMPTY = new EntryItems(List.of(), List.of());

    private final List<ResourceLocation> ids;
    private final List<List<String>> conds;

    private EntryItems(List<ResourceLocation> ids, List<List<String>> conds) {
        this.ids = List.copyOf(ids);
        this.conds = List.copyOf(conds);
    }

    // 组的 if 写坏时按不成立处理：宁可查不到，也别查到不存在的东西
    @Nonnull
    public static EntryItems parse(@Nullable JsonElement el, @Nonnull Consumer<String> problem) {
        if (el == null || el.isJsonNull()) {
            return EMPTY;
        }
        List<ResourceLocation> ids = new ArrayList<>();
        List<List<String>> conds = new ArrayList<>();
        if (el.isJsonPrimitive()) {
            // 单个字符串当成只有一项（和以前的解析一致）
            add(el.getAsString(), List.of(), ids, conds, problem);
        } else if (el.isJsonArray()) {
            for (JsonElement x : el.getAsJsonArray()) {
                if (x != null && x.isJsonPrimitive()) {
                    add(x.getAsString(), List.of(), ids, conds, problem);
                } else if (x != null && x.isJsonObject()) {
                    group(x.getAsJsonObject(), ids, conds, problem);
                } else {
                    problem.accept("items 里的项要么是物品 id，要么是 {\"if\": …, \"items\": […]} 条件组，跳过: " + x);
                }
            }
        } else {
            problem.accept("items 必须是数组，整个字段忽略");
        }
        return ids.isEmpty() ? EMPTY : new EntryItems(ids, conds);
    }

    private static void group(JsonObject o, List<ResourceLocation> ids, List<List<String>> conds, Consumer<String> problem) {
        for (Map.Entry<String, JsonElement> kv : o.entrySet()) {
            if (!kv.getKey().equals("if") && !kv.getKey().equals("items") && !kv.getKey().startsWith("_")) {
                problem.accept("条件组不认识字段 " + kv.getKey());
            }
        }
        if (!o.has("if")) {
            // 没写条件的组没有意义，多半是漏写：按写坏处理，组里的物品不收
            problem.accept("条件组缺少 if，整组跳过");
            return;
        }
        List<String> cond = GuideConditions.parse(o.get("if"), () -> problem.accept("条件组的 if 必须是字符串或字符串数组，按不成立处理"));
        JsonElement items = o.get("items");
        if (items == null || !items.isJsonArray() || items.getAsJsonArray().isEmpty()) {
            problem.accept("条件组的 items 必须是非空数组，整组跳过");
            return;
        }
        for (JsonElement x : items.getAsJsonArray()) {
            if (x != null && x.isJsonPrimitive()) {
                add(x.getAsString(), cond, ids, conds, problem);
            } else {
                problem.accept("条件组的 items 里只能写物品 id（组不能嵌套），跳过: " + x);
            }
        }
    }

    private static void add(String raw, List<String> cond, List<ResourceLocation> ids, List<List<String>> conds, Consumer<String> problem) {
        ResourceLocation id = ResourceLocation.tryParse(raw);
        if (id == null) {
            problem.accept("「" + raw + "」不是合法的资源名");
            return;
        }
        ids.add(id);
        conds.add(cond);
    }

    // 故意不提供不管条件的全部物品：查阅索引和搜索的物品名只能拿到过滤后的结果
    @Nonnull
    public List<ResourceLocation> visible(@Nonnull Predicate<List<String>> test) {
        boolean any = false;
        for (List<String> c : conds) {
            if (!c.isEmpty()) {
                any = true;
                break;
            }
        }
        if (!any) {
            return ids;
        }
        List<ResourceLocation> out = new ArrayList<>(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            List<String> c = conds.get(i);
            if (c.isEmpty() || test.test(c)) {
                out.add(ids.get(i));
            }
        }
        return List.copyOf(out);
    }

    public boolean isEmpty() {
        return ids.isEmpty();
    }
}
