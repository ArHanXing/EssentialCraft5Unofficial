package com.flameforge.essentialcraft5.shim.common.crafting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class CraftingHelper {
    private CraftingHelper() {
    }

    public static CompoundTag getNBT(JsonElement value) {
        if (value == null || value.isJsonNull()) {
            throw new JsonSyntaxException("缺少 NBT 数据");
        }
        String text = value.isJsonObject() ? value.toString() : GsonHelper.convertToString(value, "nbt");
        try {
            return TagParser.parseTag(text);
        } catch (CommandSyntaxException invalid) {
            throw new JsonSyntaxException("无效的 NBT 数据", invalid);
        }
    }

    public static ItemStack getItemStack(JsonObject object, boolean readTag) {
        Item item = GsonHelper.getAsItem(object, "item");
        int count = GsonHelper.getAsInt(object, "count", 1);
        if (item == Items.AIR || count <= 0) {
            throw new JsonSyntaxException("合成结果不能为空");
        }
        ItemStack result = new ItemStack(item, count);
        if (readTag && object.has("nbt")) {
            result.setTag(getNBT(object.get("nbt")));
        }
        return result;
    }
}
