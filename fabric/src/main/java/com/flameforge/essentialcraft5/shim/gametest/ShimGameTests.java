package com.flameforge.essentialcraft5.shim.gametest;

import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.StructureUtils;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

public final class ShimGameTests {
    private ShimGameTests() {
    }

    public static void register(List<String> names) {
        int initial = GameTestRegistry.getAllTestFunctions().size();
        for (String name : names) {
            try {
                registerClass(Class.forName(name, false, ShimGameTests.class.getClassLoader()));
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("找不到测试类 " + name, e);
            }
        }
        LoggerFactory.getLogger("EssentialCraft5").info("登记测试 {} 条，来自 {} 个类",
                GameTestRegistry.getAllTestFunctions().size() - initial, names.size());
    }

    private static void registerClass(Class<?> owner) {
        String namespace = owner.getAnnotation(GameTestHolder.class).value();
        String suite = owner.getSimpleName().toLowerCase(Locale.ROOT);
        PrefixGameTestTemplate policy = owner.getAnnotation(PrefixGameTestTemplate.class);
        for (Method method : owner.getDeclaredMethods()) {
            GameTest test = method.getAnnotation(GameTest.class);
            BeforeBatch before = method.getAnnotation(BeforeBatch.class);
            AfterBatch after = method.getAnnotation(AfterBatch.class);
            if (test != null) {
                PrefixGameTestTemplate override = method.getAnnotation(PrefixGameTestTemplate.class);
                boolean prefix = override == null ? policy == null || policy.value() : override.value();
                registerTest(method, test, namespace, prefix ? suite + "." : "");
            }
            if (before != null) {
                bindBatch(method, before.batch(), GameTestRegistry.BEFORE_BATCH_FUNCTIONS);
            }
            if (after != null) {
                bindBatch(method, after.batch(), GameTestRegistry.AFTER_BATCH_FUNCTIONS);
            }
            if (method.isAnnotationPresent(GameTestGenerator.class)) {
                Collection<?> tests = (Collection<?>) invoke(method);
                for (Object generated : tests) {
                    GameTestRegistry.getAllTestFunctions().add((TestFunction) generated);
                }
            }
        }
        GameTestRegistry.getAllTestClassNames().add(suite);
    }

    private static void registerTest(Method method, GameTest test, String namespace, String prefix) {
        requireParameter(method, GameTestHelper.class);
        String name = prefix + method.getName().toLowerCase(Locale.ROOT);
        String template = test.template().isEmpty() ? name : prefix + test.template();
        GameTestRegistry.getAllTestFunctions().add(new TestFunction(test.batch(), name, namespace + ":" + template,
                StructureUtils.getRotationForRotationSteps(test.rotationSteps()), test.timeoutTicks(), test.setupTicks(),
                test.required(), test.manualOnly(), test.attempts(), test.requiredSuccesses(), test.skyAccess(),
                helper -> invoke(method, helper)));
    }

    private static void bindBatch(Method method, String batch, Map<String, Consumer<ServerLevel>> handlers) {
        requireParameter(method, ServerLevel.class);
        if (handlers.putIfAbsent(batch, level -> invoke(method, level)) != null) {
            throw new IllegalStateException("测试批次重复登记：" + batch + " " + method);
        }
    }

    private static void requireParameter(Method method, Class<?> type) {
        if (method.getParameterCount() != 1 || method.getParameterTypes()[0] != type) {
            throw new IllegalArgumentException("测试方法的参数应为 " + type.getSimpleName() + "：" + method);
        }
    }

    private static Object invoke(Method method, Object... args) {
        try {
            Object receiver = Modifier.isStatic(method.getModifiers()) ? null
                    : method.getDeclaringClass().getDeclaredConstructor().newInstance();
            return method.invoke(receiver, args);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException failure) {
                throw failure;
            }
            if (e.getCause() instanceof Error failure) {
                throw failure;
            }
            throw new IllegalStateException(method.toString(), e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(method.toString(), e);
        }
    }
}
