package com.flameforge.essentialcraft5.loot;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSyntaxException;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;

// 条件判在生成物品之前，不知道条目是什么物品，所以要在 item 里写明查哪个注册名。
// 不成立的条目不参加加权、空条目权重不变，禁用几件以后其余饰品和出空的概率都会大一点；配置热重载立刻生效。
public final class NotDisabledCondition implements LootItemCondition {

    public static final ResourceLocation ID = EssentialCraft5.id("not_disabled");
    public static final LootItemConditionType TYPE = new LootItemConditionType(new Serializer());

    private final ResourceLocation item;

    public NotDisabledCondition(ResourceLocation item) {
        this.item = item;
    }

    public static LootItemCondition.Builder of(ResourceLocation item) {
        return () -> new NotDisabledCondition(item);
    }

    public ResourceLocation item() {
        return item;
    }

    @Override
    public LootItemConditionType getType() {
        return TYPE;
    }

    @Override
    public boolean test(LootContext context) {
        return !CuriosCompat.isDisabled(item);
    }

    public static final class Serializer implements net.minecraft.world.level.storage.loot.Serializer<NotDisabledCondition> {

        @Override
        public void serialize(JsonObject json, NotDisabledCondition condition, JsonSerializationContext context) {
            json.addProperty("item", condition.item.toString());
        }

        @Override
        public NotDisabledCondition deserialize(JsonObject json, JsonDeserializationContext context) {
            String raw = GsonHelper.getAsString(json, "item");
            ResourceLocation id = ResourceLocation.tryParse(raw);
            if (id == null) {
                throw new JsonSyntaxException("not_disabled 的 item 不是合法的注册名：" + raw);
            }
            return new NotDisabledCondition(id);
        }
    }

    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ConditionRegistration {

        private ConditionRegistration() {
        }

        @SubscribeEvent
        public static void register(RegisterEvent event) {
            event.register(Registries.LOOT_CONDITION_TYPE, ID, () -> TYPE);
        }
    }
}
