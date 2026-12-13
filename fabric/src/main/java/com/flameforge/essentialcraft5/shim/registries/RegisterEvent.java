package com.flameforge.essentialcraft5.shim.registries;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.bus.api.IEventBus;
import net.fabricmc.fabric.api.object.builder.v1.world.poi.PointOfInterestHelper;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.village.poi.PoiType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class RegisterEvent extends Event {
    private static final Map<ResourceKey<?>, List<Consumer<RegisterEvent>>> PENDING = new LinkedHashMap<>();
    private static final Map<ResourceKey<?>, Map<ResourceLocation, Object>> LOCAL = new ConcurrentHashMap<>();
    private final ResourceKey<?> key;

    private RegisterEvent(ResourceKey<?> key) {
        this.key = key;
    }

    static void enqueue(IEventBus bus, ResourceKey<?> key, Consumer<RegisterEvent> work) {
        if (bus != com.flameforge.essentialcraft5.shim.core.ShimLoading.MOD_BUS) {
            throw new IllegalArgumentException("注册表只能挂在模组总线上");
        }
        PENDING.computeIfAbsent(key, ignored -> new ArrayList<>()).add(work);
    }

    public static void fireAll(IEventBus bus) {
        // 刷怪蛋构造时就要拿到实体类型，方块物品同样依赖方块。
        Set<ResourceKey<?>> order = new LinkedHashSet<>(List.of(Registries.DATA_COMPONENT_TYPE, Registries.BLOCK, Registries.FLUID,
                Registries.MOB_EFFECT, Registries.SOUND_EVENT, Registries.ENTITY_TYPE, Registries.ITEM));
        order.addAll(PENDING.keySet());
        order.addAll(List.of(Registries.TRIGGER_TYPE, Registries.LOOT_CONDITION_TYPE, Registries.LOOT_FUNCTION_TYPE,
                Registries.POINT_OF_INTEREST_TYPE, Registries.STRUCTURE_TYPE, Registries.STRUCTURE_PIECE,
                NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS));
        for (ResourceKey<?> registry : order) {
            RegisterEvent event = new RegisterEvent(registry);
            for (Consumer<RegisterEvent> work : PENDING.getOrDefault(registry, List.of())) {
                work.accept(event);
            }
            bus.post(event);
        }
        PENDING.clear();
    }

    public <T> void register(ResourceKey<? extends Registry<T>> registry, ResourceLocation name,
                             Supplier<? extends T> supplier) {
        if (registry == key) {
            put(registry, name, supplier.get());
        }
    }

    public <T> void register(ResourceKey<? extends Registry<T>> registry, Consumer<RegisterHelper<T>> action) {
        if (registry == key) {
            action.accept((id, value) -> put(registry, id, value));
        }
    }

    @SuppressWarnings("unchecked")
    <T, I extends T> I put(ResourceKey<? extends Registry<T>> registry, ResourceLocation id, I value) {
        if (registry != key) {
            throw new IllegalStateException("注册阶段不匹配：" + key.location() + " / " + registry.location());
        }
        if (key == Registries.POINT_OF_INTEREST_TYPE && value instanceof PoiType poi) {
            return (I) PointOfInterestHelper.register(id, poi.maxTickets(), poi.validRange(), poi.matchingStates());
        }
        if (key == NeoForgeRegistries.ATTACHMENT_TYPES || key == NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS
                || key == NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS) {
            if (LOCAL.computeIfAbsent(key, ignored -> new ConcurrentHashMap<>()).putIfAbsent(id, value) != null) {
                throw new IllegalStateException("重复注册：" + id);
            }
            if (value instanceof com.flameforge.essentialcraft5.shim.attachment.AttachmentType<?> type) {
                NeoForgeRegistries.bindAttachment(type, id);
            }
            return value;
        }
        Registry<T> target = (Registry<T>) BuiltInRegistries.REGISTRY.getOptional(key.location())
                .orElseThrow(() -> new IllegalStateException("找不到注册表 " + key.location()));
        return Registry.register(target, id, value);
    }

    @SuppressWarnings("unchecked")
    public static ResourceLocation idOf(ResourceKey<?> registry, Object value) {
        for (var entry : LOCAL.getOrDefault(registry, Map.of()).entrySet()) {
            if (entry.getValue() == value) {
                return entry.getKey();
            }
        }
        throw new IllegalArgumentException("未登记的类型 " + value);
    }

    public static <T> T local(ResourceKey<Registry<T>> registry, ResourceLocation id) {
        return (T) LOCAL.getOrDefault(registry, Map.of()).get(id);
    }

    @FunctionalInterface
    public interface RegisterHelper<T> {
        void register(ResourceLocation name, T value);
    }
}
