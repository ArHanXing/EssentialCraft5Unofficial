package com.flameforge.essentialcraft5.mixin.world;

import java.util.function.BiConsumer;

import com.flameforge.essentialcraft5.shim.common.extensions.IItemStackExtension;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
abstract class ItemAttributesMixin implements IItemStackExtension {
    // 组件和默认修饰符只走其中一个分支，附魔仍由原版在最后处理。
    @WrapOperation(method = "forEachModifier(Lnet/minecraft/world/entity/EquipmentSlotGroup;Ljava/util/function/BiConsumer;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/component/ItemAttributeModifiers;forEach(Lnet/minecraft/world/entity/EquipmentSlotGroup;Ljava/util/function/BiConsumer;)V"), require = 1)
    private void essentialcraft5$group(ItemAttributeModifiers base, EquipmentSlotGroup group,
                                      BiConsumer<Holder<Attribute>, AttributeModifier> consumer, Operation<Void> original) {
        original.call(getAttributeModifiers(), group, consumer);
    }

    @WrapOperation(method = "forEachModifier(Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/component/ItemAttributeModifiers;forEach(Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V"), require = 1)
    private void essentialcraft5$slot(ItemAttributeModifiers base, EquipmentSlot slot,
                                     BiConsumer<Holder<Attribute>, AttributeModifier> consumer, Operation<Void> original) {
        original.call(getAttributeModifiers(), slot, consumer);
    }
}
