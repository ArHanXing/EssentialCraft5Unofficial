package com.flameforge.essentialcraft5.shim.core.damage;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.IntToDoubleFunction;

public abstract class ScalingEffect extends MobEffect {
    private final Map<ResourceLocation, IntToDoubleFunction> amounts = new HashMap<>();

    protected ScalingEffect(MobEffectCategory category, int color) {
        super(category, color);
    }

    protected void addAttributeModifier(Holder<Attribute> attribute, ResourceLocation id,
                                        AttributeModifier.Operation operation, IntToDoubleFunction amount) {
        super.addAttributeModifier(attribute, id, 0, operation);
        amounts.put(id, amount);
    }

    @Override
    public void createModifiers(int amplifier, BiConsumer<Holder<Attribute>, AttributeModifier> consumer) {
        super.createModifiers(amplifier, (attribute, modifier) -> {
            var amount = amounts.get(modifier.id());
            consumer.accept(attribute, amount == null ? modifier :
                    new AttributeModifier(modifier.id(), amount.applyAsDouble(amplifier), modifier.operation()));
        });
    }

    @Override
    public void addAttributeModifiers(AttributeMap attributes, int amplifier) {
        createModifiers(amplifier, (attribute, modifier) -> {
            var instance = attributes.getInstance(attribute);
            if (instance != null) {
                instance.removeModifier(modifier.id());
                instance.addPermanentModifier(modifier);
            }
        });
    }
}
