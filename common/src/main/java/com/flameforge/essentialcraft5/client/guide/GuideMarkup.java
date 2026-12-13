package com.flameforge.essentialcraft5.client.guide;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// 给人写的格式，写错是常态：尽量照字面显示、绝不抛异常；报错交给校验脚本，界面只负责不崩、不吞字
// 占位符和链接展开出的文字写的时候看不到、没法手动空，所以解析完后在它们首尾的字母、数字和相邻汉字之间统一补半角空格
// 解析和排版分开：解析只和原文、配置快照有关，窗口缩放只要重排，搜索只要解析出的纯文本
@OnlyIn(Dist.CLIENT)
public final class GuideMarkup {

    private static final Pattern TAG = Pattern.compile("<(/?)([a-z]+)(?::([0-9A-Fa-f]{6}))?>");
    private static final Pattern LINK_TARGET = Pattern.compile("[a-z0-9_]+(/[a-z0-9_]+)?");

    private GuideMarkup() {}

    public static final class Span {
        public final String text;
        public final int color;
        public final boolean bold;
        @Nullable
        public final Link link;
        // 每处一个对象，补空格时按它分界
        @Nullable
        final Object token;

        Span(String text, int color, boolean bold, @Nullable Link link, @Nullable Object token) {
            this.text = text;
            this.color = color;
            this.bold = bold;
            this.link = link;
            this.token = token;
        }
    }

    // 折行后拆成的几段共享同一个 Link 对象，悬停其中一段时整条一起变色靠的就是对象同一性
    // 死链不生成 Link，所以流出解析器的条目链接一律可跳转
    public static final class Link {
        public final String target;
        @Nullable
        public final String entryKey;
        public final ItemStack stack;

        Link(String target, @Nullable String entryKey) {
            this(target, entryKey, ItemStack.EMPTY);
        }

        Link(String target, @Nullable String entryKey, ItemStack stack) {
            this.target = target;
            this.entryKey = entryKey;
            this.stack = stack;
        }

        public boolean isLive() {
            return entryKey != null || !stack.isEmpty();
        }

        public boolean isItem() {
            return !stack.isEmpty();
        }
    }

    public static final class Rich {
        public static final Rich EMPTY = new Rich(List.of());

        public final List<Span> spans;
        private String plain;

        Rich(List<Span> spans) {
            this.spans = spans;
        }

        public boolean isEmpty() {
            return spans.isEmpty();
        }

        public String plain() {
            if (plain == null) {
                StringBuilder sb = new StringBuilder();
                for (Span s : spans) {
                    sb.append(s.text);
                }
                plain = sb.toString();
            }
            return plain;
        }
    }

    public record LinkTarget(@Nullable String entryKey, String title) {}

    public interface Resolver {
        GuideValues.Resolved placeholder(String token);

        LinkTarget link(String target);
    }

    @Nonnull
    public static Rich literal(@Nullable String text, int color) {
        if (text == null || text.isEmpty()) {
            return Rich.EMPTY;
        }
        return new Rich(List.of(new Span(text, color, false, null, null)));
    }

    @Nonnull
    public static Rich parse(@Nullable String raw, @Nonnull Resolver resolver, int baseColor, boolean baseBold) {
        if (raw == null || raw.isEmpty()) {
            return Rich.EMPTY;
        }
        Builder out = new Builder();
        parseInto(raw, resolver, baseColor, baseBold, null, null, out);
        out.flush();
        return new Rich(autoSpace(out.spans));
    }

