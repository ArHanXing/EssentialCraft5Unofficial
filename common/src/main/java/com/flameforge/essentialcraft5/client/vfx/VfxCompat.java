package com.flameforge.essentialcraft5.client.vfx;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

// 只用反射查 net.irisshaders.iris.api.v0.IrisApi，不做依赖，没装就当没有光影包。
// 光影包开着时世界画进它自己的多张缓冲，自带着色器只写第一张颜色缓冲，其余缓冲留下未定义的值，光影包按它们算光照会出黑块、闪烁或整个看不见；
// 所以这时换原版着色器 + 预烘贴图，交给光影包当普通的发光半透明物体。阴影图那一遍一律不画，发光的东西不该投影子。
public final class VfxCompat {

    private static final Logger LOGGER = LoggerFactory.getLogger("EssentialCraft5/Vfx");
    private static final MethodHandle SHADER_PACK_IN_USE;
    private static final MethodHandle SHADOW_PASS;
    private static final Object API;
    private static boolean warned;

    static {
        Object api = null;
        MethodHandle inUse = null;
        MethodHandle shadow = null;
        try {
            Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            api = type.getMethod("getInstance").invoke(null);
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            inUse = lookup.findVirtual(type, "isShaderPackInUse", MethodType.methodType(boolean.class));
            shadow = lookup.findVirtual(type, "isRenderingShadowPass", MethodType.methodType(boolean.class));
            LOGGER.info("[特效] 检测到 Iris / Oculus，光影包开着时换稳妥画法");
        } catch (ClassNotFoundException ignored) {
        } catch (Throwable e) {
            LOGGER.warn("[特效] Iris API 找到了但调不通，按没有光影包处理：{}", e.toString());
            api = null;
            inUse = null;
            shadow = null;
        }
        API = api;
        SHADER_PACK_IN_USE = inUse;
        SHADOW_PASS = shadow;
    }

    private VfxCompat() {
    }

    public static boolean irisPresent() {
        return API != null;
    }

    public static boolean shaderPackInUse() {
        return call(SHADER_PACK_IN_USE);
    }

    public static boolean renderingShadowPass() {
        return call(SHADOW_PASS);
    }

    private static boolean call(MethodHandle handle) {
        if (handle == null) {
            return false;
        }
        try {
            return (boolean) handle.invoke(API);
        } catch (Throwable e) {
            if (!warned) {
                warned = true;
                LOGGER.warn("[特效] 调 Iris API 出错，之后按没有光影包处理：{}", e.toString());
            }
            return false;
        }
    }
}
