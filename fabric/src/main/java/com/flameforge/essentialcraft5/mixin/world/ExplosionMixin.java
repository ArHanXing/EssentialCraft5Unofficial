package com.flameforge.essentialcraft5.mixin.world;

import java.util.List;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.level.ExplosionEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Explosion.class)
abstract class ExplosionMixin {
    @Shadow @Final private Level level;

    @ModifyExpressionValue(method = "explode", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"), require = 1)
    private List<Entity> essentialcraft5$detonate(List<Entity> targets) {
        ShimLoading.GAME_BUS.post(new ExplosionEvent.Detonate(level, (Explosion) (Object) this, targets));
        return targets;
    }
}
