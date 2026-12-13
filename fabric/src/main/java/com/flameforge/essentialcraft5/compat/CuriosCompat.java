package com.flameforge.essentialcraft5.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.compat.curio.CurioSeal;
import com.flameforge.essentialcraft5.compat.curio.CurioSealSignal;
import com.flameforge.essentialcraft5.compat.curio.SealSlotKeeper;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSeal;
import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSlots;
import com.flameforge.essentialcraft5.shim.curios.api.CuriosApi;
import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.flameforge.essentialcraft5.shim.curios.api.event.CurioChangeEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.SubscribeEvent;
import com.flameforge.essentialcraft5.shim.fml.common.Mod;
import com.flameforge.essentialcraft5.shim.fml.event.config.ModConfigEvent;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;

public final class CuriosCompat {

    public static final String RING = "ring";
    public static final String NECKLACE = "necklace";
    public static final String BELT = "belt";

    public static final int MAX_CACHE_AGE = 20;

    public static final String DISABLED_TOOLTIP = "tooltip.essentialcraft5.curios.disabled";
    public static final String ONLY_ONE_TOOLTIP = "tooltip.essentialcraft5.curios.only_one";

    // 保留实际栈的引用，扣费时改到的仍是饰品栏里的那一件。
    private record Snapshot(long builtAt, int generation, List<ItemStack> stacks, Map<Item, ItemStack> byItem) {
    }

    private static final Map<Player, Snapshot> SERVER_CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Player, Snapshot> CLIENT_CACHE = new WeakHashMap<>();

    private static final AtomicInteger GENERATION = new AtomicInteger();
    private static boolean initialized;

    private CuriosCompat() {
    }

    public static void init() {
        if (!initialized) {
            initialized = true;
            CuriosApi.setQueryFilter(CurioSeal::hiddenFromQueries);
            CurioSealSignal.register();
            TrinketSeal.install(CurioSeal::maskTrinkets, CurioSeal::isExempt, SealSlotKeeper::reconcile);
            ECConfig.general(Config::define);
        }
    }

    // 抗性和扣费要看实时槽位，禁用名单由各自的物品逻辑处理。
    public static void forEachEquipped(LivingEntity entity, Consumer<ItemStack> action) {
        TrinketsApi.getTrinketComponent(entity).ifPresent(component -> component.forEach((ref, stack) -> {
            if (!stack.isEmpty() && !CurioSeal.isSealedStack(entity, stack)) {
                action.accept(stack);
            }
        }));
    }

    public static List<ItemStack> equipped(LivingEntity entity) {
        return snapshot(entity).stacks();
    }

    public static boolean has(LivingEntity entity, Item item) {
        return !find(entity, item).isEmpty();
    }

    public static ItemStack find(LivingEntity entity, Item item) {
        ItemStack stack = snapshot(entity).byItem().get(item);
        return stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack;
    }

    public static boolean has(LivingEntity entity, TagKey<Item> tag) {
        return !find(entity, tag).isEmpty();
    }

