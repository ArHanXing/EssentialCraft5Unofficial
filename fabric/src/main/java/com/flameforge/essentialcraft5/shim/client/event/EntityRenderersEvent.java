package com.flameforge.essentialcraft5.shim.client.event;

import java.util.function.Supplier;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

public abstract class EntityRenderersEvent extends Event {
    public static final class RegisterLayerDefinitions extends EntityRenderersEvent {
        public void registerLayerDefinition(ModelLayerLocation location, Supplier<LayerDefinition> factory) {
            EntityModelLayerRegistry.registerModelLayer(location, factory::get);
        }
    }

    public static final class RegisterRenderers extends EntityRenderersEvent {
        public <T extends Entity> void registerEntityRenderer(EntityType<? extends T> type, EntityRendererProvider<T> factory) {
            EntityRendererRegistry.register(type, factory);
        }

        public <T extends BlockEntity> void registerBlockEntityRenderer(BlockEntityType<? extends T> type,
                                                                      BlockEntityRendererProvider<T> factory) {
            BlockEntityRenderers.register(type, factory);
        }
    }

    public static final class AddLayers extends EntityRenderersEvent {
        private final EntityModelSet models;

        public AddLayers(EntityModelSet models) {
            this.models = models;
        }

        public EntityModelSet getEntityModels() {
            return models;
        }
    }
}
