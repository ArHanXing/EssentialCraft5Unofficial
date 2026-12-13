package com.flameforge.essentialcraft5.mixin.registry;

import com.flameforge.essentialcraft5.shim.registries.DeferredHolder;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(MobEffectInstance.class)
abstract class EffectHolderMixin {
    @ModifyVariable(method = "load", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1)
    private static CompoundTag ec5$legacyName(CompoundTag tag) {
        // 数据升级器能转换持续时间和等级，旧模组效果的名称仍在 forge:id。
        if (tag.contains("id", Tag.TAG_STRING) || !tag.contains("forge:id", Tag.TAG_STRING)) {
            return tag;
        }
        CompoundTag named = tag.copy();
        named.putString("id", tag.getString("forge:id"));
        return named;
    }

    @ModifyVariable(method = {
            "<init>(Lnet/minecraft/core/Holder;IIZZZLnet/minecraft/world/effect/MobEffectInstance;)V",
            "is(Lnet/minecraft/core/Holder;)Z"
    }, at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 2)
    private static Holder<MobEffect> ec5$canonicalEffect(Holder<MobEffect> effect) {
        return DeferredHolder.canonical(effect);
    }
}
