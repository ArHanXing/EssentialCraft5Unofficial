package com.flameforge.essentialcraft5.mixin.client;

import java.util.List;
import java.util.Optional;

import com.flameforge.essentialcraft5.shim.client.ForgeHooksClient;
import com.flameforge.essentialcraft5.shim.client.event.ContainerScreenEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
    @Inject(method = "render", require = 1, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderLabels(Lnet/minecraft/client/gui/GuiGraphics;II)V"))
    private void ec5$foreground(GuiGraphics graphics, int x, int y, float tick, CallbackInfo ci) {
        ShimLoading.GAME_BUS.post(new ContainerScreenEvent.Render.Foreground((AbstractContainerScreen<?>) (Object) this, graphics));
    }

    // 容器直接传文字和图片，不经过 GuiGraphics 收物品栈的重载。
    @WrapOperation(method = "renderTooltip", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;II)V"))
    private void ec5$slotTooltip(GuiGraphics graphics, Font font, List<Component> lines, Optional<TooltipComponent> image,
                                 int x, int y, Operation<Void> original, @Local ItemStack stack) {
        ForgeHooksClient.withTooltip(stack, () -> original.call(graphics, font, lines, image, x, y));
    }
}
