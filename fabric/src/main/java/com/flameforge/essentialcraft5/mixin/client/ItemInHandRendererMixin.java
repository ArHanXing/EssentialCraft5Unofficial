package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.event.RenderHandEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.core.item.ItemHooks;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Unique private int ec5$lastSelected = -1;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;matches(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z", ordinal = 0), require = 1)
    private boolean ec5$keepMainHand(ItemStack rendered, ItemStack current, Operation<Boolean> original,
                                     @Local LocalPlayer player) {
        int selected = player.getInventory().selected;
        boolean changed = selected != ec5$lastSelected;
        ec5$lastSelected = selected;
        return ItemHooks.keepInHand(rendered, current, changed, original.call(rendered, current));
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;matches(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z", ordinal = 1), require = 1)
    private boolean ec5$keepOffHand(ItemStack rendered, ItemStack current, Operation<Boolean> original) {
        return ItemHooks.keepInHand(rendered, current, false, original.call(rendered, current));
    }

    @WrapWithCondition(method = "renderHandsWithItems", require = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private boolean ec5$renderHand(ItemInHandRenderer renderer, AbstractClientPlayer player, float tick, float pitch,
                                   InteractionHand hand, float swing, ItemStack item, float equip,
                                   PoseStack pose, MultiBufferSource buffers, int light) {
        return !ShimLoading.GAME_BUS.post(new RenderHandEvent(hand)).isCanceled();
    }
}
