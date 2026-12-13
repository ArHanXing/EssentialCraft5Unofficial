package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.event.damage.ECDamageHooks;
import com.flameforge.essentialcraft5.shim.common.damagesource.DamageContainer;
import com.flameforge.essentialcraft5.shim.core.damage.DamageHooks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class DamagePlayerMixin {
    @Inject(method = "actuallyHurt", require = 1, at = @At("HEAD"))
    private void ec5$playerEnter(DamageSource source, float amount, CallbackInfo callback) {
        DamageHooks.enter((Player) (Object) this, amount);
    }

    @ModifyArg(method = "actuallyHurt", index = 1, require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getDamageAfterArmorAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float ec5$playerArmorInput(float amount) {
        return DamageHooks.armorInput((Player) (Object) this, amount);
    }

    @ModifyExpressionValue(method = "actuallyHurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getDamageAfterArmorAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float ec5$playerAfterArmor(float amount) {
        DamageHooks.afterArmor((Player) (Object) this, amount);
        return amount;
    }

    @ModifyExpressionValue(method = "actuallyHurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float ec5$playerBeforeAbsorption(float amount, @Share("post") LocalRef<DamageContainer> post) {
        Player entity = (Player) (Object) this;
        DamageContainer hit = ECDamageHooks.current(entity);
        if (hit == null) {
            return amount;
        }
        post.set(hit);
        return DamageHooks.beforeAbsorption(entity, hit, amount);
    }

    @Inject(method = "actuallyHurt", require = 1, at = @At("RETURN"))
    private void ec5$playerLeave(DamageSource source, float amount, CallbackInfo callback,
                                  @Share("post") LocalRef<DamageContainer> post) {
        DamageHooks.finish((Player) (Object) this, post.get());
    }
}
