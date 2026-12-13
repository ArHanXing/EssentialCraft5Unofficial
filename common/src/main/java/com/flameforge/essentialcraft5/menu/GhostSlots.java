package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.api.IItemFilter;
import com.flameforge.essentialcraft5.data.LegacyItems;
import com.flameforge.essentialcraft5.data.StackData;
import com.google.common.hash.Hashing;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

// 样本有体积上限：幽灵格能零成本复制数据，一本 100 KB 的书放 9 次、再套一层过滤器就是 8 MB 的区块炸弹。
// 大于 MAX_SAMPLE_BYTES 的样本只留物品 id + 内容哈希；过滤器物品例外，套娃要读里面的样本，靠总量上限和 ItemFilters.MAX_DEPTH 压住。
// 1.20.1 存下的哈希样本按 NBT 字符串算的哈希，读得出来但不会再匹配。
public final class GhostSlots {

    public static final int MAX_SAMPLE_BYTES = 512;
    public static final int MAX_ITEM_BYTES = 8192;
    public static final String HASHED_KEY = "ec5_hashed_sample";

    private static final String ITEM = "item";
    private static final String ID = "id";
    private static final String HASH = "hash";
    private static final String DAMAGE = "damage";

    private GhostSlots() {
    }

    public static boolean handleClick(AbstractContainerMenu menu, int slotId, int button, ClickType type, Player player) {
        if (slotId < 0 || slotId >= menu.slots.size()) {
            return false;
        }
        Slot slot = menu.slots.get(slotId);
        if (slot instanceof GhostSlot ghost) {
            switch (type) {
                case PICKUP -> {
                    ItemStack carried = menu.getCarried();
                    if (button == 0 && !carried.isEmpty()) {
                        ghost.setSample(carried);
                    } else if (button == 0 || button == 1) {
                        ghost.clearSample();
                    }
                }
                case QUICK_MOVE, THROW -> ghost.clearSample();
                case SWAP -> {
                    if (isInventoryButton(button)) {
                        ItemStack source = player.getInventory().getItem(button);
                        if (source.isEmpty()) {
                            ghost.clearSample();
                        } else {
                            ghost.setSample(source);
                        }
                    }
                }
                case QUICK_CRAFT -> {
                    // 拖拽是跨好几个包的状态机，交给原版；幽灵格 mayPlace 为假，原版自己会跳过
                    return false;
                }
                default -> {
                    // CLONE（创造中键）、PICKUP_ALL（双击收集）：对幽灵格什么都不做
                }
            }
            return true;
        }
        // 没有空着、肯收的幽灵格就交给原版：机器菜单可能还有真格子
        if (type == ClickType.QUICK_MOVE && slot.container instanceof Inventory && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            for (Slot target : menu.slots) {
                if (target instanceof GhostSlot ghost && !ghost.hasItem() && ghost.acceptsSample(stack)) {
                    ghost.setSample(stack);
                    return true;
                }
            }
        }
        return false;
    }

    /** SWAP 的按钮号是背包下标：快捷栏 0~8、副手 40 */
    private static boolean isInventoryButton(int button) {
        return Inventory.isHotbarSlot(button) || button == Inventory.SLOT_OFFHAND;
    }

    public static ItemStack sampleOf(ItemStack stack) {
        return sampleOf(stack, registries());
    }

