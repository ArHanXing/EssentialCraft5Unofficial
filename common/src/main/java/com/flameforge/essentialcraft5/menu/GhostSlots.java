package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.api.IItemFilter;
import com.google.common.hash.Hashing;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

// 菜单覆盖 clicked 时先调 handleClick，返回 true 就 return；两端跑同一份逻辑（客户端预测），服务端结果再由原版菜单同步回来。
// 拖拽不经过这里，靠 GhostSlot.mayPlace 为假和菜单的 canDragTo 跳过幽灵格。
// 样本零成本复制 NBT，一本 100 KB 的书放 9 次再套一层过滤器就是 8 MB 的区块炸弹，所以大样本只存 id + 内容哈希，装样本的物品整个 NBT 有上限。
// 存档格式：普通样本 {item: {id, Count: 1b, tag}}，哈希样本 {id: "ns:path", hash: long, damage: int}；格子号之类的键由调用方自己加。
public final class GhostSlots {

    public static final int MAX_SAMPLE_BYTES = 512;
    public static final int MAX_ITEM_BYTES = 8192;
    public static final String HASHED_KEY = "ec5_hashed_sample";

    private static final String ITEM = "item";
    private static final String ID = "id";
    private static final String HASH = "hash";
    private static final String DAMAGE = "damage";
    // 哈希不算耐久、另外单独比：忽略耐久的高级过滤器要用
    private static final String DAMAGE_TAG = "Damage";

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

