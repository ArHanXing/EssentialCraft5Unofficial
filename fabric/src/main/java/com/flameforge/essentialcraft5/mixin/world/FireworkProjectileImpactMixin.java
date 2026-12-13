package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.event.ForgeEventFactory;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FireworkRocketEntity.class)
abstract class FireworkProjectileImpactMixin {
    @WrapWithCondition(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/FireworkRocketEntity;onHit(Lnet/minecraft/world/phys/HitResult;)V"), require = 1)
    private boolean ec5$impact(FireworkRocketEntity projectile, HitResult hit) {
        return hit.getType() == HitResult.Type.MISS || !ForgeEventFactory.onProjectileImpact(projectile, hit);
    }
}
