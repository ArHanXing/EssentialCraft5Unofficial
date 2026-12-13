package com.flameforge.essentialcraft5.client.guide;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// 文字字段（层标签、图例说明）可以是文字本身，也可以是原版 / EC5 的非手册语言键：
// 界面用 Language.getOrDefault 取，是键就翻译、不是键原样显示
public final class FigureSpec {

    private FigureSpec() {
    }

    public record Recipes(List<ResourceLocation> items, @Nullable ResourceLocation recipe, @Nullable ResourceLocation recipeType,
                          boolean compact, boolean optional) {
    }

    public record Structure(List<StructureLayer> layers, @Nullable ResourceLocation structure, @Nullable Character anchor,
                            @Nullable ResourceLocation thrown, @Nullable ResourceLocation result, float chance) {

        public List<StructureKey> allKeys() {
            List<StructureKey> out = new ArrayList<>();
            for (StructureLayer layer : layers) {
                out.addAll(layer.key().values());
            }
            return out;
        }
    }

    public record StructureLayer(List<String> pattern, Map<Character, StructureKey> key, @Nullable String label) {
    }

    public record StructureKey(List<ResourceLocation> blocks, @Nullable ResourceLocation tag, boolean air, @Nullable String label) {
    }

    public record Image(ResourceLocation texture, int width, int height) {
    }
}
