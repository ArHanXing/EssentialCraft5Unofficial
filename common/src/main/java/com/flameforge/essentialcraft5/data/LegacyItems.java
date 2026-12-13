package com.flameforge.essentialcraft5.data;

import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.ItemStack;

/**
 * 1.20.1 存下来的 {id, Count, tag} 物品。本模组方块实体、存盘数据、物品数据里嵌的物品原版升级器够不着，
 * 在读入时自己升；写回时已经是新格式。
 */
public final class LegacyItems {

    /** 1.20.1 的数据版本；这些位置不带自己的版本号 */
    public static final int V1_20_1 = 3465;

    private LegacyItems() {
    }

    public static boolean isLegacy(CompoundTag tag) {
        return tag.contains("Count", Tag.TAG_ANY_NUMERIC) && !tag.contains("count");
    }

    /** Slot 之类的附带键原样保留 */
    public static CompoundTag upgrade(CompoundTag tag) {
        if (!isLegacy(tag)) {
            return tag;
        }
        int current = SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        Tag out = DataFixers.getDataFixer()
                .update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, (Tag) tag), V1_20_1, current)
                .getValue();
        return out instanceof CompoundTag compound ? compound : tag;
    }

    public static ItemStack parse(HolderLookup.Provider registries, CompoundTag tag) {
        // 1.20.1 把空格子存成 {id:"minecraft:air", Count:0}，交给新版解析会报一条无效物品
        if (isLegacy(tag) && (tag.getInt("Count") <= 0 || "minecraft:air".equals(tag.getString("id")))) {
            return ItemStack.EMPTY;
        }
        return ItemStack.parseOptional(registries, upgrade(tag));
    }

    public static ListTag upgradeList(ListTag list) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) instanceof CompoundTag entry && isLegacy(entry)) {
                list.set(i, upgrade(entry));
            }
        }
        return list;
    }

    /** ItemStackHandler 的存档（{Items:[...], Size}），交给 deserializeNBT 之前调 */
    public static CompoundTag upgradeHandler(CompoundTag handler) {
        if (handler.contains("Items", Tag.TAG_LIST)) {
            upgradeList(handler.getList("Items", Tag.TAG_COMPOUND));
        }
        return handler;
    }

    /** 自有子标签里挂着的原版键（风之工具收起的 {Enchantments, RepairCost}）：借一把原版镐过一遍升级器，返回组件表 */
    public static CompoundTag legacyVanillaKeys(CompoundTag oldTag) {
        CompoundTag fake = new CompoundTag();
        fake.putString("id", "minecraft:diamond_pickaxe");
        fake.putByte("Count", (byte) 1);
        fake.put("tag", oldTag.copy());
        return upgrade(fake).getCompound("components");
    }
}
