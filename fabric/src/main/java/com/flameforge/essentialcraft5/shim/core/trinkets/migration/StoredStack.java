package com.flameforge.essentialcraft5.shim.core.trinkets.migration;

import java.util.Set;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

final class StoredStack {
    private static final Set<String> LEGACY = Set.of("Slot", "id", "Count", "tag");

    private StoredStack() {
    }

    static ItemStack read(ServerPlayer player, CompoundTag raw) {
        if (!raw.contains("Slot", Tag.TAG_INT) || raw.getInt("Slot") < 0 || !raw.contains("id", Tag.TAG_STRING)) {
            return ItemStack.EMPTY;
        }
        ResourceLocation id = ResourceLocation.tryParse(raw.getString("id"));
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
            return ItemStack.EMPTY;
        }
        if (!LEGACY.containsAll(raw.getAllKeys()) || !raw.contains("Count", Tag.TAG_BYTE)
                || raw.getByte("Count") <= 0 || raw.contains("tag") && !raw.contains("tag", Tag.TAG_COMPOUND)) {
            return ItemStack.EMPTY;
        }
        CompoundTag expected = raw.copy();
        expected.remove("Slot");
        ItemStack stack = ItemStack.of(expected.copy());
        // 解码成功也可能丢掉非原版字段，写不回原物品的条目留在旧档。
        if (stack.isEmpty() || !expected.equals(stack.save(new CompoundTag()))) {
            return ItemStack.EMPTY;
        }
        return stack;
    }

    static void count(CompoundTag raw, int remaining) {
        raw.putByte("Count", (byte) remaining);
    }
}
