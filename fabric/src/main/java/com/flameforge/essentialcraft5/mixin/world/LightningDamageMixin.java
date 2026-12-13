package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.world.LightningDamage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(Entity.class)
abstract class LightningDamageMixin {
    @ModifyConstant(method = "thunderHit", constant = @Constant(floatValue = 5.0F), require = 1)
    private float ec5$strikeDamage(float original, ServerLevel level, LightningBolt bolt) {
        return LightningDamage.amount(bolt, original);
    }
}
