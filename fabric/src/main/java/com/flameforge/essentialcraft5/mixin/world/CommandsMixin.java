package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.CommandEvent;
import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Commands.class)
abstract class CommandsMixin {
    @Inject(method = "performCommand", at = @At("HEAD"), cancellable = true, require = 1)
    private void essentialcraft5$command(ParseResults<CommandSourceStack> results, String command, CallbackInfoReturnable<Integer> cir) {
        if (ShimLoading.GAME_BUS.post(new CommandEvent(results))) {
            cir.setReturnValue(1);
        }
    }
}
