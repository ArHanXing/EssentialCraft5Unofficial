package com.flameforge.essentialcraft5.client.guide;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// 不带 @OnlyIn，两端都能加载：GameTest 服务器上拿真实的配置快照建一份，直接对手册内容求值
// bauble: 和 module: 的 id 按 ResourceLocation.tryParse 解析后再比，和游戏里的判定一致，省略命名空间时书也照样藏
public final class GuideConditions {

    // 冒号后、运算符两边的空白都容忍：整合包作者常写成 cfg:a > 0
    private static final Pattern CFG_COND = Pattern.compile(
            "^cfg:\\s*([A-Za-z0-9_.]+)\\s*(?:\\|\\s*(at|stage):(\\d+)\\s*)?(?:(>=|<=|==|!=|>|<)\\s*(-?\\d+(?:\\.\\d+)?))?$");
    private static final String DISABLED_BAUBLES_KEY = "general.baubles.disabled";
    private static final String DISABLED_MODULES_KEY = "general.computer_modules.disabled";
    static final String INVALID = "?invalid";

    private final Map<String, String> snapshot;
    private final boolean creative;
    private final BiConsumer<String, String> warn;
    private final Map<String, Object> typed = new HashMap<>();
    private final Set<ResourceLocation> disabledBaubles;
    private final Set<ResourceLocation> disabledModules;

    public GuideConditions(@Nonnull Map<String, String> snapshot, boolean creative, @Nonnull BiConsumer<String, String> warn) {
        this.snapshot = snapshot;
        this.creative = creative;
        this.warn = warn;
        this.disabledBaubles = idSet(DISABLED_BAUBLES_KEY);
        this.disabledModules = idSet(DISABLED_MODULES_KEY);
    }

    // 和 CuriosCompat.disabledIds、ModuleConfig 同一个解析，解析不了的跳过
    private Set<ResourceLocation> idSet(String key) {
        Set<ResourceLocation> out = new HashSet<>();
        Object list = value(key);
        if (list instanceof List<?> l) {
            for (Object o : l) {
                ResourceLocation id = ResourceLocation.tryParse(String.valueOf(o));
                if (id != null) {
                    out.add(id);
                }
            }
        }
        return Collections.unmodifiableSet(out);
    }

    // 格式不对时换成必然不成立的条件：条件是用来藏掉当前游戏里不存在的机制的，写坏了宁可藏起来
    @Nonnull
    public static List<String> parse(@Nullable JsonElement el, @Nonnull Runnable bad) {
        if (el == null || el.isJsonNull()) {
            return List.of();
        }
        if (el.isJsonPrimitive()) {
            return List.of(el.getAsString());
        }
        if (el.isJsonArray()) {
            List<String> out = new ArrayList<>();
            for (JsonElement x : el.getAsJsonArray()) {
                out.add(x != null && x.isJsonPrimitive() ? x.getAsString() : INVALID);
            }
            return out;
        }
        bad.run();
        return List.of(INVALID);
    }

    public boolean test(@Nonnull List<String> conds) {
        for (String c : conds) {
            if (!test(c)) {
                return false;
            }
        }
        return true;
    }

    // 缺键、语法不对、前缀不认识是「不知道」，不管前面有没有 ! 都按不成立处理：先算成 false 再取反的话，
    // 服务端版本旧、缺一个键时，书里成对写的「开着时 / 关着时」会两头都错
    public boolean test(@Nonnull String cond) {
        if (cond.contains("||")) {
            for (String part : cond.split(Pattern.quote("||"))) {
                if (!part.isBlank() && test(part)) {
                    return true;
                }
            }
            return false;
        }
        String s = cond.trim();
        boolean negate = false;
        while (s.startsWith("!")) {
            negate = !negate;
            s = s.substring(1).trim();
        }
        Boolean result = evaluate(s);
        return result != null && negate != result;
    }

