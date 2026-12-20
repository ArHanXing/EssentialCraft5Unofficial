package com.flameforge.essentialcraft5.shim.client;

import com.flameforge.essentialcraft5.client.hoanna.HoannaEffects;
import com.flameforge.essentialcraft5.shim.client.extensions.IDimensionSpecialEffectsExtension;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

public final class DimensionEffectsTest {
    public static void main(String[] args) throws ReflectiveOperationException {
        Set<String> expected = new HashSet<>(Set.of("ec5$renderSky", "ec5$adjustLightmapColors"));
        for (Method hook : IDimensionSpecialEffectsExtension.class.getDeclaredMethods()) {
            if (!hook.isDefault() || !expected.remove(hook.getName())) {
                throw new AssertionError("维度回调的名称或实现不匹配：" + hook);
            }
            Method impl = HoannaEffects.class.getDeclaredMethod(hook.getName(), hook.getParameterTypes());
            if (impl.getReturnType() != hook.getReturnType()) {
                throw new AssertionError("海纳尔维度回调返回类型不匹配：" + impl);
            }
        }
        if (!expected.isEmpty()) {
            throw new AssertionError("缺少维度回调：" + expected);
        }
        for (Method method : HoannaEffects.class.getDeclaredMethods()) {
            if (method.getName().equals("renderSky") || method.getName().equals("adjustLightmapColors")) {
                throw new AssertionError("海纳尔不能同时覆写通用维度回调：" + method);
            }
        }
    }
}