    public static ItemStack find(LivingEntity entity, TagKey<Item> tag) {
        for (ItemStack stack : snapshot(entity).stacks()) {
            if (!stack.isEmpty() && stack.is(tag)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    public static void invalidate(Player player) {
        (player.level().isClientSide ? CLIENT_CACHE : SERVER_CACHE).remove(player);
    }

    private static Snapshot snapshot(LivingEntity entity) {
        long now = entity.level().getGameTime();
        if (!(entity instanceof Player player)) {
            return build(entity, now);
        }
        boolean client = player.level().isClientSide;
        Map<Player, Snapshot> cache = client ? CLIENT_CACHE : SERVER_CACHE;
        Snapshot snapshot = cache.get(player);
        if (snapshot == null || !fresh(snapshot, now, client)) {
            snapshot = build(player, now);
            cache.put(player, snapshot);
        }
        return snapshot;
    }

    private static boolean fresh(Snapshot snapshot, long now, boolean client) {
        long age = now - snapshot.builtAt();
        return snapshot.generation() == GENERATION.get() && age >= 0 && age < (client ? 1 : MAX_CACHE_AGE);
    }

    private static Snapshot build(LivingEntity entity, long now) {
        int generation = GENERATION.get();
        List<ItemStack> stacks = new ArrayList<>();
        Map<Item, ItemStack> byItem = new IdentityHashMap<>();
        forEachEquipped(entity, stack -> {
            if (!isDisabled(stack.getItem())) {
                stacks.add(stack);
                byItem.putIfAbsent(stack.getItem(), stack);
            }
        });
        return new Snapshot(now, generation, Collections.unmodifiableList(stacks), Collections.unmodifiableMap(byItem));
    }

    public static boolean onlyOneEquipped(SlotContext slotContext, ItemStack stack) {
        Item item = stack.getItem();
        return onlyOneEquipped(slotContext, other -> other.is(item));
    }

    public static boolean onlyOneEquipped(SlotContext slotContext, Predicate<ItemStack> sameKind) {
        LivingEntity entity = slotContext.entity();
        if (slotContext.cosmetic() || entity == null) {
            return true;
        }
        // 即使被压制也要检查真物品，只有正在替换的那一格不算重复。
        return TrinketsApi.TRINKET_COMPONENT.maybeGet(entity).map(component -> {
            for (var equipped : component.getEquipped(other -> !other.isEmpty() && sameKind.test(other))) {
                SlotContext current = TrinketSlots.context(equipped.getA(), entity);
                if (!current.identifier().equals(slotContext.identifier()) || current.index() != slotContext.index()) {
                    return false;
                }
            }
            return true;
        }).orElse(true);
    }

    public static boolean isDisabled(ItemStack stack) {
        return !stack.isEmpty() && isDisabled(stack.getItem());
    }

    public static boolean isDisabled(Item item) {
        Set<ResourceLocation> disabled = disabledIds();
        if (disabled.isEmpty()) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        return id != null && disabled.contains(id);
    }

    public static boolean isDisabled(ResourceLocation itemId) {
        return disabledIds().contains(itemId);
    }

    public static Component disabledTooltip() {
        return Component.translatable(DISABLED_TOOLTIP).withStyle(ChatFormatting.RED);
    }

    public static Component onlyOneTooltip() {
        return Component.translatable(ONLY_ONE_TOOLTIP).withStyle(ChatFormatting.GRAY);
    }

    @Nullable
    private static List<? extends String> cachedList;
    private static Set<ResourceLocation> cachedSet = Set.of();

    static synchronized Set<ResourceLocation> disabledIds() {
        if (Config.testDisabledOverride != null) {
            return Config.testDisabledOverride;
        }
        if (Config.disabled == null) {
            return Set.of();
        }
        List<? extends String> list;
        try {
            list = Config.disabled.get();
        } catch (IllegalStateException e) {
            list = Config.disabled.getDefault();
        }
        if (list != cachedList) {
            Set<ResourceLocation> set = new HashSet<>();
            for (String s : list) {
                ResourceLocation id = ResourceLocation.tryParse(s);
                if (id != null) {
                    set.add(id);
                }
            }
            cachedList = list;
            cachedSet = Set.copyOf(set);
        }
        return cachedSet;
    }

    public static final class Config {

        @Nullable
        static ForgeConfigSpec.ConfigValue<List<? extends String>> disabled;

        private Config() {
        }

        static void define(ForgeConfigSpec.Builder builder) {
            builder.comment("Special baubles worn in trinket slots.", "特殊饰品（装备在饰品栏中）").push("baubles");
            disabled = builder.comment(
                            "Item ids listed here have no effect when worn and are not generated in dungeon chests.",
                            "Useful on PvP servers, e.g. [\"essentialcraft5:zeta_amulet\", \"essentialcraft5:sigma_ring\"].",
                            "列在这里的饰品（注册名）戴着不生效，也不会出现在地牢箱子里。PvP 服可以关 ζ、σ")
                    .defineListAllowEmpty(List.of("disabled"), List::of, o -> o instanceof String s && ResourceLocation.tryParse(s) != null);
            builder.pop();
        }

        @Nullable
        static volatile Set<ResourceLocation> testDisabledOverride;

        public static void setDisabledForTest(@Nullable List<String> ids) {
            if (ids == null) {
                testDisabledOverride = null;
            } else {
                Set<ResourceLocation> set = new HashSet<>();
                for (String s : ids) {
                    ResourceLocation id = ResourceLocation.tryParse(s);
                    if (id != null) {
                        set.add(id);
                    }
                }
                testDisabledOverride = Set.copyOf(set);
            }
            GENERATION.incrementAndGet();
        }
    }

    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class CacheEvents {
        private CacheEvents() {
        }

        @SubscribeEvent
        public static void onCurioChange(CurioChangeEvent event) {
            if (event.getEntity() instanceof Player player) {
                invalidate(player);
            }
        }

        @SubscribeEvent
        public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
            invalidate(event.getEntity());
        }

        @SubscribeEvent
        public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            invalidate(event.getEntity());
        }

        @SubscribeEvent
        public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
            invalidate(event.getEntity());
        }

        @SubscribeEvent
        public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
            invalidate(event.getEntity());
        }
    }

    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ConfigEvents {

        private ConfigEvents() {
        }

        @SubscribeEvent
        public static void onLoad(ModConfigEvent.Loading event) {
            if (EssentialCraft5.MODID.equals(event.getConfig().getModId())) {
                GENERATION.incrementAndGet();
            }
        }

        @SubscribeEvent
        public static void onReload(ModConfigEvent.Reloading event) {
            if (EssentialCraft5.MODID.equals(event.getConfig().getModId())) {
                GENERATION.incrementAndGet();
            }
        }
    }
}
