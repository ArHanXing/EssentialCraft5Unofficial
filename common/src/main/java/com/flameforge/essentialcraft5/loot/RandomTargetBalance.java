package com.flameforge.essentialcraft5.loot;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.GlitchyCoreItem;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;

// 上下限读服务端配置，所以 JSON 里没有字段。
public class RandomTargetBalance extends LootItemConditionalFunction {

    public static final ResourceLocation ID = EssentialCraft5.id("random_target_balance");
    public static final MapCodec<RandomTargetBalance> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).apply(i, RandomTargetBalance::new));
    public static final LootItemFunctionType<RandomTargetBalance> TYPE = new LootItemFunctionType<>(CODEC);

    RandomTargetBalance(List<LootItemCondition> conditions) {
        super(conditions);
    }

    public static LootItemConditionalFunction.Builder<?> roll() {
        return simpleBuilder(RandomTargetBalance::new);
    }

    @Override
    public LootItemFunctionType<RandomTargetBalance> getType() {
        return TYPE;
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        if (stack.getItem() instanceof GlitchyCoreItem) {
            GlitchyCoreItem.setTargetBalance(stack, GlitchyCoreItem.rollTarget(context.getRandom()));
        }
        return stack;
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class TargetBalanceRegistration {

        private TargetBalanceRegistration() {
        }

        @SubscribeEvent
        public static void registerTargetBalance(RegisterEvent event) {
            event.register(Registries.LOOT_FUNCTION_TYPE, ID, () -> TYPE);
        }
    }
}
