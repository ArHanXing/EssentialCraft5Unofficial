package com.flameforge.essentialcraft5.client.model;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.ember.ForgedSwordData;
import com.flameforge.essentialcraft5.item.ember.ForgedSwordData.Element;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.math.Transformation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;
import net.neoforged.neoforge.client.RenderTypeGroup;
import net.neoforged.neoforge.client.model.CompositeModel;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import net.neoforged.neoforge.client.model.geometry.StandaloneGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

// 复合刀身和剑柄有 37 个像素重叠，每层不往外推开的话侧边落在同一平面，第一人称一条黑一条白地闪，做法同 GunModel.offsetLayer。
// 25 种组合在烘焙时一次烘好，资源重载时随模型一起重烘。
public final class ForgedSwordModel implements IUnbakedGeometry<ForgedSwordModel> {

    public static final String LOADER_NAME = "forged_sword";
    public static final String WHOLE_SWORD = "item/tools/elementalsword";
    // 0.02 像素 = 1/800 格，看不出来；理由见 GunModel.offsetLayer
    private static final float LAYER_OFFSET = 0.02F;

    private ForgedSwordModel() {
    }

    public static ResourceLocation layerTexture(Element element, boolean blade) {
        if (element == Element.COMBINED) {
            return EssentialCraft5.id(WHOLE_SWORD);
        }
        return EssentialCraft5.id("item/modular/" + (blade ? "pa_" : "sa_") + element.layer());
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter,
                           ModelState modelState, ItemOverrides overrides) {
        Transformation rootTransform = context.getRootTransform();
        if (!rootTransform.isIdentity()) {
            modelState = UnbakedGeometryHelper.composeRootTransformIntoModelState(modelState, rootTransform);
        }
        // 物品模型：不按方块打光、GUI 里画成平面（同 Forge 的动态桶模型、枪的模型）
        IGeometryBakingContext itemContext = StandaloneGeometryBakingContext.builder(context).withGui3d(false).withUseBlockLight(false)
                .build(modelName(context));
        LayerBaker layerBaker = new LayerBaker(itemContext, context.getTransforms(), modelState);
        Map<String, BakedModel> variants = new HashMap<>();
        for (Element bottom : Element.values()) {
            for (Element top : Element.values()) {
                variants.put(ForgedSwordData.modelKey(bottom, top), layerBaker.bake(layers(bottom, top), spriteGetter, ItemOverrides.EMPTY));
            }
        }
        return layerBaker.bake(layers(Element.COMBINED, Element.COMBINED), spriteGetter, new SwordOverrides(overrides, variants));
    }

    private static List<Material> layers(Element bottom, Element top) {
        List<Material> layers = new ArrayList<>(2);
        layers.add(new Material(InventoryMenu.BLOCK_ATLAS, layerTexture(bottom, true)));
        if (bottom != Element.COMBINED || top != Element.COMBINED) {
            layers.add(new Material(InventoryMenu.BLOCK_ATLAS, layerTexture(top, false)));
        }
        return layers;
    }

    // 元素是 createUnbakedItemElements 刚建的，可以直接改
    static void offsetLayer(List<BlockElement> elements, int layer) {
        float d = layer * LAYER_OFFSET;
        for (BlockElement element : elements) {
            element.from.z -= d;
            element.to.z += d;
            for (Direction direction : element.faces.keySet()) {
                if (direction.getAxis() != Direction.Axis.Z) {
                    element.from.add(direction.getStepX() * d, direction.getStepY() * d, 0F);
                    element.to.add(direction.getStepX() * d, direction.getStepY() * d, 0F);
                }
            }
        }
    }

    private static ResourceLocation modelName(IGeometryBakingContext context) {
        ResourceLocation name = ResourceLocation.tryParse(context.getModelName());
        return name != null ? name : EssentialCraft5.id(LOADER_NAME);
    }

    private record LayerBaker(IGeometryBakingContext context, ItemTransforms transforms, ModelState modelState) {

        private static final RenderTypeGroup RENDER_TYPES = new RenderTypeGroup(RenderType.translucent(), NeoForgeRenderTypes.ITEM_UNSORTED_TRANSLUCENT.get());

        BakedModel bake(List<Material> layers, Function<Material, TextureAtlasSprite> spriteGetter, ItemOverrides overrides) {
            TextureAtlasSprite particle = spriteGetter.apply(new Material(InventoryMenu.BLOCK_ATLAS, EssentialCraft5.id(WHOLE_SWORD)));
            CompositeModel.Baked.Builder builder = CompositeModel.Baked.builder(context, particle, overrides, transforms);
            for (int i = 0; i < layers.size(); i++) {
                TextureAtlasSprite sprite = spriteGetter.apply(layers.get(i));
                List<BlockElement> elements = UnbakedGeometryHelper.createUnbakedItemElements(i, sprite);
                if (i > 0) {
                    offsetLayer(elements, i);
                }
                List<BakedQuad> quads = UnbakedGeometryHelper.bakeElements(elements, material -> sprite, modelState);
                builder.addQuads(RENDER_TYPES, quads);
            }
            builder.setParticle(particle);
            return builder.build();
        }
    }

    private static final class SwordOverrides extends ItemOverrides {

        private final ItemOverrides nested;
        private final Map<String, BakedModel> variants;

        SwordOverrides(ItemOverrides nested, Map<String, BakedModel> variants) {
            this.nested = nested;
            this.variants = variants;
        }

        @Override
        public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
            BakedModel overridden = nested.resolve(model, stack, level, entity, seed);
            if (overridden != model) {
                return overridden;
            }
            BakedModel variant = variants.get(ForgedSwordData.modelKey(stack));
            return variant != null ? variant : model;
        }
    }

    public static final class Loader implements IGeometryLoader<ForgedSwordModel> {

        public static final Loader INSTANCE = new Loader();

        private Loader() {
        }

        @Override
        public ForgedSwordModel read(JsonObject json, JsonDeserializationContext context) throws JsonParseException {
            return new ForgedSwordModel();
        }
    }
}
