package com.flameforge.essentialcraft5.loot;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.bauble.MysticalAccessoryItem;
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

// 原作第一次右键才抽属性，从箱子里拿出来直接戴上是空饰品，所以在箱子生成时就抽。
// 随机数用战利品上下文的，同一个箱子种子开出同样的饰品。
public class RandomizeAccessoryFunction extends LootItemConditionalFunction {

    public static final ResourceLocation ID = EssentialCraft5.id("randomize_accessory");
    public static final MapCodec<RandomizeAccessoryFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).apply(i, RandomizeAccessoryFunction::new));
    public static final LootItemFunctionType<RandomizeAccessoryFunction> TYPE = new LootItemFunctionType<>(CODEC);

    RandomizeAccessoryFunction(List<LootItemCondition> conditions) {
        super(conditions);
    }

    public static LootItemConditionalFunction.Builder<?> randomize() {
        return simpleBuilder(RandomizeAccessoryFunction::new);
    }

    @Override
    public LootItemFunctionType<RandomizeAccessoryFunction> getType() {
        return TYPE;
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        if (stack.getItem() instanceof MysticalAccessoryItem) {
            MysticalAccessoryItem.roll(stack, context.getRandom());
        }
        return stack;
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class AccessoryFunctionRegistration {

        private AccessoryFunctionRegistration() {
        }

        @SubscribeEvent
        public static void register(RegisterEvent event) {
            event.register(Registries.LOOT_FUNCTION_TYPE, ID, () -> TYPE);
        }
    }
}
