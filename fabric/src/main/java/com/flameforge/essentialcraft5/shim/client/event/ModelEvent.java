package com.flameforge.essentialcraft5.shim.client.event;

import java.util.Map;
import java.util.Set;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.client.model.geometry.IGeometryLoader;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;

public abstract class ModelEvent extends Event {
    public static ModelResourceLocation standalone(ResourceLocation id) {
        // Fabric 给 addModels 里的额外模型用这个变体，烘焙结果表也按它取。
        return new ModelResourceLocation(id, "fabric_resource");
    }

    public static final class RegisterGeometryLoaders extends ModelEvent {
        private final Map<ResourceLocation, IGeometryLoader<?>> loaders;

        public RegisterGeometryLoaders(Map<ResourceLocation, IGeometryLoader<?>> loaders) {
            this.loaders = loaders;
        }

        public void register(ResourceLocation id, IGeometryLoader<?> loader) {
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

        public void register(ModelResourceLocation model) {
            models.add(model.id());
        }
    }

    public static final class ModifyBakingResult extends ModelEvent {
        private final Map<ModelResourceLocation, BakedModel> models;

        public ModifyBakingResult(Map<ModelResourceLocation, BakedModel> models) {
            this.models = models;
        }

        public Map<ModelResourceLocation, BakedModel> getModels() {
            return models;
        }
    }
}
