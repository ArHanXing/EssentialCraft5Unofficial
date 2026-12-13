package com.flameforge.essentialcraft5.shim.client.model.geometry;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import com.mojang.math.Transformation;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.resources.ResourceLocation;

public final class UnbakedGeometryHelper {
    private static final ItemModelGenerator LAYERS = new ItemModelGenerator();
    private static final FaceBakery FACES = new FaceBakery();

    private UnbakedGeometryHelper() {}

    public static List<BlockElement> createUnbakedItemElements(int layer, SpriteContents sprite) {
        return LAYERS.processFrames(layer, "layer" + layer, sprite);
    }

    public static List<BakedQuad> bakeElements(List<BlockElement> elements, Function<String, TextureAtlasSprite> sprites,
                                              ModelState state, ResourceLocation id) {
        List<BakedQuad> quads = new ArrayList<>();
        for (BlockElement element : elements) {
            element.faces.forEach((side, face) -> quads.add(FACES.bakeQuad(element.from, element.to, face,
                    sprites.apply(face.texture), side, state, element.rotation, element.shade, id)));
        }
        return quads;
    }

    public static ModelState composeRootTransformIntoModelState(ModelState state, Transformation root) {
        Transformation rotation = state.getRotation().compose(root);
        return new ModelState() {
            @Override
            public Transformation getRotation() {
                return rotation;
            }

            @Override
            public boolean isUvLocked() {
                return state.isUvLocked();
            }
        };
    }
}