    @Nullable
    private Boolean evaluate(String s) {
        if (s.startsWith("cfg:")) {
            Matcher m = CFG_COND.matcher(s);
            if (!m.matches()) {
                warn.accept("cond:" + s, "条件语法不对，按不成立处理（取反也不成立）: " + s);
                return null;
            }
            String key = m.group(1);
            Object v = value(key);
            if (v == null) {
                warn.accept("cfg:" + key, "条件里的配置键不存在，按不成立处理（取反也不成立）: " + key);
                return null;
            }
            if (m.group(2) != null) {
                int index = Integer.parseInt(m.group(3));
                v = "stage".equals(m.group(2)) ? stageElement(v, index) : element(v, index);
                if (v == null) {
                    warn.accept("condat:" + s, "条件里的列表取不到这一项，按不成立处理（取反也不成立）: " + s);
                    return null;
                }
            }
            if (m.group(4) == null) {
                return truthy(v);
            }
            double left;
            if (v instanceof Double d) {
                left = d;
            } else if (v instanceof Boolean b) {
                left = b ? 1 : 0;
            } else if (v instanceof List<?> l) {
                left = l.size();
            } else {
                warn.accept("condnum:" + s, "条件比较的不是数字，按不成立处理（取反也不成立）: " + s);
                return null;
            }
            double right = Double.parseDouble(m.group(5));
            final double eps = 1e-9;
            return switch (m.group(4)) {
                case ">" -> left > right + eps;
                case ">=" -> left >= right - eps;
                case "<" -> left < right - eps;
                case "<=" -> left <= right + eps;
                case "==" -> Math.abs(left - right) <= eps;
                case "!=" -> Math.abs(left - right) > eps;
                default -> false;
            };
        }
        if (s.startsWith("mod:")) {
            return ModList.get().isLoaded(s.substring(4).trim());
        }
        if (s.startsWith("bauble:")) {
            ResourceLocation id = ResourceLocation.tryParse(s.substring(7).trim());
            if (id == null) {
                warn.accept("cond:" + s, "bauble: 后面不是合法的物品 id，按不成立处理（取反也不成立）: " + s);
                return null;
            }
            return !disabledBaubles.contains(id);
        }
        if (s.startsWith("module:")) {
            ResourceLocation id = ResourceLocation.tryParse(s.substring(7).trim());
            if (id == null) {
                warn.accept("cond:" + s, "module: 后面不是合法的模块 id，按不成立处理（取反也不成立）: " + s);
                return null;
            }
            return !disabledModules.contains(id);
        }
        if (s.startsWith("gamemode:")) {
            String mode = s.substring(9).trim();
            if (mode.equals("creative")) {
                return creative;
            }
            warn.accept("cond:" + s, "gamemode: 后面只认 creative，按不成立处理（取反也不成立）: " + s);
            return null;
        }
        warn.accept("cond:" + s, "不认识的条件，按不成立处理（取反也不成立）: " + s);
        return null;
    }

    static boolean truthy(@Nullable Object v) {
        if (v instanceof Boolean b) {
            return b;
        }
        if (v instanceof Double d) {
            return d != 0.0;
        }
        if (v instanceof List<?> l) {
            return !l.isEmpty();
        }
        return v != null && !String.valueOf(v).isEmpty();
    }

    @Nullable
    Object value(String key) {
        Object cached = typed.get(key);
        if (cached != null) {
            return cached;
        }
        String raw = snapshot.get(key);
        if (raw == null) {
            return null;
        }
        Object v = parseValue(raw);
        typed.put(key, v);
        return v;
    }

    // 越界返回 null、显示「?」：各配置的补法不一样（相性少写的级按 0、宅男套装少写的阶按最后一项），at:N 不去猜
    // 代码按阶沿用最后一项的列表用 stage:N
    @Nullable
    public static Object element(@Nullable Object value, int index) {
        if (!(value instanceof List<?> list) || index < 0 || index >= list.size()) {
            return null;
        }
        return parseValue(String.valueOf(list.get(index)));
    }

    // 列表比 index 短时沿用最后一项，同 ECWindGear.Config.Values 按阶取值的补法
    @Nullable
    public static Object stageElement(@Nullable Object value, int index) {
        if (!(value instanceof List<?> list) || list.isEmpty() || index < 0) {
            return null;
        }
        return parseValue(String.valueOf(list.get(Math.min(index, list.size() - 1))));
    }

    @Nullable
    public Object stageElement(String key, int index) {
        return stageElement(value(key), index);
    }

    @Nullable
    public Object element(String key, int index) {
        return element(value(key), index);
    }

    private static Object parseValue(String raw) {
        String s = raw.trim();
        if (s.startsWith("[")) {
            try {
                JsonElement el = JsonParser.parseString(s);
                if (el.isJsonArray()) {
                    JsonArray array = el.getAsJsonArray();
                    List<String> out = new ArrayList<>(array.size());
                    for (JsonElement x : array) {
                        out.add(x.isJsonPrimitive() ? x.getAsString() : x.toString());
                    }
                    return Collections.unmodifiableList(out);
                }
            } catch (RuntimeException ignored) {
                // 不是合法 JSON 就当普通字符串
            }
        }
        if ("true".equalsIgnoreCase(s)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(s)) {
            return Boolean.FALSE;
        }
        try {
            double d = Double.parseDouble(s);
            if (!Double.isNaN(d)) {
                return d;
            }
        } catch (NumberFormatException ignored) {
        }
        return raw;
    }
}
