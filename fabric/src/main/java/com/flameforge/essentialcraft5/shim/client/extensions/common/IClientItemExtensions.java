package com.flameforge.essentialcraft5.shim.client.extensions.common;

import java.util.function.Consumer;

import com.flameforge.essentialcraft5.shim.core.client.ArmorRendering;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public interface IClientItemExtensions {
    interface Provider {
        void initializeClient(Consumer<IClientItemExtensions> consumer);
    }

    static IClientItemExtensions of(ItemStack stack) {
        return ArmorRendering.extension(stack);
    }

    default HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot,
                                                   HumanoidModel<?> original) {
        return original;
    }

    BlockEntityWithoutLevelRenderer getCustomRenderer();
}
