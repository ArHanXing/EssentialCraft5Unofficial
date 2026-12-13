package com.flameforge.essentialcraft5.loot;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

// 条件判在生成物品之前，不知道条目是什么物品，所以要在 item 里写明查哪个注册名。
// 不成立的条目不参加加权、空条目权重不变，禁用几件以后其余饰品和出空的概率都会大一点；配置热重载立刻生效。
public final class NotDisabledCondition implements LootItemCondition {

    public static final ResourceLocation ID = EssentialCraft5.id("not_disabled");
    public static final MapCodec<NotDisabledCondition> CODEC = ResourceLocation.CODEC.fieldOf("item")
            .xmap(NotDisabledCondition::new, NotDisabledCondition::item);
    public static final LootItemConditionType TYPE = new LootItemConditionType(CODEC);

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

    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class ConditionRegistration {

        private ConditionRegistration() {
        }

        @SubscribeEvent
        public static void register(RegisterEvent event) {
            event.register(Registries.LOOT_CONDITION_TYPE, ID, () -> TYPE);
        }
    }
}
