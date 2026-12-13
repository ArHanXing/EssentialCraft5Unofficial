package com.flameforge.essentialcraft5.loot.condition;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.hoanna.HoannaTide;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvents;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Set;

// hoanna_event 的 any 含地脉风暴；sky_visible 按天光判断，玻璃挡不住；hoanna_tide 在潮汐关掉时恒 0.5。
// tools/check_progression.py 把前四个当「有条件、不算运气」，from_nest 当巢穴来源。
// 判定是静态方法，方块右键收取、刷怪谓词要同一口径时直接调。
// 注册类名带前缀，免得和 loot 包里别的 Registration 撞名。
public final class HoannaLootConditions {

    public static final ResourceLocation HOANNA_EVENT_ID = EssentialCraft5.id("hoanna_event");
    public static final ResourceLocation SKY_VISIBLE_ID = EssentialCraft5.id("sky_visible");
    public static final ResourceLocation NIGHT_OR_DARKNESS_ID = EssentialCraft5.id("night_or_darkness");
    public static final ResourceLocation HOANNA_TIDE_ID = EssentialCraft5.id("hoanna_tide");
    public static final ResourceLocation FROM_NEST_ID = EssentialCraft5.id("from_nest");

    private static final MapCodec<EventCondition> EVENT_CODEC = Codec.STRING.<EventCondition>comapFlatMap(value -> {
        String raw = value.toLowerCase(Locale.ROOT);
        if (HoannaLootConditions.ANY_EVENT.equals(raw)) {
            return DataResult.success(new EventCondition(null));
        }
        HoannaEvent event = HoannaEvent.byName(raw);
        return event == null || event.isNone()
                ? DataResult.error(() -> "hoanna_event 的 event 只能是 sun_array / fumes / darkness / earthquake / ley_storm / any：" + raw)
                : DataResult.success(new EventCondition(event));
    }, c -> c.event() == null ? HoannaLootConditions.ANY_EVENT : c.event().key()).fieldOf("event");
    private static final MapCodec<TideCondition> TIDE_CODEC = Codec.FLOAT.validate(min -> Float.isFinite(min) ? DataResult.success(min)
            : DataResult.error(() -> "hoanna_tide 的 min 要是有限的数：" + min)).fieldOf("min").xmap(TideCondition::new, TideCondition::min);

    public static final LootItemConditionType HOANNA_EVENT = new LootItemConditionType(EVENT_CODEC);
    public static final LootItemConditionType SKY_VISIBLE = new LootItemConditionType(MapCodec.unit(() -> SkyVisibleCondition.INSTANCE));
    public static final LootItemConditionType NIGHT_OR_DARKNESS = new LootItemConditionType(MapCodec.unit(() -> NightOrDarknessCondition.INSTANCE));
    public static final LootItemConditionType HOANNA_TIDE = new LootItemConditionType(TIDE_CODEC);
    public static final LootItemConditionType FROM_NEST = new LootItemConditionType(MapCodec.unit(() -> FromNestCondition.INSTANCE));

    public static final String ANY_EVENT = "any";
    public static final int NIGHT_START = 13_000;
    public static final int NIGHT_END = 23_000;
    private static final long DAY_TICKS = 24_000L;

    private HoannaLootConditions() {
    }

    public static LootItemCondition.Builder hoannaEvent(@Nullable HoannaEvent event) {
        EventCondition condition = new EventCondition(event == null || event.isNone() ? null : event);
        return () -> condition;
    }

    public static LootItemCondition.Builder skyVisible() {
        return () -> SkyVisibleCondition.INSTANCE;
    }

    public static LootItemCondition.Builder nightOrDarkness() {
        return () -> NightOrDarknessCondition.INSTANCE;
    }

    public static LootItemCondition.Builder hoannaTide(float min) {
        TideCondition condition = new TideCondition(min);
        return () -> condition;
    }

    public static LootItemCondition.Builder fromNest() {
        return () -> FromNestCondition.INSTANCE;
    }

