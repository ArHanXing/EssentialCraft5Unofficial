package com.flameforge.essentialcraft5.shim.curios.api;

import net.minecraft.world.entity.LivingEntity;

public record SlotContext(String identifier, LivingEntity entity, int index, boolean cosmetic, boolean visible) {
}
