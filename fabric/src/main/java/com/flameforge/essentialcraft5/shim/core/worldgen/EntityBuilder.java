package com.flameforge.essentialcraft5.shim.core.worldgen;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class EntityBuilder<T extends Entity> {
    private final FabricEntityTypeBuilder<T> builder;

    private EntityBuilder(EntityType.EntityFactory<T> factory, MobCategory category) {
        builder = FabricEntityTypeBuilder.create(category, factory);
    }

    public static <T extends Entity> EntityBuilder<T> of(EntityType.EntityFactory<T> factory, MobCategory category) {
        return new EntityBuilder<>(factory, category);
    }

    public EntityBuilder<T> sized(float width, float height) {
        builder.dimensions(EntityDimensions.scalable(width, height));
        return this;
    }

    public EntityBuilder<T> clientTrackingRange(int chunks) {
        builder.trackRangeChunks(chunks);
        return this;
    }

    public EntityBuilder<T> updateInterval(int interval) {
        builder.trackedUpdateRate(interval);
        return this;
    }

    public EntityBuilder<T> fireImmune() {
        builder.fireImmune();
        return this;
    }

    public EntityBuilder<T> noSummon() {
        builder.disableSummon();
        return this;
    }

    public EntityBuilder<T> noSave() {
        builder.disableSaving();
        return this;
    }

    public EntityType<T> build() {
        return builder.build();
    }
}
