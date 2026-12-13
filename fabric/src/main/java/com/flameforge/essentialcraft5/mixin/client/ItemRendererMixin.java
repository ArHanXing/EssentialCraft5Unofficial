package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.model.CompositeModel;
import com.flameforge.essentialcraft5.shim.core.client.ItemRendererAccess;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemRenderer.class)
abstract class ItemRendererMixin implements ItemRendererAccess {
    @Shadow @Final private BlockEntityWithoutLevelRenderer blockEntityRenderer;

    @Override
    public BlockEntityWithoutLevelRenderer ec5$builtinRenderer() {
        return blockEntityRenderer;
    }

    // 层叠图标的面已经按底图到外层排列，不能再按相机距离重排。
    @ModifyExpressionValue(method = "render", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemBlockRenderTypes;getRenderType(Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/client/renderer/RenderType;"))
    private RenderType ec5$layerOrder(RenderType original, @Local(argsOnly = true) BakedModel model) {
        return model instanceof CompositeModel.Baked layered ? layered.itemRenderType() : original;
    }
}
