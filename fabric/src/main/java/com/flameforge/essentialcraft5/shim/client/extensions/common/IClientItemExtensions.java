package com.flameforge.essentialcraft5.shim.client.extensions.common;

import java.util.function.Consumer;

import com.flameforge.essentialcraft5.shim.core.client.ArmorRendering;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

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

    default int getDefaultDyeColor(ItemStack stack) {
        return stack.is(ItemTags.DYEABLE) ? 0xFF000000 | DyedItemColor.getOrDefault(stack, DyedItemColor.LEATHER_COLOR) : -1;
    }

    default int getArmorLayerTintColor(ItemStack stack, LivingEntity entity, ArmorMaterial.Layer layer, int index, int fallback) {
        return layer.dyeable() ? fallback : -1;
    }
}