    // 过滤器物品整份保留：套娃要读它里面的样本，靠总量上限和两层上限压住
    public static ItemStack sampleOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        CompoundTag tag = stack.getTag();
        if (tag == null || isHashed(stack) || stack.getItem() instanceof IItemFilter || tag.sizeInBytes() <= MAX_SAMPLE_BYTES) {
            return stack.copyWithCount(1);
        }
        return hashedSample(stack.getItem(), contentHash(tag), stack.getDamageValue());
    }

    public static boolean isHashed(ItemStack sample) {
        CompoundTag tag = sample.getTag();
        return tag != null && tag.contains(HASHED_KEY, Tag.TAG_COMPOUND);
    }

    // 去掉 Damage、按键排好序的字符串形式，和存档里键的顺序无关。
    // 只取 SHA-256 前 64 位就够：撞上了也只是过滤器把别的物品当成样本，不会复制东西
    public static long contentHash(@Nullable CompoundTag tag) {
        CompoundTag stripped = withoutDamage(tag);
        String text = stripped == null ? "" : stripped.getAsString();
        return Hashing.sha256().hashString(text, StandardCharsets.UTF_8).asLong();
    }

    private static final int HASH_CACHE_SIZE = 64;
    private static final ThreadLocal<Map<CompoundTag, Long>> HASH_CACHE = ThreadLocal.withInitial(
            () -> new LinkedHashMap<>(HASH_CACHE_SIZE * 2, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<CompoundTag, Long> eldest) {
                    return size() > HASH_CACHE_SIZE;
                }
            });

    // 不缓存时漏斗每 tick 对合成器逐槽试插、下方漏斗每 tick 问能不能抽，每次都要把整份 NBT 转字符串再算 SHA-256，装满长书的潜影盒一台机器就能拖垮 tick。
    // 键是 tag.copy()，外面原地改了物品的 NBT 也弄不坏缓存；漏斗拷出来的物品和键共用同一批不可变的字符串标签，命中时开销通常只和标签个数有关。
    // 每个线程一份，服务端线程和客户端菜单的渲染线程各用各的。
    private static long cachedContentHash(CompoundTag tag) {
        Map<CompoundTag, Long> cache = HASH_CACHE.get();
        Long hit = cache.get(tag);
        if (hit != null) {
            return hit;
        }
        long hash = contentHash(tag);
        cache.put(tag.copy(), hash);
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
            return ItemStack.isSameItemSameTags(sample, candidate);
        }
        return nbtMatches(sample, candidate, ignoreDamage, ignoreNbt);
    }

    // 耐久要单独比：1.20.1 有耐久的物品一建出来就带 Damage:0，按标签比时两边是不同物品（打火石和火焰弹），
    // 整份比会把没损耗的新打火石当成 NBT 不同拒掉；按物品比的 matches 两边是同一种物品，不受影响
    public static boolean nbtMatches(ItemStack sample, ItemStack candidate, boolean ignoreDamage, boolean ignoreNbt) {
        if (sample.isEmpty() || candidate.isEmpty()) {
            return false;
        }
        if (ignoreNbt) {
            return true;
        }
        if (isHashed(sample)) {
            CompoundTag marker = Objects.requireNonNull(sample.getTag()).getCompound(HASHED_KEY);
            if (!ignoreDamage && candidate.getDamageValue() != marker.getInt(DAMAGE)) {
                return false;
            }
            // 哈希样本原本的 NBT 超过 512 字节，不带 NBT 的候选不可能是它
            return candidate.getTag() != null && cachedContentHash(candidate.getTag()) == marker.getLong(HASH);
        }
        if (!ignoreDamage && sample.getDamageValue() != candidate.getDamageValue()) {
            return false;
        }
        return sameExceptDamage(sample.getTag(), candidate.getTag());
    }

    // 不拷贝：按标签比时漏斗每 tick 都要问一遍，有耐久的候选每次都带 Damage，拷一份再删太浪费
    private static boolean sameExceptDamage(@Nullable CompoundTag a, @Nullable CompoundTag b) {
        int size = sizeExceptDamage(a);
        if (size != sizeExceptDamage(b)) {
            return false;
        }
        if (size == 0) {
            return true;
        }
        // 两边去掉 Damage 后键数相同，a 的每个键在 b 里都有相等的值 = 两边的键集合也相同
        for (String key : a.getAllKeys()) {
            if (!DAMAGE_TAG.equals(key) && !Objects.equals(a.get(key), b.get(key))) {
                return false;
            }
        }
        return true;
    }

    private static int sizeExceptDamage(@Nullable CompoundTag tag) {
        if (tag == null) {
            return 0;
        }
        return tag.size() - (tag.contains(DAMAGE_TAG) ? 1 : 0);
    }

    public static CompoundTag save(ItemStack sample) {
        CompoundTag out = new CompoundTag();
        if (sample.isEmpty()) {
            return out;
        }
        ItemStack normalized = sampleOf(sample);
        if (isHashed(normalized)) {
            CompoundTag marker = Objects.requireNonNull(normalized.getTag()).getCompound(HASHED_KEY);
            ResourceLocation id = ForgeRegistries.ITEMS.getKey(normalized.getItem());
            out.putString(ID, id == null ? "minecraft:air" : id.toString());
            out.putLong(HASH, marker.getLong(HASH));
            out.putInt(DAMAGE, marker.getInt(DAMAGE));
        } else {
            out.put(ITEM, normalized.save(new CompoundTag()));
        }
        return out;
    }

    public static ItemStack load(CompoundTag tag) {
        if (tag.contains(ITEM, Tag.TAG_COMPOUND)) {
            return sampleOf(ItemStack.of(tag.getCompound(ITEM)));
        }
        if (tag.contains(ID, Tag.TAG_STRING) && tag.contains(HASH, Tag.TAG_LONG)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString(ID));
            Item item = id == null ? null : ForgeRegistries.ITEMS.getValue(id);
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
        sample.setTag(tag);
        return sample;
    }

    @Nullable
    private static CompoundTag withoutDamage(@Nullable CompoundTag tag) {
        if (tag == null) {
            return null;
        }
        if (!tag.contains(DAMAGE_TAG)) {
            return tag.isEmpty() ? null : tag;
        }
        CompoundTag copy = tag.copy();
        copy.remove(DAMAGE_TAG);
        return copy.isEmpty() ? null : copy;
    }
}