    public static ItemStack sampleOf(ItemStack stack, HolderLookup.Provider registries) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (StackData.isPlain(stack) || isHashed(stack) || stack.getItem() instanceof IItemFilter
                || sampleSize(stack, registries) <= MAX_SAMPLE_BYTES) {
            return stack.copyWithCount(1);
        }
        Long hash = contentHash(stack.getComponentsPatch(), registries);
        if (hash == null) {
            return stack.copyWithCount(1);
        }
        return hashedSample(stack.getItem(), hash, stack.getDamageValue());
    }

    /**
     * 只数各组件的值，不数外层表和组件名：整份补丁按 {@link StackData#encodedSize} 量，光 custom_data 一层包装就多出约 150 字节，
     * 1.20.1 不到上限的小样本（例如记着下界坐标的绑定宝石）会被改存成哈希样本。
     */
    static int sampleSize(ItemStack stack, HolderLookup.Provider registries) {
        DataComponentPatch patch = stack.getComponentsPatch();
        if (patch.isEmpty()) {
            return 0;
        }
        return DataComponentPatch.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), patch)
                .result()
                .filter(CompoundTag.class::isInstance)
                .map(tag -> {
                    CompoundTag map = (CompoundTag) tag;
                    int size = 0;
                    for (String key : map.getAllKeys()) {
                        size += map.get(key).sizeInBytes();
                    }
                    return size;
                })
                .orElseGet(() -> StackData.encodedSize(stack, registries));
    }

    public static boolean isHashed(ItemStack sample) {
        CompoundTag tag = StackData.peekOrNull(sample);
        return tag != null && tag.contains(HASHED_KEY, Tag.TAG_COMPOUND);
    }

    // 64 位足够：撞上了也只是过滤器把一件别的物品当成样本，不会复制东西。
    @Nullable
    private static Long contentHash(DataComponentPatch patch, HolderLookup.Provider registries) {
        DataComponentPatch stripped = patch.forget(type -> type == DataComponents.DAMAGE);
        if (stripped.isEmpty()) {
            return hashText("");
        }
        return DataComponentPatch.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stripped)
                .result()
                .map(tag -> hashText(tag.getAsString()))
                .orElse(null);
    }

    private static long hashText(String text) {
        return Hashing.sha256().hashString(text, StandardCharsets.UTF_8).asLong();
    }

    private static final int HASH_CACHE_SIZE = 64;
    private static final ThreadLocal<Map<DataComponentPatch, Long>> HASH_CACHE = ThreadLocal.withInitial(
            () -> new LinkedHashMap<>(HASH_CACHE_SIZE * 2, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<DataComponentPatch, Long> eldest) {
                    return size() > HASH_CACHE_SIZE;
                }
            });

    // 不缓存时漏斗每 tick 对合成器 11 个槽逐个试插，每次都要把候选物品整份编码再算 SHA-256，装满长书的潜影盒一台机器就能拖垮 tick。
    // 补丁和组件值都不可变，直接当键不用拷贝；每个线程一份，服务端线程和客户端渲染线程各用各的。
    @Nullable
    private static Long cachedContentHash(ItemStack stack) {
        DataComponentPatch patch = stack.getComponentsPatch();
        Map<DataComponentPatch, Long> cache = HASH_CACHE.get();
        Long hit = cache.get(patch);
        if (hit != null) {
            return hit;
        }
        Long hash = contentHash(patch, registries());
        if (hash != null) {
            cache.put(patch, hash);
        }
        return hash;
    }

    public static boolean matches(ItemStack sample, ItemStack candidate) {
        return matches(sample, candidate, false, false);
    }

    public static boolean matches(ItemStack sample, ItemStack candidate, boolean ignoreDamage, boolean ignoreNbt) {
        if (sample.isEmpty() || candidate.isEmpty() || !candidate.is(sample.getItem())) {
            return false;
        }
        if (!ignoreNbt && !ignoreDamage && !isHashed(sample)) {
            return ItemStack.isSameItemSameComponents(sample, candidate);
        }
        return nbtMatches(sample, candidate, ignoreDamage, ignoreNbt);
    }

    // 比的是两边相对各自物品默认值的组件补丁，两种物品各自没改过的默认组件不算差别。
    public static boolean nbtMatches(ItemStack sample, ItemStack candidate, boolean ignoreDamage, boolean ignoreNbt) {
        if (sample.isEmpty() || candidate.isEmpty()) {
            return false;
        }
        if (ignoreNbt) {
            return true;
        }
        if (isHashed(sample)) {
            CompoundTag marker = StackData.peek(sample, HASHED_KEY);
            if (!ignoreDamage && candidate.getDamageValue() != marker.getInt(DAMAGE)) {
                return false;
            }
            // 哈希样本原本的附加数据超过 512 字节，没有附加数据的候选不可能是它；书的内容在原版组件里，不能只看自有数据
            if (StackData.isPlain(candidate)) {
                return false;
            }
            Long hash = cachedContentHash(candidate);
            return hash != null && hash == marker.getLong(HASH);
        }
        if (!ignoreDamage && sample.getDamageValue() != candidate.getDamageValue()) {
            return false;
        }
        return sameExceptDamage(sample.getComponentsPatch(), candidate.getComponentsPatch());
    }

    // 不拷贝：按标签比时漏斗每 tick 都要对候选物品问一遍
    private static boolean sameExceptDamage(DataComponentPatch a, DataComponentPatch b) {
        int size = sizeExceptDamage(a);
        if (size != sizeExceptDamage(b)) {
            return false;
        }
        if (size == 0) {
            return true;
        }
        // 两边去掉耐久后项数相同，a 的每一项在 b 里都有相等的值 = 两边的组件集合也相同
        for (Map.Entry<DataComponentType<?>, Optional<?>> entry : a.entrySet()) {
            if (entry.getKey() != DataComponents.DAMAGE && !Objects.equals(entry.getValue(), b.get(entry.getKey()))) {
                return false;
            }
        }
        return true;
    }

    private static int sizeExceptDamage(DataComponentPatch patch) {
        return patch.size() - (patch.get(DataComponents.DAMAGE) != null ? 1 : 0);
    }

    public static CompoundTag save(ItemStack sample) {
        return save(sample, registries());
    }

    public static CompoundTag save(ItemStack sample, HolderLookup.Provider registries) {
        CompoundTag out = new CompoundTag();
        if (sample.isEmpty()) {
            return out;
        }
        ItemStack normalized = sampleOf(sample, registries);
        if (isHashed(normalized)) {
            CompoundTag marker = StackData.peek(normalized, HASHED_KEY);
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(normalized.getItem());
            out.putString(ID, id.toString());
            out.putLong(HASH, marker.getLong(HASH));
            out.putInt(DAMAGE, marker.getInt(DAMAGE));
        } else {
            out.put(ITEM, StackData.save(normalized, registries));
        }
        return out;
    }

    // 1.20.1 存的物品先升级，再按现在的规则过一遍 sampleOf
    public static ItemStack load(CompoundTag tag) {
        return load(tag, registries());
    }

    public static ItemStack load(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.contains(ITEM, Tag.TAG_COMPOUND)) {
            return sampleOf(LegacyItems.parse(registries, tag.getCompound(ITEM)), registries);
        }
        if (tag.contains(ID, Tag.TAG_STRING) && tag.contains(HASH, Tag.TAG_LONG)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString(ID));
            Item item = id == null ? null : BuiltInRegistries.ITEM.get(id);
            if (item == null || item == Items.AIR) {
                return ItemStack.EMPTY;
            }
            return hashedSample(item, tag.getLong(HASH), tag.getInt(DAMAGE));
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack hashedSample(Item item, long hash, int damage) {
        ItemStack sample = new ItemStack(item);
        CompoundTag marker = new CompoundTag();
        marker.putLong(HASH, hash);
        marker.putInt(DAMAGE, damage);
        CompoundTag tag = new CompoundTag();
        tag.put(HASHED_KEY, marker);
        StackData.set(sample, tag);
        return sample;
    }

    /**
     * 调用方手里没有注册表时用的那份。服务端线程取服务端的；客户端取当前世界的，单人游戏里两边各有一套注册表，
     * 附魔这类组件只能用物品所在那一边的注册表编码，所以不能像 {@code CommonHooks.resolveLookup} 那样一律先取服务端的。
     * 都没有时只剩内置注册表。
     */
    private static HolderLookup.Provider registries() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.isSameThread()) {
            return server.registryAccess();
        }
        if (FMLEnvironment.dist.isClient() && ClientHooks.resolveLookup(Registries.ITEM) != null) {
            return new ClientRegistries();
        }
        return server != null ? server.registryAccess() : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    private static final class ClientRegistries implements HolderLookup.Provider {
        @Override
        public Stream<ResourceKey<? extends Registry<?>>> listRegistries() {
            return Stream.empty();
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> Optional<HolderLookup.RegistryLookup<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
            return Optional.ofNullable(ClientHooks.resolveLookup((ResourceKey<? extends Registry<T>>) key));
        }
    }
}
