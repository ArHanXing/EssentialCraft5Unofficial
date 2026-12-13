package com.flameforge.essentialcraft5.shim.client.event;

import java.util.Map;
import java.util.Set;

import com.flameforge.essentialcraft5.shim.client.model.geometry.IGeometryLoader;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.resources.ResourceLocation;

public abstract class ModelEvent extends Event {
    public static final class RegisterGeometryLoaders extends ModelEvent {
        private final Map<ResourceLocation, IGeometryLoader<?>> loaders;

        public RegisterGeometryLoaders(Map<ResourceLocation, IGeometryLoader<?>> loaders) {
            this.loaders = loaders;
        }

        public void register(String name, IGeometryLoader<?> loader) {
            ResourceLocation id = new ResourceLocation(ShimLoading.MOD_ID, name);
            if (loaders.putIfAbsent(id, loader) != null) {
                throw new IllegalArgumentException("模型加载器重复登记 " + id);
            }
        }
    }

    public static final class RegisterAdditional extends ModelEvent {
        private final Set<ResourceLocation> models;

        public RegisterAdditional(Set<ResourceLocation> models) {
            this.models = models;
        }

        public void register(ResourceLocation model) {
            models.add(model);
        }
    }

    public static final class ModifyBakingResult extends ModelEvent {
        private final Map<ResourceLocation, BakedModel> models;
        private final ModelBakery bakery;

        public ModifyBakingResult(Map<ResourceLocation, BakedModel> models, ModelBakery bakery) {
            this.models = models;
            this.bakery = bakery;
        }

        public Map<ResourceLocation, BakedModel> getModels() {
            return models;
        }

        public ModelBakery getModelBakery() {
            return bakery;
        }
    }
}
