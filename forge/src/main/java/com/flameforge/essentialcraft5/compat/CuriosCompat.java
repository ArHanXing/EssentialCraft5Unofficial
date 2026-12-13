package com.flameforge.essentialcraft5.compat;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.compat.curio.CurioSeal;
import com.flameforge.essentialcraft5.config.ECConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.event.CurioChangeEvent;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

// 原作的 Baubles 全部换成 Curios（必需依赖，不判没装）；戒指槽由 curios/slots/ring.json 给到 2 格，SET 取最大值，别处给得更多照它们的。
// 热事件里一律用 has / find 走每玩家缓存，不遍历 Curios；缓存不含被禁用、装饰槽、被饰品封禁场压制的，服务端最长 MAX_CACHE_AGE tick 强制重建，客户端只在同一 tick 内有效。
// forEachEquipped 现查、含被禁用的，给 MRU 扣费、UBMRU 修正、MRU 抗性用；同种只生效一件：canEquip 里调 onlyOneEquipped，它读原始槽位。
// 属性修饰符用 Curios 传进 getAttributeModifiers 的 uuid，别每次 randomUUID（会越叠越多）；general.baubles.disabled 里的不生效、不进地牢池。
public final class CuriosCompat {

    public static final String RING = "ring";
    public static final String NECKLACE = "necklace";
    public static final String BELT = "belt";

    // CurioChangeEvent 漏掉的变化最多晚这么久生效
    public static final int MAX_CACHE_AGE = 20;

    public static final String DISABLED_TOOLTIP = "tooltip.essentialcraft5.curios.disabled";
    public static final String ONLY_ONE_TOOLTIP = "tooltip.essentialcraft5.curios.only_one";

    // stacks 是 Curios 槽里的栈本身，不是拷贝，改它就是改槽里的物品
    private record Snapshot(long builtAt, int generation, List<ItemStack> stacks, Map<Item, ItemStack> byItem) {
    }

    /** 服务端线程和客户端线程各用一份，不共享（单人游戏两边同时在跑） */
    private static final Map<Player, Snapshot> SERVER_CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Player, Snapshot> CLIENT_CACHE = new WeakHashMap<>();

    // 配置事件可能在别的线程发，所以只动这个计数
    private static volatile int configGeneration;
    private static boolean initialized;

    private CuriosCompat() {
    }

    // 必须在 ECConfig.register 之前调
    public static void init() {
        if (!initialized) {
            initialized = true;
            ECConfig.general(Config::define);
        }
    }

    // 每次现查，含被禁用的；热事件里查「戴没戴某件」用 has
    public static void forEachEquipped(LivingEntity entity, Consumer<ItemStack> action) {
        CuriosApi.getCuriosInventory(entity).ifPresent(inventory -> {
            IItemHandlerModifiable equipped = inventory.getEquippedCurios();
            for (int i = 0; i < equipped.getSlots(); i++) {
                ItemStack stack = equipped.getStackInSlot(i);
                // 被压制的饰品当不存在：储存物品不付电、MRU 抗性 / UBMRU 修正不算
                if (!stack.isEmpty() && !CurioSeal.isSealedStack(entity, stack)) {
                    action.accept(stack);
                }
            }
        });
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

    // 换装、登录、重生、换维度本类已经监听；别处直接改了 Curios 槽时手动调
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
        return snapshot.generation() == configGeneration && age >= 0 && age < (client ? 1 : MAX_CACHE_AGE);
    }

    private static Snapshot build(LivingEntity entity, long now) {
        int generation = configGeneration;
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

    // 给 ICurioItem#canEquip 用；装饰槽不生效，总是放行
    public static boolean onlyOneEquipped(SlotContext slotContext, ItemStack stack) {
        Item item = stack.getItem();
        return onlyOneEquipped(slotContext, other -> other.is(item));
    }

    public static boolean onlyOneEquipped(SlotContext slotContext, Predicate<ItemStack> sameKind) {
        LivingEntity entity = slotContext.entity();
        if (slotContext.cosmetic() || entity == null) {
            return true;
        }
        return CuriosApi.getCuriosInventory(entity).map(inventory -> {
            for (Map.Entry<String, ICurioStacksHandler> entry : inventory.getCurios().entrySet()) {
                IDynamicStackHandler stacks = entry.getValue().getStacks();
                boolean sameType = entry.getKey().equals(slotContext.identifier());
                for (int i = 0; i < stacks.getSlots(); i++) {
                    if (sameType && i == slotContext.index()) {
                        // 要放进去的这一格（换同种的另一件、Curios 读档时逐格校验）不算
                        continue;
                    }
                    ItemStack other = stacks.getStackInSlot(i);
                    if (!other.isEmpty() && sameKind.test(other)) {
                        return false;
                    }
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
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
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
            builder.comment("Special baubles (Curios items of this mod).", "特殊饰品（本模组的 Curios 饰品）").push("baubles");
            disabled = builder.comment(
                            "Item ids listed here have no effect when worn and are not generated in dungeon chests.",
                            "Useful on PvP servers, e.g. [\"essentialcraft5:zeta_amulet\", \"essentialcraft5:sigma_ring\"].",
                            "列在这里的饰品（注册名）戴着不生效，也不会出现在地牢箱子里。PvP 服可以关 ζ、σ")
                    .defineListAllowEmpty("disabled", List.of(), o -> o instanceof String s && ResourceLocation.tryParse(s) != null);
            builder.pop();
        }

        // 不用 ConfigValue.set：服务端配置会自动存盘，Forge 的文件监视器随后在后台重读整份文件，可能把测试刚设的值冲掉
        @Nullable
        static volatile Set<ResourceLocation> testDisabledOverride;

        // 测完必须在 finally 里传 null 恢复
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
            configGeneration++;
        }
    }

    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class CacheEvents {

        private CacheEvents() {
        }

        /** Curios 只在服务端发（每 tick 比对槽位，换了物品或 NBT 变了都会发） */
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

    // 可能在文件监视线程上发，只改计数
    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ConfigEvents {

        private ConfigEvents() {
        }

        @SubscribeEvent
        public static void onLoad(ModConfigEvent.Loading event) {
            if (EssentialCraft5.MODID.equals(event.getConfig().getModId())) {
                configGeneration++;
            }
        }

        @SubscribeEvent
        public static void onReload(ModConfigEvent.Reloading event) {
            if (EssentialCraft5.MODID.equals(event.getConfig().getModId())) {
                configGeneration++;
            }
        }
    }
}
