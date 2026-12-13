package com.flameforge.essentialcraft5.mixin.client;

import java.util.List;
import java.util.Optional;

import com.flameforge.essentialcraft5.shim.client.ForgeHooksClient;
import com.flameforge.essentialcraft5.shim.client.IItemDecorator;
import com.flameforge.essentialcraft5.shim.core.wire.client.ClientEvents;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsMixin {
    @Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
            at = @At("TAIL"), require = 1)
    private void ec5$decorate(Font font, ItemStack stack, int x, int y, String label, CallbackInfo ci) {
        GuiGraphics graphics = (GuiGraphics) (Object) this;
        for (IItemDecorator decorator : ClientEvents.decorators(stack.getItem())) {
            if (decorator.render(graphics, font, stack, x, y)) {
                RenderSystem.enableDepthTest();
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            }
        }
    }

    @WrapOperation(method = "renderTooltip(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V",
            require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;II)V"))
    private void ec5$itemTooltip(GuiGraphics graphics, Font font, List<Component> lines, Optional<TooltipComponent> image,
                                 int x, int y, Operation<Void> original, @Local(argsOnly = true) ItemStack stack) {
        ForgeHooksClient.withTooltip(stack, () -> original.call(graphics, font, lines, image, x, y));
    }

    @ModifyArg(method = "renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;II)V",
            index = 1, require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;renderTooltipInternal(Lnet/minecraft/client/gui/Font;Ljava/util/List;IILnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;)V"))
    private List<ClientTooltipComponent> ec5$components(List<ClientTooltipComponent> original,
            @Local(argsOnly = true) Font font, @Local(argsOnly = true) List<Component> lines,
            @Local(argsOnly = true) Optional<TooltipComponent> image, @Local(argsOnly = true, ordinal = 0) int x) {
        return ForgeHooksClient.itemTooltip(original, lines, image, x, ((GuiGraphics) (Object) this).guiWidth(), font);
    }
}
