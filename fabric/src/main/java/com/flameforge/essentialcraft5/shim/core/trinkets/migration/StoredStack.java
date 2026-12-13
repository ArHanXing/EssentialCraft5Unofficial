package com.flameforge.essentialcraft5.shim.core.trinkets.migration;

import java.util.Set;

import com.flameforge.essentialcraft5.data.LegacyItems;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

final class StoredStack {
    private static final Set<String> LEGACY = Set.of("Slot", "id", "Count", "tag");
    private static final Set<String> COMPONENTS = Set.of("Slot", "id", "count", "components");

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
        boolean legacy = LegacyItems.isLegacy(raw);
        if (legacy) {
            if (!LEGACY.containsAll(raw.getAllKeys()) || !raw.contains("Count", Tag.TAG_BYTE)
                    || raw.getByte("Count") <= 0 || raw.contains("tag") && !raw.contains("tag", Tag.TAG_COMPOUND)) {
                return ItemStack.EMPTY;
            }
        } else if (!COMPONENTS.containsAll(raw.getAllKeys())
                || raw.contains("count") && (!raw.contains("count", Tag.TAG_INT) || raw.getInt("count") <= 0)
                || raw.contains("components") && !raw.contains("components", Tag.TAG_COMPOUND)) {
            return ItemStack.EMPTY;
        }
        CompoundTag expected = raw.copy();
        expected.remove("Slot");
        if (legacy) {
            expected = LegacyItems.upgrade(expected);
        }
        ItemStack stack = ItemStack.parse(player.registryAccess(), expected.copy()).orElse(ItemStack.EMPTY);
        if (stack.isEmpty() || !(stack.save(player.registryAccess()) instanceof CompoundTag written)) {
            return ItemStack.EMPTY;
        }
        // 编解码器可以省略默认数量，其他没能写回的字段不能静默丢掉。
        normalize(expected);
        normalize(written);
        if (!expected.equals(written) || legacy && stack.getCount() != raw.getByte("Count")) {
            return ItemStack.EMPTY;
        }
        return stack;
    }

    private static void normalize(CompoundTag item) {
        if (!item.contains("count")) {
            item.putInt("count", 1);
        }
        CompoundTag components = item.getCompound("components");
        if (components.isEmpty()) {
            item.remove("components");
        } else if (components.contains("minecraft:custom_name", Tag.TAG_STRING)) {
            // 旧版的纯文本名是只有 text 的对象，新版写回时可能简写为字符串。
            JsonElement name = JsonParser.parseString(components.getString("minecraft:custom_name"));
            if (name.isJsonObject() && name.getAsJsonObject().size() == 1 && name.getAsJsonObject().has("text")) {
                name = name.getAsJsonObject().get("text");
            }
            components.putString("minecraft:custom_name", name.toString());
        }
    }

    static void count(CompoundTag raw, int remaining) {
        if (LegacyItems.isLegacy(raw)) {
            raw.putByte("Count", (byte) remaining);
        } else {
            raw.putInt("count", remaining);
        }
    }
}
