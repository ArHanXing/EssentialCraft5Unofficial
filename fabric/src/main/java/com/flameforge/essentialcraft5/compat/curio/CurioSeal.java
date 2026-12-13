package com.flameforge.essentialcraft5.compat.curio;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.event.CurioSealEvent;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.network.S2CCurioSealPacket;
import com.flameforge.essentialcraft5.registry.ECTags;
import com.flameforge.essentialcraft5.shim.common.MinecraftForge;
import com.flameforge.essentialcraft5.shim.curios.api.CuriosApi;
import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.flameforge.essentialcraft5.shim.curios.api.SlotResult;
import com.flameforge.essentialcraft5.shim.curios.api.event.CurioEquipEvent;
import com.flameforge.essentialcraft5.shim.curios.api.type.capability.ICuriosItemHandler;
import com.flameforge.essentialcraft5.shim.curios.api.type.inventory.ICurioStacksHandler;
import com.flameforge.essentialcraft5.shim.curios.api.type.inventory.IDynamicStackHandler;
import com.flameforge.essentialcraft5.shim.event.TickEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerEvent;
import com.flameforge.essentialcraft5.shim.event.server.ServerStoppedEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import com.flameforge.essentialcraft5.shim.eventbus.api.EventPriority;
import com.flameforge.essentialcraft5.shim.eventbus.api.SubscribeEvent;
import com.flameforge.essentialcraft5.shim.fml.common.Mod;
import com.flameforge.essentialcraft5.shim.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.NonNullList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import org.apache.commons.lang3.tuple.ImmutableTriple;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CurioSeal {

    // 终端包传的是枚举序号，保留原来的顺序。
    public enum Availability {
        AVAILABLE,
        DISABLED,
        CURIOS_VERSION,
        MIXIN_MISSING
    }

    public static final TagKey<Item> EXEMPT = ECTags.modItem("curio_seal_exempt");

    private static final Logger LOGGER = LoggerFactory.getLogger("essentialcraft5/curio_seal");

    private static final class Entry {
        final ServerPlayer player;

        final Map<UUID, Long> sources = new LinkedHashMap<>();
        final Map<UUID, String> names = new LinkedHashMap<>();
        boolean sealed;
        long sealedAt;
        boolean namesDirty;

        List<String> sentNames = List.of();
        int sentMore;

        Entry(ServerPlayer player) {
            this.player = player;
        }
    }

    private static final Map<UUID, Entry> ENTRIES = new HashMap<>();
    // 重生后可能复用实体 id，只有原对象还受压制。
    private static volatile Set<Player> sealedServer = Set.of();

    private record Scope(Thread thread, int entityId, ICuriosItemHandler real, @Nullable Scope previous) {
    }

    private static final ThreadLocal<Scope> SCOPE = new ThreadLocal<>();
    private static final ThreadLocal<int[]> UNFILTERED = ThreadLocal.withInitial(() -> new int[1]);

    @Nullable
    private static volatile Set<Item> testExempt;

    private CurioSeal() {
    }

    public static Availability availability() {
        if (!CurioSealConfig.values().enabled()) {
            return Availability.DISABLED;
        }
        CurioSealMixinStatus.Gate gate = CurioSealMixinStatus.gate();
        if (gate == CurioSealMixinStatus.Gate.UNKNOWN) {
            return Availability.MIXIN_MISSING;
        }
        if (gate != CurioSealMixinStatus.Gate.ACCEPTED) {
            return Availability.CURIOS_VERSION;
        }
        if (!CurioSealMixinStatus.allApplied()) {
            return Availability.MIXIN_MISSING;
        }
        return Availability.AVAILABLE;
    }

    public static boolean noOneSealed() {
        return sealedServer.isEmpty() && CurioSealClientState.isEmpty();
    }

    public static boolean isSealed(@Nullable LivingEntity entity) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        if (player.level().isClientSide) {
            return !CurioSealClientState.isEmpty() && CurioSealClientState.isSealed(player.getId());
        }
        Set<Player> sealed = sealedServer;
        return !sealed.isEmpty() && sealed.contains(player);
    }

    public static boolean maskTrinkets(@Nullable LivingEntity entity) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        return player.level().isClientSide ? CurioSealClientState.marked(player.getUUID()) : isSealed(player);
    }

    public static boolean isExempt(ItemStack stack) {
        Set<Item> override = testExempt;
        return override != null && override.contains(stack.getItem()) || stack.is(EXEMPT);
    }

    public static boolean isSealedStack(@Nullable LivingEntity entity, ItemStack stack) {
        return !stack.isEmpty() && !noOneSealed() && isSealed(entity) && !isExempt(stack);
    }

    public static long now(MinecraftServer server) {
        return server.getTickCount();
    }

    public static void hold(ServerPlayer target, ServerPlayer source, long untilTick) {
        if (target instanceof FakePlayer || availability() != Availability.AVAILABLE) {
            return;
        }
        Entry entry = ENTRIES.get(target.getUUID());
        if (entry != null && entry.player != target) {
            releaseEntry(entry, null);
            entry = null;
        }
        if (entry == null) {
            entry = new Entry(target);
            ENTRIES.put(target.getUUID(), entry);
        }
        entry.sources.put(source.getUUID(), untilTick);
        String name = source.getGameProfile().getName();
        if (!name.equals(entry.names.put(source.getUUID(), name))) {
            entry.namesDirty = true;
        }
    }

    public static void drop(ServerPlayer target, UUID source) {
        Entry entry = ENTRIES.get(target.getUUID());
        if (entry != null && entry.player == target) {
            entry.sources.remove(source);
            if (entry.names.remove(source) != null) {
                entry.namesDirty = true;
            }
        }
    }

    public static void dropEverywhere(UUID source) {
        for (Entry entry : ENTRIES.values()) {
            entry.sources.remove(source);
            if (entry.names.remove(source) != null) {
                entry.namesDirty = true;
            }
        }
    }

    public static void resolve(MinecraftServer server, long now) {
        resolveInternal(now, null);
    }

    public static void resolveForTest(long now, ServerPlayer... targets) {
        Set<UUID> only = new HashSet<>();
        for (ServerPlayer target : targets) {
            only.add(target.getUUID());
        }
        resolveInternal(now, only);
    }

    private static void resolveInternal(long now, @Nullable Set<UUID> only) {
        if (ENTRIES.isEmpty()) {
            return;
        }
        boolean available = availability() == Availability.AVAILABLE;
        int minHold = CurioSealConfig.values().minHoldTicks();
        for (Entry entry : new ArrayList<>(ENTRIES.values())) {
            if (only != null && !only.contains(entry.player.getUUID())) {
                continue;
            }
            entry.sources.entrySet().removeIf(source -> {
                if (source.getValue() < now) {
                    entry.names.remove(source.getKey());
                    entry.namesDirty = true;
                    return true;
                }
                return false;
            });
            boolean want = available && !entry.sources.isEmpty();
            if (want && !entry.sealed) {
                seal(entry, now);
            } else if (!want && entry.sealed) {
                if (!available || (now - entry.sealedAt >= minHold && !entry.player.isDeadOrDying())) {
                    unseal(entry, entry.player);
                }
            } else if (entry.sealed && entry.namesDirty) {
                List<String> names = displayNames(entry);
                int more = moreNames(entry, names);
                if (!names.equals(entry.sentNames) || more != entry.sentMore) {
                    entry.sentNames = names;
                    entry.sentMore = more;
                    S2CCurioSealPacket.sendNames(entry.player, names, more);
                }
            }
            entry.namesDirty = false;
            if (!entry.sealed && entry.sources.isEmpty()) {
                ENTRIES.remove(entry.player.getUUID(), entry);
            }
        }
    }

    private static void seal(Entry entry, long now) {
        entry.sealed = true;
        entry.sealedAt = now;
        updateSealedSet(entry.player, true);
        CuriosCompat.invalidate(entry.player);
        List<String> names = displayNames(entry);
        int more = moreNames(entry, names);
        entry.sentNames = names;
        entry.sentMore = more;
        CurioSealSignal.broadcast(entry.player, true);
        S2CCurioSealPacket.sendState(entry.player, true, names, more);
        SealSlotKeeper.reconcile(entry.player);
        MinecraftForge.EVENT_BUS.post(new CurioSealEvent(entry.player, true, List.copyOf(entry.sources.keySet()), names, more));
    }

    private static void unseal(Entry entry, @Nullable ServerPlayer notify) {
        if (notify == entry.player) {
            SealSlotKeeper.reconcile(entry.player);
        }
        SealSlotKeeper.forget(entry.player);
        entry.sealed = false;
        updateSealedSet(entry.player, false);
        CurioSlotCaches.resetAll(entry.player);
        if (notify != null) {
            CurioSealSignal.broadcast(notify, false);
            S2CCurioSealPacket.sendState(notify, false, List.of(), 0);
            MinecraftForge.EVENT_BUS.post(new CurioSealEvent(notify, false, List.of(), List.of(), 0));
        }
    }

    private static void releaseEntry(Entry entry, @Nullable ServerPlayer notify) {
        if (entry.sealed) {
            unseal(entry, notify);
        }
        ENTRIES.remove(entry.player.getUUID(), entry);
    }

    private static void updateSealedSet(Player player, boolean sealed) {
        Set<Player> current = sealedServer;
        if (current.contains(player) == sealed) {
            return;
        }
        Set<Player> next = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        next.addAll(current);
        if (sealed) {
            next.add(player);
        } else {
            next.remove(player);
        }
        sealedServer = next.isEmpty() ? Set.of() : Collections.unmodifiableSet(next);
    }

    // 事件保留全部来源，提示名单去掉玩家自己。
    private static List<String> displayNames(Entry entry) {
        UUID self = entry.player.getUUID();
        List<String> names = new ArrayList<>(entry.names.size());
        for (Map.Entry<UUID, String> source : entry.names.entrySet()) {
            if (!source.getKey().equals(self)) {
                names.add(source.getValue());
            }
        }
        return names.size() > S2CCurioSealPacket.MAX_NAMES ? List.copyOf(names.subList(0, S2CCurioSealPacket.MAX_NAMES)) : List.copyOf(names);
    }

    private static int moreNames(Entry entry, List<String> shown) {
        int others = entry.names.size() - (entry.names.containsKey(entry.player.getUUID()) ? 1 : 0);
        return Math.max(0, others - shown.size());
    }

    public static List<String> sourceNames(ServerPlayer target) {
        Entry entry = ENTRIES.get(target.getUUID());
        return entry == null || entry.player != target || !entry.sealed ? List.of() : displayNames(entry);
    }

    public static int moreSources(ServerPlayer target) {
        Entry entry = ENTRIES.get(target.getUUID());
        return entry == null || entry.player != target || !entry.sealed ? 0 : moreNames(entry, displayNames(entry));
    }

    public static Map<UUID, String> sourcesOf(ServerPlayer target) {
        Entry entry = ENTRIES.get(target.getUUID());
        return entry == null || entry.player != target ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(entry.names));
    }

    public static Consumer<ICuriosItemHandler> masking(Consumer<ICuriosItemHandler> original) {
        if (noOneSealed()) {
            return original;
        }
        return handler -> {
            LivingEntity wearer = handler.getWearer();
            if (!isSealed(wearer)) {
                original.accept(handler);
                return;
            }
            SealedCuriosView view = new SealedCuriosView(handler);
            if (wearer.level().isClientSide) {
                original.accept(view);
                return;
            }
            Scope previous = SCOPE.get();
            SCOPE.set(new Scope(Thread.currentThread(), wearer.getId(), handler, previous));
            try {
                original.accept(view);
            } finally {
                if (previous == null) {
                    SCOPE.remove();
                } else {
                    SCOPE.set(previous);
                }
            }
        };
    }

    public static <R> Function<ICuriosItemHandler, R> maskingFn(Function<ICuriosItemHandler, R> original) {
        if (noOneSealed()) {
            return original;
        }
        return handler -> isSealed(handler.getWearer()) ? original.apply(new SealedCuriosView(handler)) : original.apply(handler);
    }

    // 濒死时即使查背包也不能让被封的饰品重新生效。
    public static <R> Function<ICuriosItemHandler, R> unfilteredFn(Function<ICuriosItemHandler, R> original) {
        if (noOneSealed()) {
            return original;
        }
        return handler -> {
            LivingEntity wearer = handler.getWearer();
            if (wearer != null && wearer.isDeadOrDying()) {
                return original.apply(handler);
            }
            int[] depth = UNFILTERED.get();
            depth[0]++;
            try {
                return original.apply(handler);
            } finally {
                depth[0]--;
            }
        };
    }

    public static boolean hiddenFromQueries(@Nullable LivingEntity wearer, ItemStack stack) {
        return shouldFilter(wearer) && !isExempt(stack);
    }

    private static boolean shouldFilter(@Nullable LivingEntity wearer) {
        return !noOneSealed() && isSealed(wearer) && UNFILTERED.get()[0] == 0;
    }

    @Nullable
    public static Optional<SlotResult> filterFirst(ICuriosItemHandler handler, @Nullable Optional<SlotResult> result, Item item) {
        if (result == null || result.isEmpty() || !shouldFilter(handler.getWearer()) || isExempt(result.get().stack())) {
            return null;
        }
        return firstExempt(handler, stack -> stack.getItem() == item);
    }

    @Nullable
    public static Optional<SlotResult> filterFirst(ICuriosItemHandler handler, @Nullable Optional<SlotResult> result, Predicate<ItemStack> filter) {
        if (result == null || result.isEmpty() || !shouldFilter(handler.getWearer()) || isExempt(result.get().stack())) {
            return null;
        }
        return firstExempt(handler, filter);
    }

    private static Optional<SlotResult> firstExempt(ICuriosItemHandler handler, Predicate<ItemStack> match) {
        LivingEntity wearer = handler.getWearer();
        for (Map.Entry<String, ICurioStacksHandler> entry : handler.getCurios().entrySet()) {
            IDynamicStackHandler stacks = entry.getValue().getStacks();
            NonNullList<Boolean> renders = entry.getValue().getRenders();
            for (int i = 0; i < stacks.getSlots(); i++) {
                ItemStack stack = stacks.getStackInSlot(i);
                if (!stack.isEmpty() && isExempt(stack) && match.test(stack)) {
                    return Optional.of(new SlotResult(new SlotContext(entry.getKey(), wearer, i, false,
                            renders.size() > i && renders.get(i)), stack));
                }
            }
        }
        return Optional.empty();
    }

    @Nullable
    public static List<SlotResult> filterAll(ICuriosItemHandler handler, @Nullable List<SlotResult> result) {
        if (result == null || result.isEmpty() || !shouldFilter(handler.getWearer())) {
            return null;
        }
        List<SlotResult> kept = new ArrayList<>(result.size());
        for (SlotResult slot : result) {
            if (isExempt(slot.stack())) {
                kept.add(slot);
            }
        }
        return kept.size() == result.size() ? null : kept;
    }

    @Nullable
    public static Optional<SlotResult> filterSlot(ICuriosItemHandler handler, @Nullable Optional<SlotResult> result) {
        if (result == null || result.isEmpty() || !shouldFilter(handler.getWearer()) || isExempt(result.get().stack())) {
            return null;
        }
        return Optional.empty();
    }

    @Nullable
    public static Integer filterFortune(ICuriosItemHandler handler, @Nullable LootContext lootContext) {
        if (!shouldFilter(handler.getWearer())) {
            return null;
        }
        int level = 0;
        for (SlotResult slot : exemptSlots(handler)) {
            level += CuriosApi.getCurio(slot.stack()).map(curio -> curio.getFortuneLevel(slot.slotContext(), lootContext)).orElse(0);
        }
        return level;
    }

    @Nullable
    public static Integer filterLooting(ICuriosItemHandler handler, DamageSource source, LivingEntity target, int baseLooting) {
        if (!shouldFilter(handler.getWearer())) {
            return null;
        }
        int level = 0;
        for (SlotResult slot : exemptSlots(handler)) {
            level += CuriosApi.getCurio(slot.stack())
                    .map(curio -> curio.getLootingLevel(slot.slotContext(), source, target, baseLooting)).orElse(0);
        }
        return level;
    }

    private static List<SlotResult> exemptSlots(ICuriosItemHandler handler) {
        LivingEntity wearer = handler.getWearer();
        List<SlotResult> out = new ArrayList<>();
        for (Map.Entry<String, ICurioStacksHandler> entry : handler.getCurios().entrySet()) {
            IDynamicStackHandler stacks = entry.getValue().getStacks();
            NonNullList<Boolean> renders = entry.getValue().getRenders();
            for (int i = 0; i < stacks.getSlots(); i++) {
                ItemStack stack = stacks.getStackInSlot(i);
                if (!stack.isEmpty() && isExempt(stack)) {
                    out.add(new SlotResult(new SlotContext(entry.getKey(), wearer, i, false, renders.size() > i && renders.get(i)), stack));
                }
            }
        }
        return out;
    }

    @Nullable
    public static Optional<ImmutableTriple<String, Integer, ItemStack>> filterLegacy(
            LivingEntity entity, @Nullable Optional<ImmutableTriple<String, Integer, ItemStack>> result, Predicate<ItemStack> filter) {
        if (result == null || result.isEmpty() || !shouldFilter(entity) || isExempt(result.get().getRight())) {
            return null;
        }
        return CuriosApi.getCuriosInventory(entity).resolve()
                .flatMap(handler -> firstExempt(handler, filter))
                .map(slot -> ImmutableTriple.of(slot.slotContext().identifier(), slot.slotContext().index(), slot.stack()));
    }

    @Nullable
    public static Optional<ImmutableTriple<String, Integer, ItemStack>> filterLegacy(
            LivingEntity entity, @Nullable Optional<ImmutableTriple<String, Integer, ItemStack>> result, Item item) {
        return filterLegacy(entity, result, stack -> stack.getItem() == item);
    }

    @Nullable
    public static ItemStack realStackForSync(int entityId, String curioId, int slot) {
        Scope current = SCOPE.get();
        if (current == null || current.thread() != Thread.currentThread() || current.entityId() != entityId || curioId == null) {
            return null;
        }
        ICurioStacksHandler handler = current.real().getCurios().get(curioId);
        if (handler == null) {
            return null;
        }
        IDynamicStackHandler stacks = handler.getStacks();
        if (slot < 0 || slot >= stacks.getSlots()) {
            return null;
        }
        ItemStack real = stacks.getStackInSlot(slot);
        return real.isEmpty() || isExempt(real) ? null : real.copy();
    }

    public static void setExemptForTest(Item... items) {
        testExempt = Set.copyOf(Arrays.asList(items));
    }

    public static void clearTestOverrides() {
        testExempt = null;
    }

    public static void releaseForTest(ServerPlayer player) {
        Entry entry = ENTRIES.get(player.getUUID());
        if (entry != null) {
            releaseEntry(entry, null);
        }
    }

    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class CurioSealEvents {
        private CurioSealEvents() {
        }

        @SubscribeEvent
        public static void onCurioSealServerTick(TickEvent.ServerTickEvent event) {
            if (event.phase == TickEvent.Phase.END && !ENTRIES.isEmpty()) {
                resolve(event.getServer(), now(event.getServer()));
            }
        }

        @SubscribeEvent
        public static void onCurioSealLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                Entry entry = ENTRIES.get(player.getUUID());
                if (entry != null) {
                    releaseEntry(entry, null);
                }
                dropEverywhere(player.getUUID());
            }
        }

        @SubscribeEvent
        public static void onCurioSealRespawn(PlayerEvent.PlayerRespawnEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                Entry entry = ENTRIES.get(player.getUUID());
                if (entry != null && entry.player != player) {
                    releaseEntry(entry, entry.sealed ? player : null);
                }
            }
        }

        @SubscribeEvent
        public static void onCurioSealChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                Entry entry = ENTRIES.get(player.getUUID());
                if (entry != null) {
                    releaseEntry(entry, entry.sealed ? player : null);
                }
            }
        }

        @SubscribeEvent
        public static void onCurioSealLogin(PlayerEvent.PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof ServerPlayer player && isSealed(player)) {
                new CurioSealSignal(player.getUUID(), true).send(player);
                S2CCurioSealPacket.sendState(player, true, sourceNames(player), moreSources(player));
            }
        }

        @SubscribeEvent
        public static void onCurioSealStartTracking(PlayerEvent.StartTracking event) {
            if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer tracker && isSealed(target)) {
                new CurioSealSignal(target.getUUID(), true).send(tracker);
                S2CCurioSealPacket.sendTo(tracker, target);
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void onCurioSealEquipCheck(CurioEquipEvent event) {
            if (noOneSealed() || event.getResult() != Event.Result.DEFAULT) {
                return;
            }
            SlotContext context = event.getSlotContext();
            if (!isSealed(context.entity())) {
                return;
            }
            int[] depth = UNFILTERED.get();
            depth[0]++;
            boolean allowed;
            try {
                allowed = CuriosApi.getCurio(event.getStack()).map(curio -> curio.canEquip(context)).orElse(true);
            } finally {
                depth[0]--;
            }
            if (!allowed) {
                event.setResult(Event.Result.DENY);
            }
        }

        @SubscribeEvent
        public static void onCurioSealServerStopped(ServerStoppedEvent event) {
            ENTRIES.clear();
            SealSlotKeeper.clear();
            sealedServer = Set.of();
            SCOPE.remove();
            UNFILTERED.remove();
        }
    }

    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class CurioSealModEvents {
        private CurioSealModEvents() {
        }

        @SubscribeEvent
        public static void onCurioSealLoadComplete(FMLLoadCompleteEvent event) {
            event.enqueueWork(CurioSeal::verifyMixins);
        }
    }

    static void verifyMixins() {
        CurioSealMixinStatus.verifyVersion();
        List<String> problems = CurioSealMixinStatus.problems();
        if (!problems.isEmpty()) {
            LOGGER.warn("Curio Seal Field is unavailable ({})", problems);
        }
    }
}
