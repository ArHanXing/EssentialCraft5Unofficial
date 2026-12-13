package com.flameforge.essentialcraft5.item.module;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.IntSupplier;

// id 就是模块物品的注册名，盔甲 NBT 里记的是它，拆下来按它找回物品。
// 两个耗电量传的是配置的读取函数，热改配置马上生效；mruPerUse 只用来显示，模块触发时自己先算后扣。
public final class ModuleType {

    private final ResourceLocation id;
    private final Set<ArmorItem.Type> parts;
    private final boolean toggleable;
    private final IntSupplier mruPerSecond;
    private final IntSupplier mruPerUse;

    private ModuleType(Builder builder) {
        this.id = builder.id;
        this.parts = Collections.unmodifiableSet(EnumSet.copyOf(builder.parts));
        this.toggleable = builder.toggleable;
        this.mruPerSecond = builder.mruPerSecond;
        this.mruPerUse = builder.mruPerUse;
    }

    public static Builder builder(ResourceLocation id) {
        return new Builder(id);
    }

    public ResourceLocation id() {
        return id;
    }

    public Set<ArmorItem.Type> parts() {
        return parts;
    }

    public boolean fits(ArmorItem.Type part) {
        return parts.contains(part);
    }

    public boolean toggleable() {
        return toggleable;
    }

    public int mruPerSecond() {
        return Math.max(0, mruPerSecond.getAsInt());
    }

    public int mruPerUse() {
        return Math.max(0, mruPerUse.getAsInt());
    }

    public Item item() {
        Item item = ForgeRegistries.ITEMS.getValue(id);
        return item == null ? Items.AIR : item;
    }

    public ItemStack stack() {
        return new ItemStack(item());
    }

    public Component displayName() {
        Item item = item();
        return item == Items.AIR ? Component.literal(id.toString()) : item.getDescription();
    }

    public String descriptionKey() {
        return "tooltip." + id.getNamespace() + "." + id.getPath();
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof ModuleType other && id.equals(other.id));
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "ModuleType[" + id + "]";
    }

    public static final class Builder {
        private final ResourceLocation id;
        private Set<ArmorItem.Type> parts = EnumSet.noneOf(ArmorItem.Type.class);
        private boolean toggleable = true;
        private IntSupplier mruPerSecond = () -> 0;
        private IntSupplier mruPerUse = () -> 0;

        private Builder(ResourceLocation id) {
            this.id = Objects.requireNonNull(id);
        }

        public Builder parts(ArmorItem.Type first, ArmorItem.Type... rest) {
            this.parts = EnumSet.of(first, rest);
            return this;
        }

        public Builder toggleable(boolean value) {
            this.toggleable = value;
            return this;
        }

        public Builder mruPerSecond(IntSupplier value) {
            this.mruPerSecond = Objects.requireNonNull(value);
            return this;
        }

        public Builder mruPerUse(IntSupplier value) {
            this.mruPerUse = Objects.requireNonNull(value);
            return this;
        }

        public ModuleType build() {
            if (parts.isEmpty()) {
                throw new IllegalStateException("模块至少要能装在一件上：" + id);
            }
            return new ModuleType(this);
        }
    }
}
