package com.flameforge.essentialcraft5.compat.curio;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Optional;

import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.shim.curios.api.CuriosApi;
import com.flameforge.essentialcraft5.shim.curios.api.type.inventory.ICurioStacksHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CurioSlotCaches {

    private static final Logger LOGGER = LoggerFactory.getLogger("essentialcraft5/curio_seal");
    private static final String METHOD = "invalidateCache";

    // 只有实现了按格缓存的处理器才会带这个方法。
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

    private static volatile boolean broken;

    private CurioSlotCaches() {
    }

    public static void resetAll(LivingEntity entity) {
        if (entity instanceof Player player) {
            CuriosCompat.invalidate(player);
        }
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
            LOGGER.warn("Curio Seal Field: could not clear the per-slot cache of {}", handler.getClass().getName(), e);
            return false;
        }
    }
}
