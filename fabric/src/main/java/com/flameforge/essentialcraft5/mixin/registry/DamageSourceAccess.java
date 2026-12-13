package com.flameforge.essentialcraft5.mixin.registry;

import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(DamageSource.class)
public interface DamageSourceAccess {
    @Invoker("<init>")
    static DamageSource ec5$create(Holder<DamageType> type, Entity direct, Entity cause, Vec3 position) {
        throw new AssertionError();
    }
}
