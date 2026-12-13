package com.flameforge.essentialcraft5.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

// 键名和结构与 1.20.1 的物品 NBT 一样，旧存档里的物品升级后不用再迁移就能读。
// 写一律用 edit / remove：组件在物品副本之间共享，原地改 peek 拿到的标签会把别的物品一起改掉，也不会触发同步。
public final class StackData {

    private static final DataComponentType<CustomData> TYPE = DataComponents.CUSTOM_DATA;

    private StackData() {
    }

    // 返回值不许改：可能是好几个物品共用的那一份
    @SuppressWarnings("deprecation")
    public static CompoundTag peek(ItemStack stack) {
        CustomData data = stack.get(TYPE);
        return data == null || data.isEmpty() ? new CompoundTag() : data.getUnsafe();
    }

    // 返回值不许改
    public static CompoundTag peek(ItemStack stack, String key) {
        return peek(stack).getCompound(key);
    }

    /** 和 1.20.1 的 getTag() 一样：没有数据时为 null。返回值不许改 */
    @Nullable
    @SuppressWarnings("deprecation")
    public static CompoundTag peekOrNull(ItemStack stack) {
        CustomData data = stack.get(TYPE);
        return data == null || data.isEmpty() ? null : data.getUnsafe();
    }

    /** 和 1.20.1 的 getTagElement(key) 一样：没有或不是复合标签时为 null。返回值不许改 */
    @Nullable
    public static CompoundTag peekOrNull(ItemStack stack, String key) {
        CompoundTag tag = peekOrNull(stack);
        return tag != null && tag.contains(key, Tag.TAG_COMPOUND) ? tag.getCompound(key) : null;
    }

    public static boolean has(ItemStack stack, String key) {
        CustomData data = stack.get(TYPE);
        return data != null && data.contains(key);
    }

    /** 有没有本模组的数据（只看 custom_data，不管耐久、名字这些） */
    public static boolean hasAny(ItemStack stack) {
        CustomData data = stack.get(TYPE);
        return data != null && !data.isEmpty();
    }

    /** 拿一份副本改，改完整份写回；改空了就去掉这个组件 */
    public static void edit(ItemStack stack, Consumer<CompoundTag> fn) {
        CustomData.update(TYPE, stack, fn);
    }

    /** 改子标签。子标签不存在时新建，改完是空的也照样留着（和 1.20.1 的 getOrCreateTagElement 一致） */
    public static void edit(ItemStack stack, String key, Consumer<CompoundTag> fn) {
        edit(stack, tag -> {
            CompoundTag child = tag.getCompound(key);
            fn.accept(child);
            tag.put(key, child);
        });
    }

    public static void set(ItemStack stack, @Nullable CompoundTag tag) {
        if (tag == null || tag.isEmpty()) {
            stack.remove(TYPE);
        } else {
            CustomData.set(TYPE, stack, tag);
        }
    }

    public static void remove(ItemStack stack, String... keys) {
        if (!hasAny(stack)) {
            return;
        }
        edit(stack, tag -> {
            for (String key : keys) {
                tag.remove(key);
            }
        });
    }

    public static void clear(ItemStack stack) {
        stack.remove(TYPE);
    }

    // 数据每改一次都换一个新对象，所以按引用比（!=）就知道变没变
    @Nullable
    public static Object identity(ItemStack stack) {
        return stack.get(TYPE);
    }

    /** 没有任何附加数据（相当于 1.20.1 的 !hasTag()：耐久、名字、附魔也算附加数据） */
    public static boolean isPlain(ItemStack stack) {
        return stack.isComponentsPatchEmpty();
    }

    public static boolean sameItemSameData(ItemStack a, ItemStack b) {
        return ItemStack.isSameItemSameComponents(a, b);
    }

    /** 把 from 的全部附加数据原样搬到 to，to 原来的附加数据丢掉（相当于 1.20.1 的 to.setTag(from.getTag().copy())） */
    public static void copyAll(ItemStack from, ItemStack to) {
        resetPatch(to);
        to.applyComponents(from.getComponentsPatch());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void resetPatch(ItemStack stack) {
        for (Map.Entry<DataComponentType<?>, Optional<?>> entry : stack.getComponentsPatch().entrySet()) {
            DataComponentType type = entry.getKey();
            // 设回原型上的值时补丁里那一项会被去掉
            stack.set(type, stack.getPrototype().get(type));
        }
    }

    public static CompoundTag save(ItemStack stack, HolderLookup.Provider registries) {
        return stack.isEmpty() ? new CompoundTag() : (CompoundTag) stack.save(registries);
    }

    /** 读物品，两种格式都认：1.20.1 的 {id, Count, tag} 先过升级器。读不出来时为空物品 */
    public static ItemStack load(CompoundTag tag, HolderLookup.Provider registries) {
        return LegacyItems.parse(registries, tag);
    }

    /** 全部附加数据编码成 NBT 以后的字节数，相当于 1.20.1 的 getTag().sizeInBytes() */
    public static int encodedSize(ItemStack stack, HolderLookup.Provider registries) {
        DataComponentPatch patch = stack.getComponentsPatch();
        if (patch.isEmpty()) {
            return 0;
        }
        return DataComponentPatch.CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE, registries), patch)
                .result()
                .map(Tag::sizeInBytes)
                .orElse(0);
    }
}
