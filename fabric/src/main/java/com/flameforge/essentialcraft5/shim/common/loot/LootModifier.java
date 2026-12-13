package com.flameforge.essentialcraft5.shim.common.loot;

import com.mojang.datafixers.Products;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.Deserializers;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

import java.util.Arrays;

public abstract class LootModifier implements IGlobalLootModifier {
    private static final com.google.gson.Gson JSON = Deserializers.createConditionSerializer().create();
    private static final Codec<LootItemCondition> CONDITION = Codec.PASSTHROUGH.xmap(
            data -> JSON.fromJson(data.convert(JsonOps.INSTANCE).getValue(), LootItemCondition.class),
            condition -> new Dynamic<>(JsonOps.INSTANCE, JSON.toJsonTree(condition, LootItemCondition.class)));
    protected static final Codec<LootItemCondition[]> LOOT_CONDITIONS_CODEC = CONDITION.listOf()
            .xmap(list -> list.toArray(LootItemCondition[]::new), Arrays::asList);
    protected final LootItemCondition[] conditions;

    protected LootModifier(LootItemCondition[] conditions) {
        this.conditions = conditions.clone();
    }

    protected static <T extends LootModifier> Products.P1<RecordCodecBuilder.Mu<T>, LootItemCondition[]> codecStart(
            RecordCodecBuilder.Instance<T> instance) {
        return instance.group(LOOT_CONDITIONS_CODEC.fieldOf("conditions").forGetter(value -> value.conditions));
    }

    @Override
    public final ObjectArrayList<ItemStack> apply(ObjectArrayList<ItemStack> loot, LootContext context) {
        for (LootItemCondition condition : conditions) {
            if (!condition.test(context)) {
                return loot;
            }
        }
        return doApply(loot, context);
    }

    protected abstract ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context);
}
