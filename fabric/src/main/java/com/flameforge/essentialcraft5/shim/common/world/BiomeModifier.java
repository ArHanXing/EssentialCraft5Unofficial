package com.flameforge.essentialcraft5.shim.common.world;

import com.flameforge.essentialcraft5.shim.registries.NeoForgeRegistries;
import com.flameforge.essentialcraft5.shim.registries.RegisterEvent;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;

public interface BiomeModifier {
    Codec<BiomeModifier> DIRECT_CODEC = ResourceLocation.CODEC.dispatch("type",
            value -> RegisterEvent.idOf(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, value.codec()),
            BiomeModifier::resolve);

    @SuppressWarnings("unchecked")
    private static MapCodec<? extends BiomeModifier> resolve(ResourceLocation id) {
        var codec = NeoForgeRegistries.BIOME_MODIFIER_SERIALIZERS.get(id);
        if (codec == null) {
            throw new IllegalArgumentException("未登记的群系修改器 " + id);
        }
        return (MapCodec<? extends BiomeModifier>) codec;
    }

    enum Phase {
        ADD
    }

    void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder);

    MapCodec<? extends BiomeModifier> codec();
}