    private static void parseInto(String raw, Resolver resolver, int baseColor, boolean baseBold,
                                  @Nullable Link link, @Nullable Object token, Builder out) {
        List<String> tags = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        List<Boolean> bolds = new ArrayList<>();
        int color = baseColor;
        boolean bold = baseBold;
        int n = raw.length();
        int i = 0;
        Matcher tagMatcher = TAG.matcher(raw);
        while (i < n) {
            char ch = raw.charAt(i);
            if (ch == '\\') {
                if (i + 1 < n) {
                    out.append(raw.charAt(i + 1), color, bold, link, token);
                    i += 2;
                } else {
                    out.append(ch, color, bold, link, token);
                    i++;
                }
                continue;
            }
            if (ch == '\r') {
                i++;
                continue;
            }
            if (ch == '\t') {
                out.append(' ', color, bold, link, token);
                i++;
                continue;
            }
            if (ch == '<') {
                tagMatcher.region(i, n);
                if (tagMatcher.lookingAt()) {
                    boolean closing = !tagMatcher.group(1).isEmpty();
                    String tag = tagMatcher.group(2);
                    String hex = tagMatcher.group(3);
                    int tagColor = tagColor(tag, hex);
                    if (tagColor != 0) {
                        if (!closing) {
                            tags.add(tag);
                            colors.add(color);
                            bolds.add(bold);
                            color = link != null ? color : tagColor;
                            bold = bold || "em".equals(tag) || "hl".equals(tag);
                        } else {
                            int at = tags.lastIndexOf(tag);
                            if (at >= 0) {
                                color = colors.get(at);
                                bold = bolds.get(at);
                                while (tags.size() > at) {
                                    int last = tags.size() - 1;
                                    tags.remove(last);
                                    colors.remove(last);
                                    bolds.remove(last);
                                }
                            }
                        }
                        i = tagMatcher.end();
                        continue;
                    }
                }
                out.append(ch, color, bold, link, token);
                i++;
                continue;
            }
            if (ch == '{') {
                int j = raw.indexOf('}', i + 1);
                if (j < 0) {
                    out.append(ch, color, bold, link, token);
                    i++;
                    continue;
                }
                String inner = raw.substring(i + 1, j);
                int nested = inner.indexOf('{');
                if (nested >= 0) {
                    // 落单的 {：找到的 } 其实属于后面另一个占位符。整段当 token 会把中间的字连同
                    // 那个本来好好的占位符一起吞成一个「?」—— 这个 { 按字面输出，后面的照常解析
                    GuideLog.warnOnce("brace:" + raw, "落单的 {（缺右花括号，要显示花括号请写 \\{）: "
                            + raw.substring(i, Math.min(n, i + 1 + nested + 24)));
                    out.append(ch, color, bold, link, token);
                    i++;
                    continue;
                }
                GuideValues.Resolved r = resolver.placeholder(inner);
                // 每处占位符一个标识：补空格按「这一处展开出的文字」的首尾判断。在链接里时整条链接算一处
                Object tok = token != null ? token : new Object();
                if (!r.stack.isEmpty() && link == null && !r.missing) {
                    Link l = new Link(inner, null, r.stack);
                    out.append(r.text, GuideTheme.ITEM_LINK, bold, l, tok);
                } else {
                    int c = r.missing && link == null ? GuideTheme.MISSING
                            : r.color != 0 && link == null ? r.color : color;
                    out.append(r.text, c, bold, link, tok);
                }
                i = j + 1;
                continue;
            }
            if (ch == '[' && i + 1 < n && raw.charAt(i + 1) == '[' && link == null) {
                int j = raw.indexOf("]]", i + 2);
                if (j >= 0) {
                    String body = raw.substring(i + 2, j);
                    int pipe = body.indexOf('|');
                    String target = (pipe < 0 ? body : body.substring(0, pipe)).trim();
                    String display = pipe < 0 ? null : body.substring(pipe + 1);
                    LinkTarget resolved;
                    if (LINK_TARGET.matcher(target).matches()) {
                        resolved = resolver.link(target);
                    } else {
                        // 大写、三段路径、中间带空格……：按死链处理（下面照正文显示原文），但要留一条日志，
                        // 不然不跑校验脚本的整合包作者 / 翻译者查不到链接为什么点不动
                        GuideLog.warnOnce("linkfmt:" + target, "链接目标格式不对（只能是小写的 分类 或 分类/条目）: [[" + target + "]]");
                        resolved = new LinkTarget(null, target);
                    }
                    Object tok = new Object();
                    if (resolved.entryKey() == null) {
                        // 目标不存在或被条件藏掉时按外层正文显示、不可点：书里不该让人察觉有东西没开
                        if (display == null) {
                            out.append(resolved.title(), color, bold, null, tok);
                        } else {
                            parseInto(display, resolver, color, bold, null, tok, out);
                        }
                        i = j + 2;
                        continue;
                    }
                    Link l = new Link(target, resolved.entryKey());
                    int linkColor = GuideTheme.LINK;
                    if (display == null) {
                        out.append(resolved.title(), linkColor, bold, l, tok);
                    } else {
                        parseInto(display, resolver, linkColor, bold, l, tok, out);
                    }
                    i = j + 2;
                    continue;
                }
            }
            out.append(ch, color, bold, link, token);
            i++;
        }
    }

