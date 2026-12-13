package com.flameforge.essentialcraft5.shim.common.world;

import com.flameforge.essentialcraft5.shim.registries.ForgeRegistries;
import com.flameforge.essentialcraft5.shim.registries.RegisterEvent;
import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;

public interface BiomeModifier {
    Codec<BiomeModifier> DIRECT_CODEC = ResourceLocation.CODEC.dispatch("type",
            value -> RegisterEvent.idOf(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, value.codec()),
            BiomeModifier::resolve);

    @SuppressWarnings("unchecked")
    private static Codec<? extends BiomeModifier> resolve(ResourceLocation id) {
        var codec = ForgeRegistries.BIOME_MODIFIER_SERIALIZERS.get().getValue(id);
        if (codec == null) {
            throw new IllegalArgumentException("未登记的群系修改器 " + id);
        }
        return (Codec<? extends BiomeModifier>) codec;
    }

    enum Phase {
        ADD
    }

    void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder);

    Codec<? extends BiomeModifier> codec();
}
