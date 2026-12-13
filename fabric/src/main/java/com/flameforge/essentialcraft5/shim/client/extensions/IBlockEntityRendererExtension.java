package com.flameforge.essentialcraft5.shim.client.extensions;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

public interface IBlockEntityRendererExtension<T extends BlockEntity> {
    default AABB getRenderBoundingBox(T block) {
        return new AABB(block.getBlockPos());
    }
}
