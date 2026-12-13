package com.flameforge.essentialcraft5.shim.registries;

import com.mojang.serialization.Codec;
import com.flameforge.essentialcraft5.shim.registries.tags.ITagManager;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.levelgen.feature.Feature;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

public final class ForgeRegistries {
    public static final View<Block> BLOCKS = new View<>(BuiltInRegistries.BLOCK);
    public static final View<Item> ITEMS = new View<>(BuiltInRegistries.ITEM);
    public static final View<BlockEntityType<?>> BLOCK_ENTITY_TYPES = new View<>(BuiltInRegistries.BLOCK_ENTITY_TYPE);
    public static final View<MenuType<?>> MENU_TYPES = new View<>(BuiltInRegistries.MENU);
    public static final View<RecipeType<?>> RECIPE_TYPES = new View<>(BuiltInRegistries.RECIPE_TYPE);
    public static final View<RecipeSerializer<?>> RECIPE_SERIALIZERS = new View<>(BuiltInRegistries.RECIPE_SERIALIZER);
    public static final View<EntityType<?>> ENTITY_TYPES = new View<>(BuiltInRegistries.ENTITY_TYPE);
    public static final View<MobEffect> MOB_EFFECTS = new View<>(BuiltInRegistries.MOB_EFFECT);
    public static final View<SoundEvent> SOUND_EVENTS = new View<>(BuiltInRegistries.SOUND_EVENT);
    public static final View<ParticleType<?>> PARTICLE_TYPES = new View<>(BuiltInRegistries.PARTICLE_TYPE);
    public static final View<Feature<?>> FEATURES = new View<>(BuiltInRegistries.FEATURE);
    public static final View<Attribute> ATTRIBUTES = new View<>(BuiltInRegistries.ATTRIBUTE);
    public static final View<Enchantment> ENCHANTMENTS = new View<>(BuiltInRegistries.ENCHANTMENT);
    public static final Supplier<CodecRegistry> BIOME_MODIFIER_SERIALIZERS = () -> Keys.BIOMES;

    private ForgeRegistries() {
    }

    public static final class Keys {
        public static final ResourceKey<Registry<Codec<?>>> GLOBAL_LOOT_MODIFIER_SERIALIZERS = codecKey("loot_modifiers");
        public static final ResourceKey<Registry<Codec<?>>> BIOME_MODIFIER_SERIALIZERS = codecKey("biome_modifiers");
        private static final CodecRegistry BIOMES = new CodecRegistry(BIOME_MODIFIER_SERIALIZERS);

        private static ResourceKey<Registry<Codec<?>>> codecKey(String name) {
            return ResourceKey.createRegistryKey(new ResourceLocation("essentialcraft5", name));
        }

        private Keys() {
        }
    }

    public record CodecRegistry(ResourceKey<Registry<Codec<?>>> key) {
        public Codec<?> getValue(ResourceLocation id) {
            return RegisterEvent.local(key, id);
        }
    }

    public static final class View<T> {
        private final Registry<T> registry;
        private final ITagManager<T> tags;

        private View(Registry<T> registry) {
            this.registry = registry;
            this.tags = new ITagManager<>(registry);
        }

        ResourceKey<? extends Registry<T>> key() {
            return registry.key();
        }

        public T getValue(ResourceLocation id) {
            return id == null ? null : registry.getOptional(id).orElse(null);
        }

        public ResourceLocation getKey(T value) {
            return registry.getKey(value);
        }

        public boolean containsKey(ResourceLocation id) {
            return registry.containsKey(id);
        }

        public Set<ResourceLocation> getKeys() {
            return registry.keySet();
        }

        public Set<Map.Entry<ResourceKey<T>, T>> getEntries() {
            return registry.entrySet();
        }

        public Collection<T> getValues() {
            return registry.stream().toList();
        }

        public ITagManager<T> tags() {
            return tags;
        }
    }
}
