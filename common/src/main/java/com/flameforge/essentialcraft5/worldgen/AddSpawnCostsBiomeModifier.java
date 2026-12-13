package com.flameforge.essentialcraft5.worldgen;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.MobSpawnSettingsBuilder;
import net.minecraftforge.common.world.ModifiableBiomeInfo;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

import java.util.Map;

// Forge 47 只有 forge:add_spawns，没有加刷怪花费的修改器，所以自己写一个和它搭着用；JSON 写法同原版群系的 spawn_costs。
// 同一种实体已经有花费的，后写的盖掉前面的。
public record AddSpawnCostsBiomeModifier(HolderSet<Biome> biomes, Map<EntityType<?>, MobSpawnSettings.MobSpawnCost> costs) implements BiomeModifier {

    public static final ResourceLocation ID = EssentialCraft5.id("add_spawn_costs");

    public static final Codec<AddSpawnCostsBiomeModifier> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Biome.LIST_CODEC.fieldOf("biomes").forGetter(AddSpawnCostsBiomeModifier::biomes),
            Codec.simpleMap(BuiltInRegistries.ENTITY_TYPE.byNameCodec(), MobSpawnSettings.MobSpawnCost.CODEC, BuiltInRegistries.ENTITY_TYPE)
                    .fieldOf("spawn_costs").forGetter(AddSpawnCostsBiomeModifier::costs)
    ).apply(builder, AddSpawnCostsBiomeModifier::new));

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.ADD || !biomes.contains(biome)) {
            return;
        }
        apply(builder.getMobSpawnSettings());
    }

    public void apply(MobSpawnSettingsBuilder spawns) {
        costs.forEach((type, cost) -> spawns.addMobCharge(type, cost.charge(), cost.energyBudget()));
    }

    @Override
    public Codec<? extends BiomeModifier> codec() {
        return CODEC;
    }

    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class SpawnCostsRegistration {

        private SpawnCostsRegistration() {
        }

        @SubscribeEvent
        public static void registerSpawnCosts(RegisterEvent event) {
            event.register(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, ID, () -> CODEC);
        }
    }
}
