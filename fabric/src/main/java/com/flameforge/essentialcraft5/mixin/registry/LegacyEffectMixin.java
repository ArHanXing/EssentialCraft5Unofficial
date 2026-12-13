package com.flameforge.essentialcraft5.mixin.registry;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MobEffectInstance.class)
abstract class LegacyEffectMixin {
    @ModifyExpressionValue(method = "load", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/effect/MobEffect;byId(I)Lnet/minecraft/world/effect/MobEffect;"), require = 1)
    private static MobEffect ec5$namedEffect(MobEffect numeric, CompoundTag data) {
        // Forge 给模组效果写的数字 Id 可能为 0，注册名才是原来的效果。
        if (!data.contains("forge:id", Tag.TAG_STRING)) {
            return numeric;
        }
        ResourceLocation name = ResourceLocation.tryParse(data.getString("forge:id"));
        return name == null ? numeric : BuiltInRegistries.MOB_EFFECT.getOptional(name).orElse(null);
    }

    @Inject(method = "save", at = @At("RETURN"), require = 1)
    private void ec5$saveName(CompoundTag tag, CallbackInfoReturnable<CompoundTag> callback) {
        MobEffect effect = ((MobEffectInstance) (Object) this).getEffect();
        ResourceLocation name = BuiltInRegistries.MOB_EFFECT.getKey(effect);
        if (name != null && "essentialcraft5".equals(name.getNamespace())) {
            callback.getReturnValue().putString("forge:id", name.toString());
        }
    }
}
