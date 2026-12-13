package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.event.EventHooks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Projectile.class)
abstract class ProjectileImpactMixin {
    // 穿透箭在同一刻会反复找目标，跳过的实体不能立刻再次命中。
    @Unique private IntSet ec5$ignoredHits;

    @Inject(method = "tick", at = @At("HEAD"), require = 1)
    private void ec5$clearIgnored(CallbackInfo ci) {
        if (ec5$ignoredHits != null) {
            ec5$ignoredHits.clear();
        }
    }

    @ModifyReturnValue(method = "canHitEntity", at = @At("RETURN"), require = 1)
    private boolean ec5$canHit(boolean allowed, Entity target) {
        return allowed && (ec5$ignoredHits == null || !ec5$ignoredHits.contains(target.getId()));
    }

    @Inject(method = "hitTargetOrDeflectSelf", at = @At("HEAD"), cancellable = true, require = 1)
    private void ec5$impact(HitResult hit, CallbackInfoReturnable<ProjectileDeflection> cir) {
        Projectile projectile = (Projectile) (Object) this;
        if (hit.getType() == HitResult.Type.MISS || !EventHooks.onProjectileImpact(projectile, hit)) {
            return;
        }
        if (projectile instanceof AbstractArrow && hit instanceof EntityHitResult target) {
            if (ec5$ignoredHits == null) {
                ec5$ignoredHits = new IntOpenHashSet();
            }
            ec5$ignoredHits.add(target.getEntity().getId());
        }
        cir.setReturnValue(ProjectileDeflection.NONE);
    }
}
