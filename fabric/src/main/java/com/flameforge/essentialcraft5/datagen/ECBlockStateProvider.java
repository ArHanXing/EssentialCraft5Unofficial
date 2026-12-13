package com.flameforge.essentialcraft5.datagen;

import java.util.function.Function;

import com.flameforge.essentialcraft5.shim.client.model.generators.BlockModelBuilder;
import com.flameforge.essentialcraft5.shim.client.model.generators.BlockModelProvider;
import com.flameforge.essentialcraft5.shim.client.model.generators.ItemModelBuilder;
import com.flameforge.essentialcraft5.shim.client.model.generators.ItemModelProvider;
import com.flameforge.essentialcraft5.shim.client.model.generators.ModelFile;
import com.flameforge.essentialcraft5.shim.client.model.generators.MultiPartBlockStateBuilder;
import com.flameforge.essentialcraft5.shim.client.model.generators.VariantBlockStateBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;

import static com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper.unsupported;

public abstract class ECBlockStateProvider {
    public String name(Block block) {
        throw unsupported();
    }

    public ResourceLocation tex(String texture) {
        throw unsupported();
    }

    public ResourceLocation mcLoc(String path) {
        throw unsupported();
    }

    public ResourceLocation modLoc(String path) {
        throw unsupported();
    }

    public BlockModelProvider models() {
        throw unsupported();
    }

    public ItemModelProvider itemModels() {
        throw unsupported();
    }

    public void cubeAll(Block block, String texture) {
        throw unsupported();
    }

    public void existing(Block block, String model) {
        throw unsupported();
    }

    public void obj(Block block, String name, String particle) {
        throw unsupported();
    }

    public void cross(Block block, String texture) {
        throw unsupported();
    }

    public void tintedCross(Block block, String texture) {
        throw unsupported();
    }

    public void cactus(Block block, String side, String top, String bottom) {
        throw unsupported();
    }

    public ItemModelBuilder flatBlockItem(Block block, String texture) {
        throw unsupported();
    }

    public BlockModelBuilder objModel(String modelName, String objName, String particle) {
        throw unsupported();
    }

    public void simpleBlock(Block block, ModelFile model) {
        throw unsupported();
    }

    public void simpleBlockItem(Block block, ModelFile model) {
        throw unsupported();
    }

    public void simpleBlockWithItem(Block block, ModelFile model) {
        throw unsupported();
    }

    public void fenceBlock(FenceBlock block, ResourceLocation texture) {
        throw unsupported();
    }

    public void horizontalBlock(Block block, ModelFile model) {
        throw unsupported();
    }

    public void directionalBlock(Block block, ModelFile model) {
        throw unsupported();
    }

    public void directionalBlock(Block block, Function<BlockState, ModelFile> model, int angle) {
        throw unsupported();
    }

    public VariantBlockStateBuilder getVariantBuilder(Block block) {
        throw unsupported();
    }

    public MultiPartBlockStateBuilder getMultipartBuilder(Block block) {
        throw unsupported();
    }
}
