package com.flameforge.essentialcraft5.shim.eventbus.api;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

public class Event {
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    public @interface HasResult {
    }

    public enum Result {
        DENY,
        DEFAULT,
        ALLOW
    }

    // 子类不用再标一次，父类标了就算
    private static final ClassValue<boolean[]> TRAITS = new ClassValue<>() {
        @Override
        protected boolean[] computeValue(Class<?> type) {
            boolean cancelable = false;
            boolean result = false;
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                cancelable |= c.isAnnotationPresent(Cancelable.class);
                result |= c.isAnnotationPresent(HasResult.class);
            }
            return new boolean[] {cancelable, result};
        }
    };

    private boolean canceled;
    private Result result = Result.DEFAULT;

    public Event() {
    }

    public boolean isCancelable() {
        return TRAITS.get(getClass())[0];
    }

    public boolean isCanceled() {
        return canceled;
    }

    public void setCanceled(boolean cancel) {
        if (!isCancelable()) {
            throw new UnsupportedOperationException("Attempted to call Event#setCanceled() on a non-cancelable event of type: "
                    + getClass().getCanonicalName());
        }
        canceled = cancel;
    }

    public boolean hasResult() {
        return TRAITS.get(getClass())[1];
    }

    public Result getResult() {
        return result;
    }

    public void setResult(Result value) {
        result = value;
    }
}
