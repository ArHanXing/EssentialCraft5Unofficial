package com.flameforge.essentialcraft5.compat.curio;

import net.minecraft.world.entity.LivingEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Optional;

// 有的 Curios 5.14.x 构建在槽位处理器里按格缓存 ICurio，只在 Curios 自己比对出换了物品时清；压制期间比对的是遮罩视图，清不到，
// 解除那一刻会拿旧物品的 ICurio 去 tick 新物品，所以解除时每格清一遍。按名字反射找 invalidateCache(int)，官方 5.14.1 没有就什么都不做
public final class CurioSlotCaches {

    private static final Logger LOGGER = LoggerFactory.getLogger("essentialcraft5/curio_seal");
    private static final String METHOD = "invalidateCache";

    private static final ClassValue<Optional<Method>> INVALIDATE = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            try {
                Method method = type.getMethod(METHOD, int.class);
                if (method.getReturnType() != void.class || Modifier.isStatic(method.getModifiers())) {
                    return Optional.empty();
                }
                return Optional.of(method);
            } catch (NoSuchMethodException | SecurityException e) {
                return Optional.empty();
            }
        }
    };

    /** 调用出过错（版本对不上、方法本身抛异常）以后就不再试，免得每次解除都刷日志 */
    private static volatile boolean broken;

    private CurioSlotCaches() {
    }

    public static void resetAll(LivingEntity entity) {
        if (broken) {
            return;
        }
        CuriosApi.getCuriosInventory(entity).ifPresent(inventory -> {
            for (ICurioStacksHandler handler : inventory.getCurios().values()) {
                int slots = handler.getSlots();
                for (int i = 0; i < slots; i++) {
                    if (!reset(handler, i)) {
                        break;
                    }
                }
            }
        });
    }

    // 参数写成 Object：GameTest 用一个自带同名方法的小类核对「找得到就调、找不到不调」
    public static boolean reset(Object handler, int slot) {
        if (broken || handler == null) {
            return false;
        }
        Optional<Method> method = INVALIDATE.get(handler.getClass());
        if (method.isEmpty()) {
            return false;
        }
        try {
            method.get().invoke(handler, slot);
            return true;
        } catch (IllegalAccessException | InvocationTargetException | RuntimeException e) {
            broken = true;
            LOGGER.warn("Curio Seal Field: could not clear the per-slot cache of {}; skipping from now on", handler.getClass().getName(), e);
            return false;
        }
    }
}
