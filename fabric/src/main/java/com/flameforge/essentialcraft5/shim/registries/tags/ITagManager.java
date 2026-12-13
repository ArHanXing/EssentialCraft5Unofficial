package com.flameforge.essentialcraft5.shim.registries.tags;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

import java.util.List;

public final class ITagManager<T> {
    private final Registry<T> registry;

    public ITagManager(Registry<T> registry) {
        this.registry = registry;
    }

    public TagKey<T> createTagKey(ResourceLocation name) {
        return TagKey.create(registry.key(), name);
    }

    public boolean isKnownTagName(TagKey<T> key) {
        return registry.getTag(key).isPresent();
    }

    public List<T> getTag(TagKey<T> key) {
        return registry.getTag(key).map(tags -> tags.stream().map(Holder::value).toList()).orElse(List.of());
    }
}
