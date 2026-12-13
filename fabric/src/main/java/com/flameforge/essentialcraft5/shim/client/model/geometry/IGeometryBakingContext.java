package com.flameforge.essentialcraft5.shim.client.model.geometry;

import com.mojang.math.Transformation;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.Material;
import net.minecraft.resources.ResourceLocation;

public interface IGeometryBakingContext {
    ResourceLocation id();

    BlockModel model();

    boolean isGui3d();

    boolean useBlockLight();

    default String getModelName() {
        return id().toString();
    }

    default Material getMaterial(String name) {
        return model().getMaterial(name);
    }

    default ItemTransforms getTransforms() {
        return model().getTransforms();
    }

    default Transformation getRootTransform() {
        return Transformation.identity();
    }
}
