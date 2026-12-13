package com.flameforge.essentialcraft5.enrichment;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Optional;

public final class EnrichmentTrigger extends SimpleCriterionTrigger<EnrichmentTrigger.Instance> {

    public static final ResourceLocation ID = EssentialCraft5.id("enrichment_chamber_formed");
    public static final EnrichmentTrigger INSTANCE = new EnrichmentTrigger();

    private EnrichmentTrigger() {
    }

    @Override
    public Codec<Instance> codec() {
        return Instance.CODEC;
    }

    public void trigger(ServerPlayer player, int holdingChambers) {
        trigger(player, instance -> instance.chambers.matches(holdingChambers));
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {
        }

        @SubscribeEvent
        public static void registerEnrichmentTrigger(RegisterEvent event) {
            event.register(Registries.TRIGGER_TYPE, ID, () -> INSTANCE);
        }
    }

    public record Instance(Optional<ContextAwarePredicate> player, MinMaxBounds.Ints chambers)
            implements SimpleCriterionTrigger.SimpleInstance {
        public static final Codec<Instance> CODEC = RecordCodecBuilder.create(i -> i.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
                MinMaxBounds.Ints.CODEC.optionalFieldOf("holding_chambers", MinMaxBounds.Ints.ANY).forGetter(Instance::chambers)
        ).apply(i, Instance::new));
    }
}
