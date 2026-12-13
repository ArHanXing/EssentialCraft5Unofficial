package com.flameforge.essentialcraft5.gun;

import com.flameforge.essentialcraft5.data.StackData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

// 属性不存 NBT（原作把算好的 stats 写死在里面），每次现算，以后调数值老枪跟着变。
// MRU 仍由 MRUItemStorage 存在顶层的 mru 键，和 gun 子标签不冲突。
public record GunParts(String base, String handle, String device, @Nullable String lens, @Nullable String scope) {

    public static final String TAG = "gun";
    private static final String KEY_BASE = "base";
    private static final String KEY_HANDLE = "handle";
    private static final String KEY_DEVICE = "device";
    private static final String KEY_LENS = "lens";
    private static final String KEY_SCOPE = "scope";
    private static final String KEY_FIRED = "fired";
    private static final String KEY_WEAR = "wear";

    public static GunParts uniform(String material) {
        return new GunParts(material, material, material, null, null);
    }

    public GunParts withLens(@Nullable String lensId) {
        return new GunParts(base, handle, device, lensId, scope);
    }

    public GunParts withScope(@Nullable String scopeId) {
        return new GunParts(base, handle, device, lens, scopeId);
    }

    public static Optional<GunParts> read(ItemStack stack) {
        CompoundTag tag = StackData.peekOrNull(stack, TAG);
        return tag == null ? Optional.empty() : load(tag);
    }

    public static Optional<GunParts> load(CompoundTag tag) {
        String base = tag.getString(KEY_BASE);
        String handle = tag.getString(KEY_HANDLE);
        String device = tag.getString(KEY_DEVICE);
        if (base.isEmpty() || handle.isEmpty() || device.isEmpty()) {
            return Optional.empty();
        }
        String lens = tag.contains(KEY_LENS, Tag.TAG_STRING) && !tag.getString(KEY_LENS).isEmpty() ? tag.getString(KEY_LENS) : null;
        String scope = tag.contains(KEY_SCOPE, Tag.TAG_STRING) && !tag.getString(KEY_SCOPE).isEmpty() ? tag.getString(KEY_SCOPE) : null;
        return Optional.of(new GunParts(base, handle, device, lens, scope));
    }

    public void writeTo(ItemStack stack) {
        StackData.edit(stack, TAG, this::save);
    }

    public void save(CompoundTag tag) {
        tag.putString(KEY_BASE, base);
        tag.putString(KEY_HANDLE, handle);
        tag.putString(KEY_DEVICE, device);
        if (lens != null) {
            tag.putString(KEY_LENS, lens);
        } else {
            tag.remove(KEY_LENS);
        }
        if (scope != null) {
            tag.putString(KEY_SCOPE, scope);
        } else {
            tag.remove(KEY_SCOPE);
        }
    }

    public static boolean isAssembled(ItemStack stack) {
        return read(stack).isPresent();
    }

    public static int fired(ItemStack stack) {
        CompoundTag tag = StackData.peekOrNull(stack, TAG);
        return tag == null ? 0 : Math.max(0, tag.getInt(KEY_FIRED));
    }

    public static void setFired(ItemStack stack, int fired) {
        StackData.edit(stack, TAG, d -> d.putInt(KEY_FIRED, Math.max(0, fired)));
    }

    public static int wear(ItemStack stack) {
        CompoundTag tag = StackData.peekOrNull(stack, TAG);
        return tag == null ? 0 : Math.max(0, tag.getInt(KEY_WEAR));
    }

    public static void setWear(ItemStack stack, int wear) {
        StackData.edit(stack, TAG, d -> d.putInt(KEY_WEAR, Math.max(0, wear)));
    }
}
