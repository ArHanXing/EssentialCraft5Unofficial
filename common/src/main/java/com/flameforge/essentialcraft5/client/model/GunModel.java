package com.flameforge.essentialcraft5.client.model;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.gun.GunMaterials;
import com.flameforge.essentialcraft5.gun.GunParts;
import com.flameforge.essentialcraft5.gun.GunType;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.math.Transformation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.LivingEntity;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

// 部件组合懒烘焙、LRU 缓存，原作每帧每把枪新建一个模型对象；材料表里没有的 id（数据被改过）那一层不画。
// 开镜时不换空模型（原作那样第三人称也看不见枪），只在第一人称取消主手的渲染（client/GunsClientEvents）。
public final class GunModel implements IUnbakedGeometry<GunModel> {

    public static final String LOADER_NAME = "gun";
    public static final String TYPE_KEY = "gun_type";
    public static final int CACHE_SIZE = 256;

    private final GunType type;

    private GunModel(GunType type) {
        this.type = type;
    }

    public static String genericTexture(GunType type) {
        return "item/guns/" + type.id() + "/" + type.id() + "_generic";
    }

    public static ResourceLocation partTexture(GunType type, String part, String id) {
        return EssentialCraft5.id("item/guns/" + type.id() + "/" + part + "/" + id);
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter,
                           ModelState modelState, ItemOverrides overrides) {
        Material generic = context.getMaterial("layer0");
        Transformation rootTransform = context.getRootTransform();
        if (!rootTransform.isIdentity()) {
            modelState = UnbakedGeometryHelper.composeRootTransformIntoModelState(modelState, rootTransform);
        }
        // 物品模型：不按方块打光、GUI 里画成平面（同 Forge 的动态桶模型）
        IGeometryBakingContext itemContext = StandaloneGeometryBakingContext.builder(context).withGui3d(false).withUseBlockLight(false)
                .build(modelName(context));
        LayerBaker layerBaker = new LayerBaker(itemContext, context.getTransforms(), modelState);
        GunOverrides handler = new GunOverrides(type, overrides, layerBaker, generic);
        return layerBaker.bake(List.of(generic), spriteGetter, handler);
    }

    // 不推的话几层的侧边落在同一平面上、顶点却不一样，深度插值有误差，第一人称拿在手上时侧边一条黑一条白地闪。
    // 正面整张的四边形各层顶点相同，推开以后靠深度分先后，结果和原来「后画的盖住先画的」一样。
    // 0.02 像素 = 1/800 格，五层合计 0.1 像素看不出来；20 格外仍大于深度缓冲的精度。
    private static final float LAYER_OFFSET = 0.02F;

    // 元素是 createUnbakedItemElements 刚建的，可以直接改
    static void offsetLayer(List<BlockElement> elements, int layer) {
        float d = layer * LAYER_OFFSET;
        for (BlockElement element : elements) {
            // 正反面（NORTH / SOUTH）和侧边条都占 z 7.5~8.5：一起加厚，侧边和正面之间不留缝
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
            TextureAtlasSprite particle = spriteGetter.apply(layers.get(0));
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

    private record Key(String base, String handle, String device, @Nullable String scope, @Nullable String lens) {

        static Key of(GunType type, GunParts parts) {
            String scope = parts.scope() != null && GunMaterials.scope(type, parts.scope()).isPresent() ? parts.scope() : null;
            String lens = parts.lens() != null && GunMaterials.lens(parts.lens()).isPresent() ? parts.lens() : null;
            return new Key(known(parts.base()), known(parts.handle()), known(parts.device()), scope, lens);
        }

        @Nullable
        private static String known(String body) {
            return GunMaterials.body(body).isPresent() ? body : null;
        }

        /** 底图之后的各层（原作顺序：枪托、握把、机栓、瞄具、透镜） */
        List<Material> layers(GunType type, Material generic) {
            List<Material> layers = new ArrayList<>(6);
            layers.add(generic);
            add(layers, type, "base", base);
            add(layers, type, "handle", handle);
            add(layers, type, "device", device);
            add(layers, type, "scope", scope);
            add(layers, type, "lense", lens);
            return layers;
        }

        private static void add(List<Material> layers, GunType type, String part, @Nullable String id) {
            if (id != null) {
                layers.add(new Material(InventoryMenu.BLOCK_ATLAS, partTexture(type, part, id)));
            }
        }
    }

    // 第一次见到的组合当场烘焙，精灵从已拼好的图集里取；
    // 本该只在渲染线程调，另加了锁，防别的模组在别的线程画物品。
    private static final class GunOverrides extends ItemOverrides {

        private final GunType type;
        private final ItemOverrides nested;
        private final LayerBaker baker;
        private final Material generic;
        private final Map<Key, BakedModel> cache = new LinkedHashMap<>(32, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Key, BakedModel> eldest) {
                return size() > CACHE_SIZE;
            }
        };

        GunOverrides(GunType type, ItemOverrides nested, LayerBaker baker, Material generic) {
            this.type = type;
            this.nested = nested;
            this.baker = baker;
            this.generic = generic;
        }

        @Override
        public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
            BakedModel overridden = nested.resolve(model, stack, level, entity, seed);
            if (overridden != model) {
                return overridden;
            }
            Optional<GunParts> parts = GunParts.read(stack);
            if (parts.isEmpty()) {
                return model;
            }
            Key key = Key.of(type, parts.get());
            synchronized (cache) {
                BakedModel baked = cache.get(key);
                if (baked == null) {
                    baked = baker.bake(key.layers(type, generic), Material::sprite, ItemOverrides.EMPTY);
                    cache.put(key, baked);
                }
                return baked;
            }
        }
    }

    public static final class Loader implements IGeometryLoader<GunModel> {

        public static final Loader INSTANCE = new Loader();

        private Loader() {
        }

        @Override
        public GunModel read(JsonObject json, JsonDeserializationContext context) throws JsonParseException {
            String id = GsonHelper.getAsString(json, TYPE_KEY);
            GunType type = GunType.byId(id);
            if (type == null) {
                throw new JsonParseException("Unknown " + TYPE_KEY + " '" + id + "' in essentialcraft5:gun model");
            }
            return new GunModel(type);
        }
    }
}
