package com.flameforge.essentialcraft5.loot;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.GlitchyCoreItem;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;

// 上下限读服务端配置，所以 JSON 里没有字段。
// 注册类名带前缀：同包的事件处理器不能撞名。
public class RandomTargetBalance extends LootItemConditionalFunction {

    public static final ResourceLocation ID = EssentialCraft5.id("random_target_balance");
    public static final LootItemFunctionType TYPE = new LootItemFunctionType(new Serializer());

    RandomTargetBalance(LootItemCondition[] conditions) {
        super(conditions);
    }

    public static LootItemConditionalFunction.Builder<?> roll() {
        return simpleBuilder(RandomTargetBalance::new);
    }

    @Override
    public LootItemFunctionType getType() {
        return TYPE;
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        if (stack.getItem() instanceof GlitchyCoreItem) {
            GlitchyCoreItem.setTargetBalance(stack, GlitchyCoreItem.rollTarget(context.getRandom()));
        }
        return stack;
    }

    public static class Serializer extends LootItemConditionalFunction.Serializer<RandomTargetBalance> {

        @Override
        public RandomTargetBalance deserialize(JsonObject json, JsonDeserializationContext context, LootItemCondition[] conditions) {
            return new RandomTargetBalance(conditions);
        }
    }

    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class TargetBalanceRegistration {

        private TargetBalanceRegistration() {
        }

        @SubscribeEvent
        public static void registerTargetBalance(RegisterEvent event) {
            event.register(Registries.LOOT_FUNCTION_TYPE, ID, () -> TYPE);
        }
    }
}
