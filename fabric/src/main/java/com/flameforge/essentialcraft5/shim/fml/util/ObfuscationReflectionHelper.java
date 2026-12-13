package com.flameforge.essentialcraft5.shim.fml.util;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public final class ObfuscationReflectionHelper {
    private ObfuscationReflectionHelper() {
    }

    // 反射使用的字符串不会随类名重映射，指定声明类和描述符以区分同名重载。
    private static String runtimeName(String name) {
        var mappings = FabricLoader.getInstance().getMappingResolver();
        return switch (name) {
            case "duration" -> mappings.mapFieldName("intermediary", "net.minecraft.class_1293", "field_5895", "I");
            case "attackStrengthTicker" -> mappings.mapFieldName("intermediary", "net.minecraft.class_1309", "field_6273", "I");
            case "DATA_HEALTH_ID" -> mappings.mapFieldName("intermediary", "net.minecraft.class_1309", "field_6247", "Lnet/minecraft/class_2940;");
            case "lastHurt" -> mappings.mapFieldName("intermediary", "net.minecraft.class_1309", "field_6253", "F");
            case "pickupDelay" -> mappings.mapFieldName("intermediary", "net.minecraft.class_1542", "field_7202", "I");
            case "thrower" -> mappings.mapFieldName("intermediary", "net.minecraft.class_1542", "field_7200", "Ljava/util/UUID;");
            case "target" -> mappings.mapFieldName("intermediary", "net.minecraft.class_1542", "field_41893", "Ljava/util/UUID;");
            case "biomeSource" -> mappings.mapFieldName("intermediary", "net.minecraft.class_7869", "field_40901", "Lnet/minecraft/class_1966;");
            case "teleport" -> mappings.mapMethodName("intermediary", "net.minecraft.class_1560", "method_7029", "()Z");
            case "startConverting" -> mappings.mapMethodName("intermediary", "net.minecraft.class_1641", "method_7199", "(Ljava/util/UUID;I)V");
            case "getEquipmentDropChance" -> mappings.mapMethodName("intermediary", "net.minecraft.class_1308", "method_5929", "(Lnet/minecraft/class_1304;)F");
            default -> name;
        };
    }

    public static Field findField(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(runtimeName(name));
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException ex) {
            throw new IllegalArgumentException(owner.getName() + "." + name, ex);
        }
    }

    public static Method findMethod(Class<?> owner, String name, Class<?>... parameters) {
        try {
            Method method = owner.getDeclaredMethod(runtimeName(name), parameters);
            method.setAccessible(true);
            return method;
        } catch (NoSuchMethodException ex) {
            throw new IllegalArgumentException(owner.getName() + "." + name, ex);
        }
    }

    @SuppressWarnings("unchecked")
    public static <T, E> T getPrivateValue(Class<? super E> owner, E target, String name) {
        try {
            return (T) findField(owner, name).get(target);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static <T, E> void setPrivateValue(Class<? super E> owner, E target, T value, String name) {
        try {
            findField(owner, name).set(target, value);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
