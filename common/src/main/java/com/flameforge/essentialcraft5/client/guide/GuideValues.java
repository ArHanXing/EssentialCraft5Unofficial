package com.flameforge.essentialcraft5.client.guide;

import com.flameforge.essentialcraft5.util.NumberText;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 一个实例对应一份配置快照，版本变了整份换掉，所以可以按键缓存解析结果、不用考虑失效。
// 数字走 BigDecimal 不走 String.format：0.075×100 这种浮点误差上后者给 7.5 还是 7.49 看位数；缺键显示「?」不显示默认值，默认值恰恰是服主改过的配置最可能不等于的数。
@OnlyIn(Dist.CLIENT)
public final class GuideValues {

    public static final class Resolved {
        public final String text;
        public final boolean missing;
        // 0 表示跟随外层文字
        public final int color;
        public final ItemStack stack;

        Resolved(String text, boolean missing) {
            this(text, missing, 0, ItemStack.EMPTY);
        }

        Resolved(String text, boolean missing, int color, ItemStack stack) {
            this.text = text;
            this.missing = missing;
            this.color = color;
            this.stack = stack;
        }
    }

    private static final Resolved MISSING = new Resolved("?", true);
    // 繁体随 make_traditional 带过去，其它语言回退英文
    static final String GROUP_SEP_KEY = "guide.essentialcraft5.ui.fmt.group_sep";

    private final boolean synced;
    private final GuideConditions conditions;
    private final Map<String, Resolved> itemNames = new HashMap<>();

    // 本地化字样，构造时取一次：实例的寿命不会跨过语言切换（切语言会重建整个视图）
    private final String wordOn;
    private final String wordOff;
    private final String wordYes;
    private final String wordNo;
    private final String wordNone;
    private final String listSeparator;
    private final String groupSeparator;

    public GuideValues(@Nonnull Map<String, String> snapshot, boolean synced, boolean creative) {
        this.synced = synced;
        this.conditions = new GuideConditions(snapshot, creative, GuideLog::warnOnce);
        this.wordOn = I18n.get("guide.essentialcraft5.ui.fmt.on");
        this.wordOff = I18n.get("guide.essentialcraft5.ui.fmt.off");
        this.wordYes = I18n.get("guide.essentialcraft5.ui.fmt.yes");
        this.wordNo = I18n.get("guide.essentialcraft5.ui.fmt.no");
        this.wordNone = I18n.get("guide.essentialcraft5.ui.fmt.none");
        this.listSeparator = I18n.get("guide.essentialcraft5.ui.fmt.list_sep");
        this.groupSeparator = groupSeparator();
    }

    // 没有这个键时不分组：I18n.get 会拿到键名本身，满书数字中间夹着键名比不分组糟得多
    static String groupSeparator() {
        return Language.getInstance().getOrDefault(GROUP_SEP_KEY, "");
    }

    public boolean isSynced() {
        return synced;
    }

    @Nonnull
    public Resolved placeholder(@Nonnull String token) {
        if (token.startsWith("cfg:")) {
            return cfg(token.substring(4));
        }
        if (token.startsWith("item:")) {
            return itemName(token.substring(5).trim());
        }
        if (token.startsWith("block:")) {
            return blockName(token.substring(6).trim());
        }
        if (token.startsWith("balance:")) {
            return balance(token.substring(8).trim());
        }
        if (token.startsWith("keybind:")) {
            String key = token.substring(8).trim();
            try {
                return new Resolved("[" + KeyMapping.createNameSupplier(key).get().getString() + "]", false, GuideTheme.GLOW_BRIGHT, ItemStack.EMPTY);
            } catch (RuntimeException e) {
                GuideLog.warnOnce("keybind:" + key, "{keybind:" + key + "}：取按键名失败 —— " + e);
                return MISSING;
            }
        }
        if (token.startsWith("lang:")) {
            String key = token.substring(5).trim();
            Language language = Language.getInstance();
            if (!language.has(key)) {
                GuideLog.warnOnce("lang:" + key, "语言文件里没有键 " + key);
                return MISSING;
            }
            // 取原文不走 I18n.get：带 %s 的翻译在无参数格式化时会变成「Format error」
            String text = ChatFormatting.stripFormatting(language.getOrDefault(key));
            return new Resolved(text == null ? "" : text, false);
        }
        GuideLog.warnOnce("ph:" + token, "未知占位符 {" + token + "}");
        return MISSING;
    }

