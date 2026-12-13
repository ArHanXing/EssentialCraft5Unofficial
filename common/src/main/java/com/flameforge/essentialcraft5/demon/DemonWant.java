package com.flameforge.essentialcraft5.demon;

import com.flameforge.essentialcraft5.item.CapturedSoulItem;
import com.flameforge.essentialcraft5.registry.ECDemonic;
import com.flameforge.essentialcraft5.registry.ECTags;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

// 会损坏的物品要满耐久：原作 isItemEqual 比 meta，1.12 的 meta 就是耐久；any_damage 对应原作的通配条目（四种枪）。
// 不比 NBT（原作要完全相同）：改过名、带附魔、头颅带不带 SkullOwner、哪张已填充地图都收。
// 任意灵魂要真记着一种实体；投放格只有一格，不同实体的灵魂叠不到一起，实际要交的是同一种实体的灵魂。
// 任意灵魂存档时照物品需求写 captured_soul，读回来还是任意灵魂；交易池文件里不能这样写，只由代码生成。
public record DemonWant(@Nullable Item item, @Nullable ResourceLocation soul, int count, boolean anyDamage) {

    private static final String TAG_ITEM = "item";
    private static final String TAG_SOUL = "soul";
    private static final String TAG_COUNT = "count";
    private static final String TAG_ANY_DAMAGE = "any_damage";

    public static DemonWant item(Item item, int count, boolean anyDamage) {
        return new DemonWant(item, null, Math.max(1, count), anyDamage);
    }

    // 投放格只有一格，NBT 各不一样的两件叠不进去，所以 DEMON_UNSTACKABLE 里的只算 1 件。
    // 要等标签绑定以后才准；交易池文件读入时还没绑定，那里只按一组夹。
    public static int deliverLimit(Item item) {
        ItemStack stack = new ItemStack(item);
        return stack.is(ECTags.DEMON_UNSTACKABLE) ? 1 : stack.getMaxStackSize();
    }

    public static DemonWant soul(ResourceLocation entity, int count) {
        return new DemonWant(null, entity, Math.max(1, count), false);
    }

    public static DemonWant anySoul(int count) {
        return new DemonWant(ECDemonic.CAPTURED_SOUL.get(), null, Math.max(1, Math.min(count, DemonTrades.MAX_SOUL_COUNT)), false);
    }

    public boolean isSoul() {
        return soul != null;
    }

    public boolean isAnySoul() {
        return soul == null && item != null && item == ECDemonic.CAPTURED_SOUL.get();
    }

    public boolean matches(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (soul != null) {
            return soul.equals(CapturedSoulItem.entityId(stack));
        }
        if (isAnySoul()) {
            return stack.is(item) && CapturedSoulItem.entityId(stack) != null;
        }
        return item != null && stack.is(item) && (anyDamage || !stack.isDamageableItem() || stack.getDamageValue() == 0);
    }

    public boolean needsFullDurability() {
        return soul == null && !anyDamage && item != null && new ItemStack(item).isDamageableItem();
    }

    public ItemStack displayStack() {
        if (soul != null) {
            return CapturedSoulItem.of(soul, count);
        }
        return item == null ? ItemStack.EMPTY : new ItemStack(item, count);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (soul != null) {
            tag.putString(TAG_SOUL, soul.toString());
        } else if (item != null) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (id != null) {
                tag.putString(TAG_ITEM, id.toString());
            }
            if (anyDamage) {
                tag.putBoolean(TAG_ANY_DAMAGE, true);
            }
        }
        tag.putInt(TAG_COUNT, count);
        return tag;
    }

    // 物品数量夹到 deliverLimit：投放格放不下就永远交不成，超过 127 时同步过去的数量也会写错。
    // 改过 NBT、指令召出、召唤后堆叠上限被调小的，还有早先版本给已填充地图开过的 × 2 贵价，都靠这里夹回来。
    @Nullable
    public static DemonWant load(CompoundTag tag) {
        int count = Math.max(1, tag.getInt(TAG_COUNT));
        if (tag.contains(TAG_SOUL, Tag.TAG_STRING)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString(TAG_SOUL));
            if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
                // 灵魂刻刀再也收不到这种灵魂，留着只能打发走
                return null;
            }
            return soul(id, Math.min(count, DemonTrades.MAX_SOUL_COUNT));
        }
        if (tag.contains(TAG_ITEM, Tag.TAG_STRING)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString(TAG_ITEM));
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
                return null;
            }
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item == null || item == Items.AIR) {
                return null;
            }
            return item(item, Math.min(count, deliverLimit(item)), tag.getBoolean(TAG_ANY_DAMAGE));
        }
        return null;
    }

    @Nullable
    public static DemonWant fromDisplay(ItemStack stack, boolean anyDamage) {
        if (stack.isEmpty()) {
            return null;
        }
        if (stack.is(ECDemonic.CAPTURED_SOUL.get())) {
            // 同步来的灵魂没写实体 = 任意灵魂（anySoul 的 displayStack 就是一堆空的被俘灵魂）
            ResourceLocation id = CapturedSoulItem.entityId(stack);
            return id == null ? anySoul(stack.getCount()) : soul(id, stack.getCount());
        }
        return item(stack.getItem(), stack.getCount(), anyDamage);
    }
}
