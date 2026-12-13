package com.flameforge.essentialcraft5.shim.core.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

import com.flameforge.essentialcraft5.shim.client.model.geometry.IGeometryLoader;
import com.flameforge.essentialcraft5.shim.client.model.geometry.IUnbakedGeometry;
import com.flameforge.essentialcraft5.shim.client.model.geometry.StandaloneGeometryBakingContext;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.core.wire.client.ClientEvents;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class GeometryModels {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeometryModels.class);
    private static final FileToIdConverter MODELS = FileToIdConverter.json("models");
    private static final Gson GSON = new Gson();
    private static final AtomicBoolean WARNED_RENDERER = new AtomicBoolean();

    private GeometryModels() {}

    public static void register() {
        PreparableModelLoadingPlugin.register((manager, executor) ->
                CompletableFuture.supplyAsync(() -> load(manager), executor), GeometryModels::attach);
    }

    private static void attach(Map<ResourceLocation, Loaded> models, ModelLoadingPlugin.Context context) {
        if (!RendererAccess.INSTANCE.hasRenderer() && WARNED_RENDERER.compareAndSet(false, true)) {
            LOGGER.warn("未检测到 Fabric 渲染接口实现，拟态方块只能显示原贴图。使用 Sodium 0.5 时请同时安装匹配的 Indium。");
        }
        // 父模型解析要求拿到 BlockModel。等整条链的贴图和显示变换就绪，才换成自己的烘焙器。
        Map<UnbakedModel, UnbakedModel> byModel = new IdentityHashMap<>();
        models.values().forEach(model -> byModel.put(model.base(), model));
        context.resolveModel().register(request -> {
            Loaded model = models.get(request.id());
            return model == null ? null : model.base();
        });
        context.modifyModelBeforeBake().register((model, request) -> byModel.getOrDefault(model, model));
    }

    private static Map<ResourceLocation, Loaded> load(ResourceManager manager) {
        Map<ResourceLocation, Loaded> models = new HashMap<>();
        Map<ResourceLocation, Child> children = new HashMap<>();
        manager.listResources("models", file -> file.getNamespace().equals(ShimLoading.MOD_ID)
                && file.getPath().endsWith(".json")).forEach((file, resource) -> {
            ResourceLocation id = MODELS.fileToId(file);
            try (BufferedReader reader = resource.openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                if (json.has("loader")) {
                    IUnbakedGeometry<?> geometry = readGeometry(manager, json);
                    if (geometry != null) {
                        models.put(id, loadModel(id, json, geometry));
                    }
                } else if (json.has("parent") && !json.has("elements")) {
                    ResourceLocation parent = new ResourceLocation(json.get("parent").getAsString());
                    if (parent.getNamespace().equals(ShimLoading.MOD_ID)) {
                        children.put(id, new Child(parent, json));
                    }
                }
            } catch (IOException | RuntimeException e) {
                LOGGER.error("无法读取模型 {}", id, e);
            }
        });
        children.forEach((id, child) -> {
            ResourceLocation parent = child.parent();
            Set<ResourceLocation> seen = new HashSet<>();
            while (children.containsKey(parent) && seen.add(parent)) {
                parent = children.get(parent).parent();
            }
            Loaded root = models.get(parent);
            if (root != null) {
                try {
                    models.put(id, loadModel(id, child.json(), root.geometry()));
                } catch (RuntimeException e) {
                    LOGGER.error("无法读取模型 {}，父模型 {}", id, parent, e);
                }
            }
        });
        return models;
    }

    private static IUnbakedGeometry<?> readGeometry(ResourceManager manager, JsonObject json) throws IOException {
        String loaderId = json.get("loader").getAsString();
        if (ObjDefinition.supports(loaderId)) {
            ObjDefinition definition = ObjDefinition.read(json);
            return new ObjGeometry(definition, ObjMesh.read(definition, id -> manager.openAsReader(new ResourceLocation(id))));
        }
        IGeometryLoader<?> loader = ClientEvents.geometryLoader(new ResourceLocation(loaderId));
        if (loader == null) {
            return null;
        }
        if (loader.read(json, GSON::fromJson) instanceof IUnbakedGeometry<?> geometry) {
            return geometry;
        }
        throw new IllegalArgumentException("模型加载器没有返回可烘焙的几何体 " + loaderId);
    }

    private static Loaded loadModel(ResourceLocation id, JsonObject json, IUnbakedGeometry<?> geometry) {
        if (json.has("parent")) {
            String parent = json.get("parent").getAsString();
            // 只借用原版的手持变换。烘焙前已经替换模型，不会再走自动生成物品的分支。
            if ("forge:item/default-tool".equals(parent) || "neoforge:item/default-tool".equals(parent)) {
                json.addProperty("parent", "minecraft:item/handheld");
            }
        }
        BlockModel base = BlockModel.fromString(json.toString());
        base.name = id.toString();
        return new Loaded(id, base, geometry);
    }

    private record Child(ResourceLocation parent, JsonObject json) {}

    private record Loaded(ResourceLocation id, BlockModel base, IUnbakedGeometry<?> geometry) implements UnbakedModel {
        @Override
        public Collection<ResourceLocation> getDependencies() {
            return base.getDependencies();
        }

        @Override
        public void resolveParents(Function<ResourceLocation, UnbakedModel> resolver) {
            base.resolveParents(resolver);
        }

        @Override
        public BakedModel bake(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites,
                               ModelState state, ResourceLocation location) {
            var context = new StandaloneGeometryBakingContext(id, base, true, base.getGuiLight().lightLikeBlock());
            ItemOverrides overrides = base.getOverrides().isEmpty() ? ItemOverrides.EMPTY
                    : new ItemOverrides(baker, base, base.getOverrides());
            return geometry.bake(context, baker, sprites, state, overrides, id);
        }
    }
}
