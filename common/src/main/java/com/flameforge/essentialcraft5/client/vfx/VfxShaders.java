package com.flameforge.essentialcraft5.client.vfx;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// 顶点格式都是 POSITION_COLOR_TEX_LIGHTMAP：UV0 是面片的局部坐标，UV2 借来放模式和参数两个整数。
// RegisterShadersEvent 每次资源包重载都发，编译失败只记日志，ready() 为假时底座自动用稳妥画法。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class VfxShaders {

    private static final Logger LOGGER = LoggerFactory.getLogger("EssentialCraft5/Vfx");
    @Nullable
    private static ShaderInstance vfx;
    @Nullable
    private static ShaderInstance distort;

    private VfxShaders() {
    }

    @Nullable
    public static ShaderInstance vfx() {
        return vfx;
    }

    @Nullable
    public static ShaderInstance distort() {
        return distort;
    }

    public static boolean ready() {
        return vfx != null;
    }

    @SubscribeEvent
    public static void onVfxRegisterShaders(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), EssentialCraft5.id("vfx"),
                    DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP), shader -> vfx = shader);
        } catch (Exception e) {
            vfx = null;
            LOGGER.error("[特效] 主着色器编译失败，改用稳妥画法", e);
        }
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), EssentialCraft5.id("vfx_distort"),
                    DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP), shader -> distort = shader);
        } catch (Exception e) {
            distort = null;
            LOGGER.error("[特效] 扭曲着色器编译失败，不画屏幕扭曲", e);
        }
        VfxAtlas.invalidate();
    }
}
