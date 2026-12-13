package com.flameforge.essentialcraft5.mixin.damage;

import com.flameforge.essentialcraft5.event.damage.ECDamageHooks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Player.actuallyHurt 整段重写、不调父类，要单独注入一次
@Mixin(Player.class)
public abstract class PlayerDamageMixin {
    @ModifyExpressionValue(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;isInvulnerableTo(Lnet/minecraft/world/damagesource/DamageSource;)Z"))
    private boolean ec5$fireHurt(boolean invulnerable, @Local(argsOnly = true) DamageSource source) {
        return invulnerable || ECDamageHooks.fireHurt((Player) (Object) this, source);
    }
}
