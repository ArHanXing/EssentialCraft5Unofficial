package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.extensions.IDimensionSpecialEffectsExtension;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LightTexture.class)
public abstract class LightTextureMixin {
    // 夜视强度第一次读取前，两条光照分支已经汇合。内层是方块光，外层是天空光。
    @ModifyVariable(method = "updateLightTexture", index = 8, at = @At(value = "LOAD", ordinal = 0), require = 1)
    private float ec5$lightmap(float nightVision, float tick, @Local ClientLevel level, @Local(index = 3) float skyDarken,
                               @Local(index = 11) float flicker, @Local(index = 15) float skyLight,
                               @Local(index = 14) int block, @Local(index = 13) int sky, @Local(index = 12) Vector3f rgb) {
        ((IDimensionSpecialEffectsExtension) level.effects()).ec5$adjustLightmapColors(level, tick, skyDarken, flicker, skyLight,
                block, sky, rgb);
        return nightVision;
    }
}
