package com.flameforge.essentialcraft5.shim.core.model;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BlockLayers {
    private static final Logger LOGGER = LoggerFactory.getLogger(BlockLayers.class);

    private BlockLayers() {}

    public static void register() {
        // 此时 Iris 还没有创建材质表，只登记本模组声明的渲染层，不能提前查询区块渲染器。
        var mod = FabricLoader.getInstance().getModContainer(ShimLoading.MOD_ID).orElseThrow();
        var table = new BlockLayerTable(ShimLoading.MOD_ID, mod.getRootPaths(), LOGGER::warn);
        table.load().forEach((name, layer) -> {
            ResourceLocation id = ResourceLocation.tryParse(name);
            if (id == null || !ShimLoading.MOD_ID.equals(id.getNamespace()) || !BuiltInRegistries.BLOCK.containsKey(id)) {
                LOGGER.warn("渲染层对应的方块不存在 {}", name);
                return;
            }
            Block block = BuiltInRegistries.BLOCK.get(id);
            if (block == Blocks.AIR || !id.equals(BuiltInRegistries.BLOCK.getKey(block))) {
                return;
            }
            RenderType type = switch (layer) {
                case CUTOUT -> RenderType.cutout();
                case CUTOUT_MIPPED -> RenderType.cutoutMipped();
                case TRANSLUCENT -> RenderType.translucent();
                case SOLID -> RenderType.solid();
            };
            BlockRenderLayerMap.INSTANCE.putBlock(block, type);
        });
    }
}
