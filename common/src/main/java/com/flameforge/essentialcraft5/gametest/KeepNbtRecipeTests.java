package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.data.VanillaStackData;
import com.flameforge.essentialcraft5.recipe.CrafterGrid;
import com.flameforge.essentialcraft5.recipe.CraftingRecipeIndex;
import com.flameforge.essentialcraft5.recipe.KeepNbtRecipes;
import com.flameforge.essentialcraft5.registry.ECRecipes;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Objects;
import java.util.Optional;

// 配方对象直接构造、用原版物品，不靠数据包；具体配方的 JSON 由各自模块的测试守着
@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class KeepNbtRecipeTests {

    private static final String EMPTY = "empty";

    private KeepNbtRecipeTests() {
    }

    // 金剑新建时自带 Damage:0，不能把铁剑的损耗 12 清零
    @GameTest(template = EMPTY)
    public static void keepNbtShapelessCopiesTag(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KeepNbtRecipes.ShapelessKeepNbt recipe = shapeless(new ItemStack(Items.GOLDEN_SWORD, 2));
        ItemStack source = taggedSword();
        CrafterGrid grid = new CrafterGrid(new ItemStack[] {
                new ItemStack(Items.STICK), ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, source, ItemStack.EMPTY});
        helper.assertTrue(recipe.matches(grid.asCraftInput(), level), "铁剑 + 木棍应匹配无序配方");
        ItemStack out = recipe.assemble(grid.asCraftInput(), level.registryAccess());
        helper.assertTrue(out.is(Items.GOLDEN_SWORD) && out.getCount() == 2, "产物应是 2 把金剑（数量照配方），实际 " + out);
        helper.assertTrue(Objects.equals(out.getComponentsPatch(), source.getComponentsPatch()),
                "产物的组件改动应与铁剑相同：" + out.getComponentsPatch() + " / " + source.getComponentsPatch());
        helper.assertTrue("Keep Me".equals(out.getHoverName().getString()), "名字应带过来，实际 " + out.getHoverName().getString());
        helper.assertTrue(recipe.getResultItem(level.registryAccess()).getComponentsPatch().isEmpty(),
                "配方自己的产物不应被改，实际 " + recipe.getResultItem(level.registryAccess()).getComponentsPatch());
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void keepNbtShapedCopiesAndMerges(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack result = new ItemStack(Items.DIAMOND_SWORD);
        CompoundTag own = new CompoundTag();
        own.putBoolean("ec5_own", true);
        own.putInt("ec5_shared", 1);
        StackData.set(result, own);
        KeepNbtRecipes.ShapedKeepNbt recipe = shaped(result);

        ItemStack source = taggedSword();
        StackData.edit(source, d -> d.putInt("ec5_shared", 99));
        CrafterGrid grid = upgradeGrid(source);
        helper.assertTrue(recipe.matches(grid.asCraftInput(), level), "纸 ×4 + 铁剑应匹配有序配方");
        ItemStack out = recipe.assemble(grid.asCraftInput(), level.registryAccess());
        CompoundTag tag = StackData.peekOrNull(out);
        helper.assertTrue(out.is(Items.DIAMOND_SWORD) && out.getCount() == 1 && tag != null, "产物应是 1 把带 tag 的钻石剑，实际 " + out);
        helper.assertTrue(tag.getCompound("ec5_test").getInt("samples") == 7 && out.getDamageValue() == 12
                        && "Keep Me".equals(out.getHoverName().getString()),
                "铁剑的自定义 tag、损耗、名字都应带过来：" + out.getComponentsPatch());
        helper.assertTrue(tag.getBoolean("ec5_own") && tag.getInt("ec5_shared") == 1,
                "配方产物自己的 nbt 应合并上去，同名键以配方为准：" + tag);

        DataComponentPatch recipePatch = recipe.getResultItem(level.registryAccess()).getComponentsPatch();
        CompoundTag recipeTag = StackData.peekOrNull(recipe.getResultItem(level.registryAccess()));
        ItemStack plain = new ItemStack(Items.IRON_SWORD);
        ItemStack plainOut = recipe.assemble(upgradeGrid(plain).asCraftInput(), level.registryAccess());
        helper.assertTrue(Objects.equals(plainOut.getComponentsPatch(), recipePatch),
                "中心是新铁剑时产物只有配方自己的 nbt，实际 " + plainOut.getComponentsPatch() + " / " + recipePatch);
        helper.assertTrue(recipeTag != null && recipeTag.getBoolean("ec5_own") && !recipeTag.contains("ec5_test"), "配方自己的产物不应被改：" + recipeTag);

        ItemStack repaired = new ItemStack(Items.DIAMOND_SWORD);
        repaired.setDamageValue(5);
        KeepNbtRecipes.carryNbt(repaired, grid.asCraftInput(), Ingredient.of(Items.IRON_SWORD));
        helper.assertTrue(repaired.getDamageValue() == 5 && StackData.peek(repaired).contains("ec5_test"),
                "配方产物写了和默认不一样的耐久时以配方为准、其余照带，实际 " + repaired.getComponentsPatch());
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void keepNbtIgnoresOtherSlots(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        NonNullList<Ingredient> ingredients = NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.PAPER), Ingredient.of(Items.STICK));
        KeepNbtRecipes.ShapelessKeepNbt recipe = new KeepNbtRecipes.ShapelessKeepNbt(new ShapelessRecipe("",
                CraftingBookCategory.MISC, new ItemStack(Items.GOLD_INGOT), ingredients), Ingredient.of(Items.PAPER));
        ItemStack namedStick = new ItemStack(Items.STICK);
        VanillaStackData.setCustomName(namedStick, Component.literal("Not Me"));
        StackData.edit(namedStick, d -> d.putInt("ec5_stick", 3));
        CrafterGrid grid = new CrafterGrid(new ItemStack[] {namedStick, new ItemStack(Items.PAPER)});
        helper.assertTrue(recipe.matches(grid.asCraftInput(), level), "纸 + 木棍应匹配");
        ItemStack out = recipe.assemble(grid.asCraftInput(), level.registryAccess());
        helper.assertTrue(out.is(Items.GOLD_INGOT) && out.getComponentsPatch().isEmpty(), "木棍的 tag 不应带到产物上，实际 " + out.getComponentsPatch());

        ItemStack first = new ItemStack(Items.PAPER);
        StackData.edit(first, d -> d.putInt("ec5_first", 1));
        ItemStack second = new ItemStack(Items.PAPER);
        StackData.edit(second, d -> d.putInt("ec5_second", 2));
        ItemStack picked = KeepNbtRecipes.carryNbt(new ItemStack(Items.GOLD_INGOT), new CrafterGrid(new ItemStack[] {ItemStack.EMPTY, first, second}).asCraftInput(),
                Ingredient.of(Items.PAPER));
        helper.assertTrue(Objects.equals(picked.getComponentsPatch(), first.getComponentsPatch()), "应取第一件符合的，实际 " + picked.getComponentsPatch());
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void keepNbtSerializers(GameTestHelper helper) {
        JsonObject shapedJson = JsonParser.parseString("""
                {"type": "essentialcraft5:crafting_shaped_keep_nbt",
                 "pattern": [" P ", "PGP", " P "],
                 "key": {"P": {"item": "minecraft:paper"}, "G": {"item": "minecraft:iron_sword"}},
                 "result": {"id": "minecraft:diamond_sword", "components": {"minecraft:custom_data": "{ec5_own:1b}"}},
                 "nbt_source": {"item": "minecraft:iron_sword"}}
                """).getAsJsonObject();
        KeepNbtRecipes.ShapedKeepNbt shaped = parse(ECRecipes.CRAFTING_SHAPED_KEEP_NBT.get(), shapedJson);
        helper.assertTrue(shaped.getType() == RecipeType.CRAFTING && !shaped.isSpecial()
                        && shaped.getSerializer() == ECRecipes.CRAFTING_SHAPED_KEEP_NBT.get() && shaped instanceof ShapedRecipe,
                "有序：类型应是工作台、不是特殊配方、序列化器是 crafting_shaped_keep_nbt");
        helper.assertTrue(shaped.getWidth() == 3 && shaped.getHeight() == 3 && shaped.nbtSource().test(new ItemStack(Items.IRON_SWORD))
                        && !shaped.nbtSource().test(new ItemStack(Items.PAPER)),
                "有序：3×3、nbt_source 是铁剑");
        helper.assertTrue(StackData.hasAny(shaped.getResultItem(RegistryAccess.EMPTY))
                        && StackData.peek(shaped.getResultItem(RegistryAccess.EMPTY)).getBoolean("ec5_own"),
                "有序：产物自己的 nbt 应读进来");
        KeepNbtRecipes.ShapedKeepNbt shapedBack = roundTrip(helper, ECRecipes.CRAFTING_SHAPED_KEEP_NBT.get(), shaped);
        helper.assertTrue(shapedBack.getWidth() == 3 && shapedBack.getIngredients().size() == 9
                        && shapedBack.nbtSource().test(new ItemStack(Items.IRON_SWORD)) && !shapedBack.nbtSource().test(new ItemStack(Items.PAPER))
                        && ItemStack.isSameItemSameComponents(shapedBack.getResultItem(RegistryAccess.EMPTY), shaped.getResultItem(RegistryAccess.EMPTY)),
                "有序：网络往返后应一致");

        JsonObject shapelessJson = JsonParser.parseString("""
                {"type": "essentialcraft5:crafting_shapeless_keep_nbt",
                 "ingredients": [{"item": "minecraft:iron_sword"}],
                 "result": {"id": "minecraft:golden_sword"},
                 "nbt_source": {"item": "minecraft:iron_sword"}}
                """).getAsJsonObject();
        KeepNbtRecipes.ShapelessKeepNbt shapeless = parse(ECRecipes.CRAFTING_SHAPELESS_KEEP_NBT.get(), shapelessJson);
        helper.assertTrue(shapeless.getType() == RecipeType.CRAFTING && !shapeless.isSpecial()
                        && shapeless.getSerializer() == ECRecipes.CRAFTING_SHAPELESS_KEEP_NBT.get() && !((Recipe<?>) shapeless instanceof ShapedRecipe),
                "无序：类型应是工作台、不是特殊配方、序列化器是 crafting_shapeless_keep_nbt");
        KeepNbtRecipes.ShapelessKeepNbt shapelessBack = roundTrip(helper, ECRecipes.CRAFTING_SHAPELESS_KEEP_NBT.get(), shapeless);
        helper.assertTrue(shapelessBack.getIngredients().size() == 1 && shapelessBack.nbtSource().test(new ItemStack(Items.IRON_SWORD))
                        && shapelessBack.getResultItem(RegistryAccess.EMPTY).is(Items.GOLDEN_SWORD),
                "无序：网络往返后应一致");

        ItemStack source = taggedSword();
        ItemStack cycled = shapeless.assemble(new CrafterGrid(new ItemStack[] {ItemStack.EMPTY, ItemStack.EMPTY, source}).asCraftInput(), RegistryAccess.EMPTY);
        helper.assertTrue(Objects.equals(cycled.getComponentsPatch(), source.getComponentsPatch()), "从 JSON 读出来的无序配方也应带 tag");

        shapelessJson.remove(KeepNbtRecipes.NBT_SOURCE);
        boolean threw = false;
        try {
            parse(ECRecipes.CRAFTING_SHAPELESS_KEEP_NBT.get(), shapelessJson);
        } catch (JsonParseException e) {
            threw = true;
        }
        helper.assertTrue(threw, "缺 nbt_source 应报错");

        helper.assertTrue(CraftingRecipeIndex.layout(shaped) != null && CraftingRecipeIndex.layout(shapeless) != null,
                "魔力合成器应能把两种配方摆成样本");
        helper.succeed();
    }

    private static ItemStack taggedSword() {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        VanillaStackData.setCustomName(sword, Component.literal("Keep Me"));
        sword.setDamageValue(12);
        CompoundTag custom = new CompoundTag();
        custom.putInt("samples", 7);
        custom.putString("mode", "fill");
        StackData.edit(sword, d -> d.put("ec5_test", custom));
        return sword;
    }

    private static KeepNbtRecipes.ShapelessKeepNbt shapeless(ItemStack result) {
        NonNullList<Ingredient> ingredients = NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.IRON_SWORD), Ingredient.of(Items.STICK));
        ShapelessRecipe base = new ShapelessRecipe("", CraftingBookCategory.MISC, result, ingredients);
        return new KeepNbtRecipes.ShapelessKeepNbt(base, Ingredient.of(Items.IRON_SWORD));
    }

    private static KeepNbtRecipes.ShapedKeepNbt shaped(ItemStack result) {
        Ingredient p = Ingredient.of(Items.PAPER);
        Ingredient g = Ingredient.of(Items.IRON_SWORD);
        NonNullList<Ingredient> ingredients = NonNullList.of(Ingredient.EMPTY,
                Ingredient.EMPTY, p, Ingredient.EMPTY,
                p, g, p,
                Ingredient.EMPTY, p, Ingredient.EMPTY);
        ShapedRecipe base = new ShapedRecipe("", CraftingBookCategory.MISC, new ShapedRecipePattern(3, 3, ingredients, Optional.empty()), result);
        return new KeepNbtRecipes.ShapedKeepNbt(base, g);
    }

    private static CrafterGrid upgradeGrid(ItemStack center) {
        ItemStack paper = new ItemStack(Items.PAPER);
        return new CrafterGrid(new ItemStack[] {
                ItemStack.EMPTY, paper, ItemStack.EMPTY,
                paper, center, paper,
                ItemStack.EMPTY, paper, ItemStack.EMPTY});
    }

    private static <T extends Recipe<?>> T parse(RecipeSerializer<T> serializer, JsonObject json) {
        return serializer.codec().codec().parse(JsonOps.INSTANCE, json).getOrThrow(JsonParseException::new);
    }

    private static <T extends Recipe<?>> T roundTrip(GameTestHelper helper, RecipeSerializer<T> serializer, T recipe) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        try {
            serializer.streamCodec().encode(buf, recipe);
            return serializer.streamCodec().decode(buf);
        } finally {
            buf.release();
        }
    }
}