    private Resolved cfg(String spec) {
        String[] parts = spec.split("\\|", -1);
        String key = parts[0].trim();
        Object v = value(key);
        if (v == null) {
            GuideLog.warnOnce("cfg:" + key, "配置快照里没有键 " + key
                    + (synced ? "（来自服务端，可能服务端版本较旧）" : "（本地配置）"));
            return MISSING;
        }
        int decimals = 2;
        String format = "raw";
        boolean sign = false;
        for (int i = 1; i < parts.length; i++) {
            String p = parts[i].trim();
            int colon = p.indexOf(':');
            if (colon < 0) {
                if ("sign".equals(p)) {
                    // 修饰而不是格式：可以和 pct / pctv / x 等任意组合（{cfg:…|sign|pct}）
                    sign = true;
                } else {
                    format = p;
                }
                continue;
            }
            String op = p.substring(0, colon);
            if ("addcfg".equals(op)) {
                // 加上另一项配置的值：两项配置合成的数（「0 阶的数 + 阶 × 每阶多的数」写成 {cfg:每阶|mul:3|addcfg:0 阶的键}）
                String other = p.substring(colon + 1).trim();
                Object add = value(other);
                if (!(v instanceof Double d) || !(add instanceof Double e)) {
                    GuideLog.warnOnce("addcfg:" + spec, "{cfg:" + spec + "}：" + p + " 两边都要是数字配置");
                    return MISSING;
                }
                v = d + e;
                continue;
            }
            double arg;
            try {
                arg = Double.parseDouble(p.substring(colon + 1));
            } catch (NumberFormatException e) {
                GuideLog.warnOnce("op:" + spec, "{cfg:" + spec + "} 里的运算参数不是数字: " + p);
                continue;
            }
            if ("at".equals(op)) {
                // 列表取第 N 项（0 起），之后的运算和显示格式都作用在这一项上；取不到时整个占位符显示「?」
                Object element = arg == Math.rint(arg) ? GuideConditions.element(v, (int) arg) : null;
                if (element == null) {
                    GuideLog.warnOnce("at:" + spec, "{cfg:" + spec + "}：值不是列表，或列表没有第 " + p.substring(colon + 1) + " 项");
                    return MISSING;
                }
                v = element;
                continue;
            }
            if ("stage".equals(op)) {
                // 按阶的列表取第 N 阶，列表比 N 短时沿用最后一项（同代码里按阶取值的补法）；空列表、不是列表显示「?」
                Object element = arg == Math.rint(arg) ? GuideConditions.stageElement(v, (int) arg) : null;
                if (element == null) {
                    GuideLog.warnOnce("stage:" + spec, "{cfg:" + spec + "}：值不是列表，或列表是空的");
                    return MISSING;
                }
                v = element;
                continue;
            }
            if (!(v instanceof Double d)) {
                GuideLog.warnOnce("opnum:" + spec, "{cfg:" + spec + "}：值不是数字，忽略运算 " + p);
                continue;
            }
            switch (op) {
                case "mul" -> v = d * arg;
                case "div" -> v = arg == 0 ? d : d / arg;
                case "add" -> v = d + arg;
                case "min" -> v = Math.min(d, arg);
                case "max" -> v = Math.max(d, arg);
                case "round" -> {
                    decimals = Math.max(0, Math.min(6, (int) arg));
                    v = round(d, decimals);
                }
                default -> GuideLog.warnOnce("opname:" + spec, "{cfg:" + spec + "}：未知运算 " + op);
            }
        }
        String text = display(v, format, decimals, spec);
        if (sign && v instanceof Double d && d > 0 && hasNonZeroDigit(text)) {
            // 内容里别在占位符前写死「+」：服主改成负数时会显示成「+-10%」，默认为负的改成正数后又看不出是加是减。
            // 舍入后显示为 0 的不补，免得出现「+0%」
            text = "+" + text;
        }
        return new Resolved(text, false);
    }

