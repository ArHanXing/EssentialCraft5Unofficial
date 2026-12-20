package com.flameforge.essentialcraft5.shim.common;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.LivingEntity;

import java.lang.reflect.Method;

public final class PortingLibCures {
    private PortingLibCures() {
    }

    public static boolean isLoaded() {
        return FabricLoader.getInstance().isModLoaded("porting_lib_entity");
    }

    // 解药按对象身份匹配。交给实例所属的库处理，保留实例修改和移除事件。
    public static boolean remove(LivingEntity entity, EffectCure cure) {
        try {
            return (boolean) Api.REMOVE.invoke(entity, resolve(cure));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot remove effects with " + cure.name(), e);
        }
    }

    public static Object resolve(EffectCure cure) {
        try {
            return Api.GET.invoke(null, cure.name());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot resolve cure " + cure.name(), e);
        }
    }

    private static final class Api {
        static final Method GET;
        static final Method REMOVE;

        static {
            try {
                Class<?> type = Class.forName("io.github.fabricators_of_create.porting_lib.entity.EffectCure");
                GET = type.getMethod("get", String.class);
                REMOVE = LivingEntity.class.getMethod("removeEffectsCuredBy", type);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot bind effect cures", e);
            }
        }
    }
}
