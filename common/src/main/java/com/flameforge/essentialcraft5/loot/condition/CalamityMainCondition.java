package com.flameforge.essentialcraft5.loot.condition;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.boss.CalamityHeartEntity;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Locale;
import java.util.Set;

// 主灾看召唤时记在首领 NBT 里的那个，不看掷表这一刻海纳尔在发生什么。表由 tools/gen/calamity_heart_loot.py 生成
public record CalamityMainCondition(CalamityHeartEntity.Aspect aspect) implements LootItemCondition {

    public static final ResourceLocation ID = EssentialCraft5.id("calamity_main");
    public static final MapCodec<CalamityMainCondition> CODEC = Codec.STRING.<CalamityHeartEntity.Aspect>comapFlatMap(raw -> {
        CalamityHeartEntity.Aspect aspect = CalamityHeartEntity.Aspect.of(HoannaEvent.byName(raw.toLowerCase(Locale.ROOT)));
        return aspect == null
                ? DataResult.error(() -> "calamity_main 的 event 只能是 sun_array / fumes / darkness / earthquake：" + raw)
                : DataResult.success(aspect);
    }, CalamityHeartEntity.Aspect::key).fieldOf("event").xmap(CalamityMainCondition::new, CalamityMainCondition::aspect);
    public static final LootItemConditionType TYPE = new LootItemConditionType(CODEC);

    public static LootItemCondition.Builder of(CalamityHeartEntity.Aspect aspect) {
        CalamityMainCondition condition = new CalamityMainCondition(aspect);
        return () -> condition;
    }

    @Override
    public LootItemConditionType getType() {
        return TYPE;
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return Set.of(LootContextParams.THIS_ENTITY);
    }

    @Override
    public boolean test(LootContext context) {
        Entity entity = context.getParamOrNull(LootContextParams.THIS_ENTITY);
        return entity instanceof CalamityHeartEntity heart && heart.mainAspect() == aspect;
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class CalamityMainConditionRegistration {

        private CalamityMainConditionRegistration() {
        }

        @SubscribeEvent
        public static void registerCalamityMainCondition(RegisterEvent event) {
            event.register(Registries.LOOT_CONDITION_TYPE, ID, () -> TYPE);
        }
    }
}
