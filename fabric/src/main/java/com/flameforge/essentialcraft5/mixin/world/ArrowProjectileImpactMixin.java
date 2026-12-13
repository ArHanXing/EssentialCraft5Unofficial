package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.event.ForgeEventFactory;
import com.flameforge.essentialcraft5.shim.event.entity.ProjectileImpactEvent.ImpactResult;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractArrow.class)
abstract class ArrowProjectileImpactMixin {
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

    @WrapWithCondition(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/AbstractArrow;onHit(Lnet/minecraft/world/phys/HitResult;)V"), require = 1)
    private boolean ec5$impact(AbstractArrow arrow, HitResult hit) {
        ImpactResult result = ForgeEventFactory.onProjectileImpactResult(arrow, hit);
        if (result == ImpactResult.SKIP_ENTITY) {
            if (hit instanceof EntityHitResult target) {
                if (ec5$ignoredHits == null) {
                    ec5$ignoredHits = new IntOpenHashSet();
                }
                ec5$ignoredHits.add(target.getEntity().getId());
            }
            return false;
        }
        if (result == ImpactResult.STOP_AT_CURRENT_NO_DAMAGE) {
            arrow.discard();
            return false;
        }
        if (result == ImpactResult.STOP_AT_CURRENT) {
            arrow.setPierceLevel((byte) 0);
        }
        return true;
    }
}
