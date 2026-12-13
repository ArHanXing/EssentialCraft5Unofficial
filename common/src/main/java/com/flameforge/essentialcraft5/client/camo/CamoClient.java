package com.flameforge.essentialcraft5.client.camo;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.camo.Camo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

// 按注册名找 ModelResourceLocation 包一层 CamoBakedModel，不用自定义 JSON 加载器，方块本来的模型照常由 datagen 生成；资源重载会重新烘焙，每次都重新包。
// 颜色和模型两个事件都在模组构造之后才发，模块在注册类 init() 里登记就赶得上。
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CamoClient {

    private CamoClient() {
    }

    @SubscribeEvent
    public static void registerOverlayModels(ModelEvent.RegisterAdditional event) {
        for (ResourceLocation model : Camo.overlayModels()) {
            event.register(ModelResourceLocation.standalone(model));
        }
    }

    @SubscribeEvent
    public static void wrapCamoModels(ModelEvent.ModifyBakingResult event) {
        Map<ModelResourceLocation, BakedModel> models = event.getModels();
        // 缺文件的额外模型照样烘焙成一份新的紫黑模型，按对象认不出来，只能直接看文件在不在
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        int wrapped = 0;
        for (Block block : resolve()) {
            BakedModel overlay = null;
            ResourceLocation overlayId = Camo.overlayOf(block);
            if (overlayId != null) {
                overlay = models.get(ModelResourceLocation.standalone(overlayId));
                if (overlay == null || resources.getResource(ModelBakery.MODEL_LISTER.idToFile(overlayId)).isEmpty()) {
                    EssentialCraft5.LOGGER.warn("伪装模型：{} 的花纹模型 {} 没有加载到（文件缺失？），伪装时不叠花纹",
                            BuiltInRegistries.BLOCK.getKey(block), overlayId);
                    overlay = null;
                }
            }
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
                BakedModel original = models.get(location);
                if (original != null && !(original instanceof CamoBakedModel)) {
                    models.put(location, new CamoBakedModel(original, overlay));
                    wrapped++;
                }
            }
        }
        if (wrapped > 0) {
            EssentialCraft5.LOGGER.debug("伪装模型：包了 {} 个方块状态的模型", wrapped);
        }
    }

    @SubscribeEvent
    public static void registerCamoColors(RegisterColorHandlersEvent.Block event) {
        List<Block> blocks = resolve();
        if (!blocks.isEmpty()) {
            Set<Block> camoBlocks = Set.copyOf(blocks);
            event.register((state, level, pos, tintIndex) -> camoColor(camoBlocks, level, pos, tintIndex), blocks.toArray(new Block[0]));
        }
    }

    private static int camoColor(Set<Block> camoBlocks, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, int tintIndex) {
        if (level == null || pos == null) {
            return -1;
        }
        BlockState camo = Camo.camoAt(level, pos);
        if (camo == null || camoBlocks.contains(camo.getBlock())) {
            return -1;
        }
        return Minecraft.getInstance().getBlockColors().getColor(camo, level, pos, tintIndex);
    }

    // 还没注册上的跳过并记日志，通常是那个模块没接线
    private static List<Block> resolve() {
        List<Block> blocks = new ArrayList<>();
        for (Supplier<? extends Block> supplier : Camo.camoBlocks()) {
            try {
                Block block = supplier.get();
                if (block != null && !blocks.contains(block)) {
                    blocks.add(block);
                }
            } catch (RuntimeException e) {
                EssentialCraft5.LOGGER.warn("伪装模型：登记的方块取不到，跳过（{}）", e.toString());
            }
        }
        return blocks;
    }
}
