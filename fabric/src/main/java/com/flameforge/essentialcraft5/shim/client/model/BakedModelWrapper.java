package com.flameforge.essentialcraft5.shim.client.model;

import java.util.List;
import java.util.function.Supplier;

import com.flameforge.essentialcraft5.shim.client.ChunkRenderTypeSet;
import com.flameforge.essentialcraft5.shim.client.model.data.ModelData;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

public class BakedModelWrapper<T extends BakedModel> implements BakedModel {
    private static final Direction[] SIDES = { Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH,
            Direction.WEST, Direction.EAST, null };

    protected final T originalModel;

    public BakedModelWrapper(T original) {
        this.originalModel = original;
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                               Supplier<RandomSource> random, RenderContext context) {
        Object attached = view.getBlockEntityRenderData(pos);
        Renderer renderer = RendererAccess.INSTANCE.getRenderer();
        if (!(attached instanceof ModelData data) || data == ModelData.EMPTY || renderer == null) {
            originalModel.emitBlockQuads(view, state, pos, random, context);
            return;
        }

        // 同一格可能既有半透明底材又有镂空花纹，不能按外层方块只选一种材质。
        QuadEmitter emitter = context.getEmitter();
        for (RenderType type : getRenderTypes(state, random.get(), data)) {
            RenderMaterial material = renderer.materialFinder().blendMode(BlendMode.fromRenderLayer(type)).find();
            for (Direction side : SIDES) {
                for (BakedQuad quad : getQuads(state, side, random.get(), data, type)) {
                    emitter.fromVanilla(quad, material, side).emit();
                }
            }
        }
    }

    @Override
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        originalModel.emitItemQuads(stack, random, context);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        return originalModel.getQuads(state, side, random);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType layer) {
        return originalModel.getQuads(state, side, random, data, layer);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        return originalModel.getRenderTypes(state, random, data);
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        return originalModel.getParticleIcon(data);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return originalModel.useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return originalModel.isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return originalModel.usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer() {
        return originalModel.isCustomRenderer();
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return originalModel.getParticleIcon();
    }

    @Override
    public ItemTransforms getTransforms() {
        return originalModel.getTransforms();
    }

    @Override
    public ItemOverrides getOverrides() {
        return originalModel.getOverrides();
    }
}