    private static int tagColor(String tag, @Nullable String hex) {
        if (hex != null) {
            if (!"c".equals(tag)) {
                return 0;
            }
            return 0xFF000000 | Integer.parseInt(hex, 16);
        }
        return switch (tag) {
            case "hl" -> GuideTheme.TAG_HL;
            case "t" -> GuideTheme.TAG_T;
            case "w" -> GuideTheme.TAG_W;
            case "g" -> GuideTheme.TAG_G;
            case "b" -> GuideTheme.TAG_B;
            case "dim" -> GuideTheme.TAG_DIM;
            case "em" -> GuideTheme.TAG_EM;
            // </c> 闭合标签不带颜色；开标签 <c> 缺颜色时按正文色处理（写错也不吞字）
            case "c" -> GuideTheme.BODY;
            default -> 0;
        };
    }

    static List<Span> autoSpace(List<Span> spans) {
        List<Span> out = null;
        for (int i = 0; i < spans.size(); i++) {
            Span cur = spans.get(i);
            if (i > 0) {
                Span prev = spans.get(i - 1);
                if (prev.token != cur.token && needsSpace(prev, cur)) {
                    if (out == null) {
                        out = new ArrayList<>(spans.subList(0, i));
                    }
                    // 空格跟着「普通文字」那一侧的样式走，且不属于任何链接（链接下划线不会多出一截）
                    Span plainSide = prev.token == null ? prev : cur.token == null ? cur : prev;
                    out.add(new Span(" ", plainSide.color, plainSide.bold, null, null));
                }
            }
            if (out != null) {
                out.add(cur);
            }
        }
        return out == null ? spans : out;
    }

    private static boolean needsSpace(Span prev, Span cur) {
        if (prev.text.isEmpty() || cur.text.isEmpty()) {
            return false;
        }
        int a = prev.text.codePointBefore(prev.text.length());
        int b = cur.text.codePointAt(0);
        return prev.token != null && isLatin(a) && isHan(b)
                || cur.token != null && isHan(a) && isLatin(b);
    }

    // 不含全角标点：字母和全角标点之间不空格
    private static boolean isHan(int cp) {
        if (cp < 0x2E80) {
            return false;
        }
        Character.UnicodeScript script = Character.UnicodeScript.of(cp);
        return script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA
                || script == Character.UnicodeScript.KATAKANA || script == Character.UnicodeScript.HANGUL;
    }

    private static boolean isLatin(int cp) {
        return cp < 0x2E80 && Character.isLetterOrDigit(cp);
    }

    private static final class Builder {
        final List<Span> spans = new ArrayList<>();
        final StringBuilder text = new StringBuilder();
        int color;
        boolean bold;
        Link link;
        Object token;

        void append(char ch, int c, boolean b, @Nullable Link l, @Nullable Object t) {
            switchTo(c, b, l, t);
            text.append(ch);
        }

        void append(String s, int c, boolean b, @Nullable Link l, @Nullable Object t) {
            if (s.isEmpty()) {
                return;
            }
            switchTo(c, b, l, t);
            text.append(s);
        }

        private void switchTo(int c, boolean b, @Nullable Link l, @Nullable Object t) {
            if (text.length() > 0 && (c != color || b != bold || l != link || t != token)) {
                flush();
            }
            color = c;
            bold = b;
            link = l;
            token = t;
        }

        void flush() {
            if (text.length() > 0) {
                spans.add(new Span(text.toString(), color, bold, link, token));
                text.setLength(0);
            }
        }
    }
}
