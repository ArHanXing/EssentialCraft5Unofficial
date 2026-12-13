package com.flameforge.essentialcraft5.shim.registries;

import com.mojang.serialization.MapCodec;
import com.flameforge.essentialcraft5.shim.attachment.AttachmentType;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.IdentityHashMap;
import java.util.Map;

public final class NeoForgeRegistries {
    public static final ResourceKey<Registry<AttachmentType<?>>> ATTACHMENT_TYPES = local("attachments");
    public static final CodecRegistry BIOME_MODIFIER_SERIALIZERS = new CodecRegistry(Keys.BIOME_MODIFIER_SERIALIZERS);

    private static final Map<AttachmentType<?>, String> ATTACHMENT_NAMES = new IdentityHashMap<>();

    static void bindAttachment(AttachmentType<?> type, ResourceLocation id) {
        ATTACHMENT_NAMES.put(type, id.toString());
    }

    public static String nameOf(AttachmentType<?> type) {
        String name = ATTACHMENT_NAMES.get(type);
        if (name == null) {
            throw new IllegalArgumentException("附件未注册");
        }
        return name;
    }

    private NeoForgeRegistries() {
    }

    private static <T> ResourceKey<Registry<T>> local(String path) {
        return ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("essentialcraft5", path));
    }

    public static final class Keys {
        public static final ResourceKey<Registry<MapCodec<?>>> GLOBAL_LOOT_MODIFIER_SERIALIZERS = local("loot_modifiers");
        public static final ResourceKey<Registry<MapCodec<?>>> BIOME_MODIFIER_SERIALIZERS = local("biome_modifiers");

        private Keys() {
        }
    }

    public record CodecRegistry(ResourceKey<Registry<MapCodec<?>>> key) {
        public MapCodec<?> get(ResourceLocation id) {
            return RegisterEvent.local(key, id);
        }
    }
}