    public static boolean eventMatches(ServerLevel level, @Nullable HoannaEvent event) {
        HoannaEvent current = HoannaEvents.current(level);
        return event == null ? !current.isNone() : current == event;
    }

    public static boolean skyVisibleAt(ServerLevel level, Vec3 origin) {
        return level.canSeeSky(BlockPos.containing(origin).above());
    }

    public static boolean isNight(long dayTime) {
        long time = Math.floorMod(dayTime, DAY_TICKS);
        return time >= NIGHT_START && time < NIGHT_END;
    }

    public static boolean isNightOrDarkness(ServerLevel level) {
        return isNight(level.getDayTime()) || HoannaEvents.isActive(level, HoannaEvent.DARKNESS);
    }

    public static boolean isFromNest(@Nullable Entity entity) {
        return entity != null && SpawnOrigin.of(entity) == SpawnOrigin.Origin.NEST;
    }

    public record EventCondition(@Nullable HoannaEvent event) implements LootItemCondition {

        @Override
        public LootItemConditionType getType() {
            return HOANNA_EVENT;
        }

        @Override
        public boolean test(LootContext context) {
            return eventMatches(context.getLevel(), event);
        }
    }

    public static final class SkyVisibleCondition implements LootItemCondition {

        public static final SkyVisibleCondition INSTANCE = new SkyVisibleCondition();

        private SkyVisibleCondition() {
        }

        @Override
        public LootItemConditionType getType() {
            return SKY_VISIBLE;
        }

        @Override
        public Set<LootContextParam<?>> getReferencedContextParams() {
            return Set.of(LootContextParams.ORIGIN);
        }

        @Override
        public boolean test(LootContext context) {
            Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
            return origin != null && skyVisibleAt(context.getLevel(), origin);
        }
    }

    public static final class NightOrDarknessCondition implements LootItemCondition {

        public static final NightOrDarknessCondition INSTANCE = new NightOrDarknessCondition();

        private NightOrDarknessCondition() {
        }

        @Override
        public LootItemConditionType getType() {
            return NIGHT_OR_DARKNESS;
        }

        @Override
        public boolean test(LootContext context) {
            return isNightOrDarkness(context.getLevel());
        }
    }

    public record TideCondition(float min) implements LootItemCondition {

        @Override
        public LootItemConditionType getType() {
            return HOANNA_TIDE;
        }

        @Override
        public boolean test(LootContext context) {
            return HoannaTide.value(context.getLevel()) >= min;
        }
    }

    public static final class FromNestCondition implements LootItemCondition {

        public static final FromNestCondition INSTANCE = new FromNestCondition();

        private FromNestCondition() {
        }

        @Override
        public LootItemConditionType getType() {
            return FROM_NEST;
        }

        @Override
        public Set<LootContextParam<?>> getReferencedContextParams() {
            return Set.of(LootContextParams.THIS_ENTITY);
        }

        @Override
        public boolean test(LootContext context) {
            return isFromNest(context.getParamOrNull(LootContextParams.THIS_ENTITY));
        }
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class HoannaLootConditionRegistration {

        private HoannaLootConditionRegistration() {
        }

        @SubscribeEvent
        public static void registerHoannaLootConditions(RegisterEvent event) {
            event.register(Registries.LOOT_CONDITION_TYPE, HOANNA_EVENT_ID, () -> HOANNA_EVENT);
            event.register(Registries.LOOT_CONDITION_TYPE, SKY_VISIBLE_ID, () -> SKY_VISIBLE);
            event.register(Registries.LOOT_CONDITION_TYPE, NIGHT_OR_DARKNESS_ID, () -> NIGHT_OR_DARKNESS);
            event.register(Registries.LOOT_CONDITION_TYPE, HOANNA_TIDE_ID, () -> HOANNA_TIDE);
            event.register(Registries.LOOT_CONDITION_TYPE, FROM_NEST_ID, () -> FROM_NEST);
        }
    }
}
