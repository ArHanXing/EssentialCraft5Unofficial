package com.flameforge.essentialcraft5.block.vault;

import com.flameforge.essentialcraft5.registry.ECMaterials;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.function.Supplier;

// 序号写进宝库核心的 NBT，也是祭座方块状态 element 的值，上线后顺序不能改
public enum VaultElement implements StringRepresentable {
    FIRE(ECMaterials.FIRE_DROPS),
    WATER(ECMaterials.WATER_DROPS),
    EARTH(ECMaterials.EARTH_DROPS),
    AIR(ECMaterials.AIR_DROPS);

    private static final VaultElement[] VALUES = values();

    private final Supplier<Item> crystal;
    private final String serializedName;

    VaultElement(Supplier<? extends Item> crystal) {
        this.crystal = crystal::get;
        this.serializedName = name().toLowerCase(Locale.ROOT);
    }

    public Item crystal() {
        return crystal.get();
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public static VaultElement byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : FIRE;
    }

    @Nullable
    public static VaultElement ofCrystal(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        for (VaultElement element : VALUES) {
            if (stack.is(element.crystal())) {
                return element;
            }
        }
        return null;
    }
}
