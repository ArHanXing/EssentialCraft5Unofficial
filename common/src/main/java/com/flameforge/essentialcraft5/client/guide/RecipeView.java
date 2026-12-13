package com.flameforge.essentialcraft5.client.guide;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

// 自动排版和内置工作台、熔炉图同宽同位置，同一页上下排列时对得齐。
// 写了 background 或任何一个格子写了坐标就是手动排版，这时全部格子都要写坐标。
public final class RecipeView {

    public static final int AUTO = Integer.MIN_VALUE;

    public record Input(Ingredient ingredient, int count, int x, int y) {
    }

    public record Output(ItemStack stack, int x, int y) {
    }

    public record Background(ResourceLocation texture, int u, int v, int width, int height, int textureWidth, int textureHeight) {
    }

    private final ItemStack station;
    @Nullable
    private final Component stationName;
    private final List<Input> inputs;
    private final List<Output> outputs;
    private final List<Component> notes;
    @Nullable
    private final Background background;
    private final int arrowX;
    private final int arrowY;
    private final boolean manual;

    private RecipeView(Builder builder) {
        this.station = builder.station;
        this.stationName = builder.stationName;
        this.inputs = List.copyOf(builder.inputs);
        this.outputs = List.copyOf(builder.outputs);
        this.notes = List.copyOf(builder.notes);
        this.background = builder.background;
        this.arrowX = builder.arrowX;
        this.arrowY = builder.arrowY;
        this.manual = builder.manual();
    }

    public static Builder builder() {
        return new Builder();
    }

    public ItemStack station() {
        return station;
    }

    @Nullable
    public Component stationName() {
        return stationName;
    }

    public List<Input> inputs() {
        return inputs;
    }

    public List<Output> outputs() {
        return outputs;
    }

    public List<Component> notes() {
        return notes;
    }

    @Nullable
    public Background background() {
        return background;
    }

    public int arrowX() {
        return arrowX;
    }

    public int arrowY() {
        return arrowY;
    }

    public boolean manual() {
        return manual;
    }

    public static final class Builder {

        private ItemStack station = ItemStack.EMPTY;
        @Nullable
        private Component stationName;
        private final List<Input> inputs = new ArrayList<>();
        private final List<Output> outputs = new ArrayList<>();
        private final List<Component> notes = new ArrayList<>();
        @Nullable
        private Background background;
        private int arrowX = AUTO;
        private int arrowY = AUTO;

        private Builder() {
        }

        public Builder station(ItemLike machine) {
            this.station = new ItemStack(machine);
            return this;
        }

        public Builder station(ItemStack icon, @Nullable Component name) {
            this.station = icon.copy();
            this.stationName = name;
            return this;
        }

        public Builder input(Ingredient ingredient) {
            return input(ingredient, 1);
        }

        public Builder input(Ingredient ingredient, int count) {
            inputs.add(new Input(Objects.requireNonNull(ingredient), Math.max(1, count), AUTO, AUTO));
            return this;
        }

        public Builder input(Ingredient ingredient, int count, int x, int y) {
            inputs.add(new Input(Objects.requireNonNull(ingredient), Math.max(1, count), x, y));
            return this;
        }

        public Builder output(ItemStack stack) {
            outputs.add(new Output(stack.copy(), AUTO, AUTO));
            return this;
        }

        public Builder output(ItemStack stack, int x, int y) {
            outputs.add(new Output(stack.copy(), x, y));
            return this;
        }

        // compact 页只显示第一行
        public Builder note(Component text) {
            notes.add(Objects.requireNonNull(text));
            return this;
        }

        public Builder background(ResourceLocation texture, int u, int v, int width, int height, int textureWidth, int textureHeight) {
            this.background = new Background(texture, u, v, width, height, textureWidth, textureHeight);
            return this;
        }

        public Builder arrow(int x, int y) {
            this.arrowX = x;
            this.arrowY = y;
            return this;
        }

        private boolean manual() {
            if (background != null) {
                return true;
            }
            for (Input input : inputs) {
                if (input.x() != AUTO) {
                    return true;
                }
            }
            for (Output output : outputs) {
                if (output.x() != AUTO) {
                    return true;
                }
            }
            return false;
        }

        /** 手动排版时有格子没写坐标会抛异常（在登记的函数里抛出，手册会跳过这条配方并打日志） */
        public RecipeView build() {
            if (manual()) {
                for (Input input : inputs) {
                    if (input.x() == AUTO || input.y() == AUTO) {
                        throw new IllegalStateException("手动排版（有背景或写了坐标）时每个原料格都要写坐标");
                    }
                }
                for (Output output : outputs) {
                    if (output.x() == AUTO || output.y() == AUTO) {
                        throw new IllegalStateException("手动排版（有背景或写了坐标）时每个产物格都要写坐标");
                    }
                }
            }
            return new RecipeView(this);
        }
    }
}
