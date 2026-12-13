package com.flameforge.essentialcraft5.datagen;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.recipe.MagicianTableRecipe;
import com.flameforge.essentialcraft5.recipe.RadiatingChamberRecipe;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;

// 同一产物有多条配方时要用 save(RecipeOutput, String) 另起名字：文件名默认取产物的注册名。
public final class MachineRecipeBuilder {

    private final String kind;
    private final boolean radiating;
    private final NonNullList<Ingredient> inputs;
    private final ItemStack result;
    private final int mru;
    private float balanceMin = 0F;
    private float balanceMax = 2F;
    private float costModifier = 1F;

    private MachineRecipeBuilder(String kind, boolean radiating, int size, ItemStack result, int mru) {
        this.kind = kind;
        this.radiating = radiating;
        this.inputs = NonNullList.withSize(size, Ingredient.EMPTY);
        this.result = result;
        this.mru = mru;
    }

    /** 魔术师台：原料位置 0 中心、1 左上、2 右上、3 左下、4 右下 */
    public static MachineRecipeBuilder magicianTable(ItemStack result, int mru) {
        return new MachineRecipeBuilder("magician_table", false,
                MagicianTableRecipe.INPUTS, result, mru);
    }

    /** 辐射室：原料位置 0 上、1 下 */
    public static MachineRecipeBuilder radiatingChamber(ItemStack result, int mru) {
        return new MachineRecipeBuilder("radiating_chamber", true,
                RadiatingChamberRecipe.INPUTS, result, mru);
    }

    public MachineRecipeBuilder input(int slot, Ingredient ingredient) {
        inputs.set(slot, ingredient);
        return this;
    }

    /** 辐射室的平衡值区间（原作两个平衡点，顺序无所谓） */
    public MachineRecipeBuilder balance(float a, float b) {
        balanceMin = Math.min(a, b);
        balanceMax = Math.max(a, b);
        return this;
    }

    public MachineRecipeBuilder costModifier(float modifier) {
        costModifier = modifier;
        return this;
    }

    public void save(RecipeOutput out) {
        save(out, BuiltInRegistries.ITEM.getKey(result.getItem()).getPath());
    }

    public void save(RecipeOutput out, String name) {
        Recipe<?> recipe = radiating
                ? new RadiatingChamberRecipe(inputs, result, mru, balanceMin, balanceMax, costModifier)
                : new MagicianTableRecipe(inputs, result, mru);
        out.accept(EssentialCraft5.id(kind + "/" + name), recipe, null);
    }
}
