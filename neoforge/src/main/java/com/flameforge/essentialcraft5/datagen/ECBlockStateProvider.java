package com.flameforge.essentialcraft5.datagen;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECBlocks;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.model.generators.BlockModelBuilder;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ItemModelBuilder;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.client.model.generators.loaders.ObjModelBuilder;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.minecraft.core.registries.BuiltInRegistries;

// 原作模型用 tools/import_assets.py 导进来，JSON 用 existing，OBJ 用 obj（原作 blockstate 的 "flip-v": true 对应 flipV）。
// 要朝向、多状态的直接在 BlockSpec 的 lambda 里调 BlockStateProvider 的原生方法。
public class ECBlockStateProvider extends BlockStateProvider {

    public ECBlockStateProvider(PackOutput output, ExistingFileHelper files) {
        super(output, EssentialCraft5.MODID, files);
    }

    @Override
    protected void registerStatesAndModels() {
        for (ECBlocks.Entry entry : ECBlocks.entries()) {
            entry.spec().model().generate(this, entry.block().get());
        }
    }

    public String name(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).getPath();
    }

    public ResourceLocation tex(String texture) {
        return texture.contains(":") ? ResourceLocation.parse(texture) : modLoc(texture);
    }

    public void cubeAll(Block block, String texture) {
        simpleBlockWithItem(block, models().cubeAll(name(block), tex(texture)));
    }

    public void existing(Block block, String model) {
        ModelFile file = models().getExistingFile(modLoc("block/" + model));
        simpleBlockWithItem(block, file);
    }

    public void obj(Block block, String objName, String particle) {
        simpleBlockWithItem(block, objModel(name(block), objName, particle));
    }

    public void cross(Block block, String texture) {
        simpleBlock(block, models().cross(name(block), tex(texture)).renderType("cutout"));
        flatBlockItem(block, texture);
    }

    public void tintedCross(Block block, String texture) {
        simpleBlock(block, models().withExistingParent(name(block), mcLoc("block/tinted_cross"))
                .texture("cross", tex(texture))
                .renderType("cutout"));
        flatBlockItem(block, texture);
    }

    public void cactus(Block block, String side, String top, String bottom) {
        simpleBlockWithItem(block, models().withExistingParent(name(block), mcLoc("block/cactus"))
                .texture("side", tex(side))
                .texture("top", tex(top))
                .texture("bottom", tex(bottom))
                .renderType("cutout"));
    }

    // 方块物品的模型都在这里出，不在 ECItemModelProvider 里出：那边只遍历 ECItems，两边写同一个文件会撞
    public ItemModelBuilder flatBlockItem(Block block, String texture) {
        return itemModels().withExistingParent(name(block), mcLoc("item/generated")).texture("layer0", tex(texture));
    }

    public BlockModelBuilder objModel(String modelName, String objName, String particle) {
        return models().getBuilder(modelName)
                .parent(models().getExistingFile(mcLoc("block/block")))
                .customLoader(ObjModelBuilder::begin)
                .modelLocation(modLoc("models/block/" + objName + ".obj"))
                .flipV(true)
                .end()
                .texture("particle", tex(particle));
    }
}