    private static boolean hasNonZeroDigit(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '1' && c <= '9') {
                return true;
            }
        }
        return false;
    }

    private String display(Object v, String format, int decimals, String spec) {
        switch (format) {
            case "", "raw" -> {
                return auto(v, decimals);
            }
            case "int" -> {
                // formatNumber 按 HALF_UP 舍入：2.5 → 3，与「四舍五入」的直觉一致（Math.rint 会给 2）
                return v instanceof Double d ? number(d, 0) : auto(v, decimals);
            }
            case "pct" -> {
                if (v instanceof Double d) {
                    return number(d * 100.0, decimals) + "%";
                }
            }
            case "pctv" -> {
                if (v instanceof Double d) {
                    return number(d, decimals) + "%";
                }
            }
            case "x" -> {
                if (v instanceof Double d) {
                    return number(d, decimals) + "×";
                }
            }
            case "sec" -> {
                if (v instanceof Double d) {
                    return I18n.get("guide.essentialcraft5.ui.fmt.sec", number(d / 20.0, decimals));
                }
            }
            case "bool" -> {
                return truthy(v) ? wordOn : wordOff;
            }
            case "yesno" -> {
                return truthy(v) ? wordYes : wordNo;
            }
            case "list" -> {
                return auto(v, decimals);
            }
            case "count" -> {
                if (v instanceof List<?> l) {
                    return String.valueOf(l.size());
                }
            }
            default -> {
                GuideLog.warnOnce("fmt:" + spec, "{cfg:" + spec + "}：未知显示格式 " + format + "，按原样显示");
                return auto(v, decimals);
            }
        }
        GuideLog.warnOnce("fmtv:" + spec, "{cfg:" + spec + "}：格式 " + format + " 不适用于这个值，按原样显示");
        return auto(v, decimals);
    }

    private String auto(Object v, int decimals) {
        if (v instanceof Boolean b) {
            return b ? wordOn : wordOff;
        }
        if (v instanceof Double d) {
            return number(d, decimals);
        }
        if (v instanceof List<?> l) {
            if (l.isEmpty()) {
                return wordNone;
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < l.size(); i++) {
                if (i > 0) {
                    sb.append(listSeparator);
                }
                sb.append(l.get(i));
            }
            return sb.toString();
        }
        return String.valueOf(v);
    }

    private Resolved itemName(String id) {
        return itemNames.computeIfAbsent("i:" + id, k -> {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl == null || !ForgeRegistries.ITEMS.containsKey(rl)) {
                GuideLog.warnOnce("item:" + id, "{item:" + id + "}：物品不存在");
                return MISSING;
            }
            Item item = ForgeRegistries.ITEMS.getValue(rl);
            try {
                ItemStack stack = new ItemStack(item);
                return new Resolved(stack.getHoverName().getString(), false, 0, stack);
            } catch (RuntimeException e) {
                // 别的模组的物品取名字可能依赖世界 / NBT，抛出来会让整篇排版失败：只把这一处换成「?」
                GuideLog.warnOnce("itemname:" + id, "{item:" + id + "}：取物品名失败 —— " + e);
                return MISSING;
            }
        });
    }

    // 给岩浆、水、火这类没有物品形态的方块用
    private Resolved blockName(String id) {
        return itemNames.computeIfAbsent("b:" + id, k -> {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl == null || !ForgeRegistries.BLOCKS.containsKey(rl)) {
                GuideLog.warnOnce("block:" + id, "{block:" + id + "}：方块不存在");
                return MISSING;
            }
            Block block = ForgeRegistries.BLOCKS.getValue(rl);
            try {
                Item item = block.asItem();
                ItemStack stack = item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
                return new Resolved(block.getName().getString(), false, 0, stack);
            } catch (RuntimeException e) {
                GuideLog.warnOnce("blockname:" + id, "{block:" + id + "}：取方块名失败 —— " + e);
                return MISSING;
            }
        });
    }

    // 和机器界面同一个翻译键
    private static Resolved balance(String value) {
        int color = switch (value) {
            case "frozen" -> GuideTheme.FROZEN;
            case "pure" -> GuideTheme.PURE;
            case "chaos" -> GuideTheme.CHAOS;
            default -> 0;
        };
        if (color == 0) {
            GuideLog.warnOnce("balance:" + value, "{balance:" + value + "}：只能是 frozen / pure / chaos");
            return MISSING;
        }
        return new Resolved(I18n.get("gui.essentialcraft5.balance." + value), false, color, ItemStack.EMPTY);
    }

    public boolean test(@Nonnull List<String> conds) {
        return conditions.test(conds);
    }

    public boolean test(@Nonnull String cond) {
        return conditions.test(cond);
    }

    private static boolean truthy(Object v) {
        return GuideConditions.truthy(v);
    }

    @Nullable
    private Object value(String key) {
        return conditions.value(key);
    }

    private static double round(double v, int decimals) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            return v;
        }
        return new BigDecimal(Double.toString(v)).setScale(decimals, RoundingMode.HALF_UP).doubleValue();
    }

    public static String formatNumber(double v, int maxDecimals) {
        return formatNumber(v, maxDecimals, "");
    }

    public static String formatNumber(double v, int maxDecimals, String groupSep) {
        if (Double.isNaN(v)) {
            return "?";
        }
        if (Double.isInfinite(v) || Math.abs(v) >= 1e15) {
            // Double.MAX_VALUE 这类「无上限」写法，展开成三百多位数字毫无意义
            return v < 0 ? "-∞" : "∞";
        }
        BigDecimal bd = new BigDecimal(Double.toString(v)).setScale(maxDecimals, RoundingMode.HALF_UP).stripTrailingZeros();
        if (bd.signum() == 0) {
            return "0";
        }
        return NumberText.group(bd.toPlainString(), groupSep);
    }

    private String number(double v, int maxDecimals) {
        return formatNumber(v, maxDecimals, groupSeparator);
    }
}
