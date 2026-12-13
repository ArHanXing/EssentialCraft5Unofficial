package com.flameforge.essentialcraft5.mixin.damage;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Stack;

@Mixin(LivingEntity.class)
public interface LivingEntityDamageAccess {
    @Accessor("damageContainers")
    Stack<DamageContainer> ec5$damageContainers();
}
