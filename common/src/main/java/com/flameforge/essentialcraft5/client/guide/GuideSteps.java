package com.flameforge.essentialcraft5.client.guide;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Predicate;

// 不带 @OnlyIn、只用 Gson：界面和 GameTest 走同一份规则，测试守的就是界面里的行为。
// optional 也收条件：有的步骤只在某个开关开着时才是主线必经的（海纳尔之门关着时整章藏掉），只写布尔的话首页总有一边会指错。
public final class GuideSteps {

    private GuideSteps() {}

    // 字符串或数组为按条件可选，写法同 if：条件成立时可选、不成立时必做，判定不了也按不成立（必做）。
    // 只对写了 complete 的条目有意义。
    public record OptionalRule(boolean always, List<String> cond) {

        public static final OptionalRule NEVER = new OptionalRule(false, List.of());
        public static final OptionalRule ALWAYS = new OptionalRule(true, List.of());

        public OptionalRule {
            cond = List.copyOf(cond);
        }

        public boolean conditional() {
            return !always && !cond.isEmpty();
        }

        public boolean test(@Nonnull Predicate<List<String>> test) {
            return always || !cond.isEmpty() && test.test(cond);
        }

        // 字符串 "true" / "false" 按布尔读：手写资源包里常见，当成条件会变成必做，和作者本意正好相反。
        // 数字、对象、空串、空数组报一次问题、按必做读，和旧版 getAsBoolean 一致。
        @Nonnull
        public static OptionalRule parse(@Nullable JsonElement el, @Nonnull Consumer<String> bad) {
            if (el == null || el.isJsonNull()) {
                return NEVER;
            }
            if (el.isJsonPrimitive()) {
                JsonPrimitive p = el.getAsJsonPrimitive();
                if (p.isBoolean()) {
                    return p.getAsBoolean() ? ALWAYS : NEVER;
                }
                if (p.isString()) {
                    String s = p.getAsString().trim();
                    String lower = s.toLowerCase(Locale.ROOT);
                    if (lower.equals("true")) {
                        return ALWAYS;
                    }
                    if (lower.equals("false")) {
                        return NEVER;
                    }
                    if (s.isEmpty()) {
                        bad.accept("optional 是空串，按必做处理");
                        return NEVER;
                    }
                    return new OptionalRule(false, List.of(s));
                }
                bad.accept("optional 要写 true / false 或条件（写法同 if），「" + p + "」按必做处理");
                return NEVER;
            }
            if (el.isJsonArray()) {
                if (el.getAsJsonArray().isEmpty()) {
                    bad.accept("optional 是空数组，按必做处理");
                    return NEVER;
                }
                List<String> cond = GuideConditions.parse(el, () -> { });
                if (cond.contains(GuideConditions.INVALID)) {
                    // 数组里混了对象 / 数组 / null：那一项必然不成立，整组也就不成立 —— 和 if 的处理一样，结果是必做
                    // （数字、布尔这类基本值和 if 一样按字符串读，读出来是不认识的条件，同样不成立）
                    bad.accept("optional 数组里只能写字符串条件，有一项不是，整组按不成立（必做）处理");
                }
                return new OptionalRule(false, cond);
            }
            bad.accept("optional 要写 true / false 或条件（写法同 if），对象按必做处理");
            return NEVER;
        }
    }

    // 必做按当前配置算，同一章在门开、门关时的 y 可以不一样；一步都没有时 total() 为 -1
    public static final class Tally {
        private int required;
        private int requiredDone;
        private int steps;
        private int stepsDone;

        public void reset() {
            required = 0;
            requiredDone = 0;
            steps = 0;
            stepsDone = 0;
        }

        // 全书第一个返回 true 的条目就是下一步
        public boolean add(boolean step, boolean required, boolean done) {
            if (!step) {
                return false;
            }
            steps++;
            if (done) {
                stepsDone++;
            }
            if (!required) {
                return false;
            }
            this.required++;
            if (done) {
                requiredDone++;
            }
            return !done;
        }

        public int required() {
            return required;
        }

        public int requiredDone() {
            return requiredDone;
        }

        public int steps() {
            return steps;
        }

        public int stepsDone() {
            return stepsDone;
        }

        public int total() {
            return required > 0 ? required : steps > 0 ? steps : -1;
        }

        public int doneCount() {
            return required > 0 ? requiredDone : stepsDone;
        }
    }
}
