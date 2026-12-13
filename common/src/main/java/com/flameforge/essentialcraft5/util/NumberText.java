package com.flameforge.essentialcraft5.util;

import javax.annotation.Nullable;

// 分隔符由调用方给，手册取界面语言键 guide.essentialcraft5.ui.fmt.group_sep；不按客户端语言代码判断：
// 手册内容会按分类回退到别的语言，跟着界面文字走才和正文一致。
// 不带 @OnlyIn，GameTest 服务器上直接测。
public final class NumberText {

    private NumberText() {
    }

    public static String group(@Nullable String plain, @Nullable String sep) {
        if (plain == null || sep == null || sep.isEmpty()) {
            return plain;
        }
        int start = 0;
        if (!plain.isEmpty() && (plain.charAt(0) == '-' || plain.charAt(0) == '+')) {
            start = 1;
        }
        int end = start;
        while (end < plain.length() && plain.charAt(end) >= '0' && plain.charAt(end) <= '9') {
            end++;
        }
        int digits = end - start;
        if (digits < 4) {
            return plain;
        }
        StringBuilder sb = new StringBuilder(plain.length() + (digits - 1) / 3 * sep.length());
        sb.append(plain, 0, start);
        int head = digits % 3 == 0 ? 3 : digits % 3;
        sb.append(plain, start, start + head);
        for (int i = start + head; i < end; i += 3) {
            sb.append(sep).append(plain, i, i + 3);
        }
        sb.append(plain, end, plain.length());
        return sb.toString();
    }
}
