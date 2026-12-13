package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.core.damage.DamageHooks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 玩家自己结算伤害，不会进 LivingEntity.actuallyHurt。
@Mixin(Player.class)
public abstract class DamagePlayerMixin {
    // 玩家会在调用父类前滤掉 0 伤害。这里已经过了出生保护和 PvP 判定，难度缩放还没把其他伤害变成 0。
    @Inject(method = "hurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/damagesource/DamageSource;scalesWithDifficulty()Z"))
    private void ec5$zeroRay(DamageSource source, float amount, CallbackInfoReturnable<Boolean> callback) {
        if (amount == 0F && (Object) this instanceof ServerPlayer player) {
            DamageHooks.zeroRay(player, source);
        }
    }

    @ModifyExpressionValue(method = "actuallyHurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;isInvulnerableTo(Lnet/minecraft/world/damagesource/DamageSource;)Z"))
    private boolean ec5$playerBeforeArmor(boolean invulnerable, @Local(argsOnly = true) DamageSource source,
                                          @Local(argsOnly = true) LocalFloatRef amount) {
        if (invulnerable) {
            return true;
        }
        float changed = DamageHooks.beforeArmor((Player) (Object) this, source, amount.get());
        if (changed <= 0F) {
            return true;
        }
        amount.set(changed);
        return false;
    }

    // 玩家记吸收统计时要用事件改过的伤害。
    @ModifyVariable(method = "actuallyHurt", argsOnly = true, require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;setAbsorptionAmount(F)V", ordinal = 0, shift = At.Shift.AFTER))
    private float ec5$playerAfterAbsorption(float amount, DamageSource source) {
        return DamageHooks.afterAbsorption((Player) (Object) this, source, amount);
    }
}
