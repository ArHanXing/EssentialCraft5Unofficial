package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.FancyMaterial;
import com.flameforge.essentialcraft5.block.FancyPattern;
import com.flameforge.essentialcraft5.registry.ECDecorations;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// 要先跑 runData：掉落表、物品模型、标签是生成的
@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class Batch7RegistryTests {

    private static final String EMPTY = "empty";

    private static final List<String> BLOCKS = List.of("demonic_pentacle", "ember_forge", "void_crystal_pillar", "demonic_crystal_pillar",
            "shade_crystal_pillar", "demonic_plating");
    private static final List<String> ITEMS = List.of("ackronite_ingot", "demonic_plate", "demonic_core", "captured_soul", "soul_scriber",
            "forged_elemental_sword", "void_helmet", "void_chestplate", "void_leggings", "void_boots", "demon_spawn_egg");
    private static final List<String> CRAFTED = List.of("ember_forge", "demonic_pentacle", "void_crystal_pillar", "demonic_crystal_pillar",
            "demonic_plating", "demonic_plate", "demonic_core", "void_helmet", "void_chestplate", "void_leggings", "void_boots", "soul_scriber");
    private static final List<String> UNCRAFTED = List.of("demon_spawn_egg");

    private Batch7RegistryTests() {
    }

    private static ResourceLocation id(String path) {
        return EssentialCraft5.id(path);
    }

    private static List<String> fancyNames() {
        List<String> names = new ArrayList<>();
        for (FancyPattern pattern : FancyPattern.values()) {
            names.add(ECDecorations.fancy(FancyMaterial.DEMONIC_PLATING, pattern).getId().getPath());
        }
        return names;
    }

    @GameTest(template = EMPTY)
    public static void batch7RegistryNames(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> blocks = new ArrayList<>(BLOCKS);
        blocks.addAll(fancyNames());
        helper.assertTrue(blocks.size() == 22, "方块应是 22 个，实际 " + blocks.size());
        helper.assertTrue(ITEMS.size() == 11, "物品应是 11 个，实际 " + ITEMS.size());
        for (String name : blocks) {
            Block block = BuiltInRegistries.BLOCK.get(id(name));
            helper.assertTrue(block != null && BuiltInRegistries.BLOCK.containsKey(id(name)), "方块没注册：" + name);
            helper.assertTrue(block.asItem() != Items.AIR, "方块没有方块物品：" + name);
            LootTable table = level.getServer().reloadableRegistries().getLootTable(block.getLootTable());
            helper.assertTrue(table != LootTable.EMPTY, "方块没有掉落表（先跑 runData）：" + name + " → " + block.getLootTable());
        }
        for (String name : ITEMS) {
            helper.assertTrue(BuiltInRegistries.ITEM.containsKey(id(name)), "物品没注册：" + name);
        }
        helper.assertTrue(BuiltInRegistries.ENTITY_TYPE.containsKey(id("demon")), "恶魔实体没注册");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void batch7Recipes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RegistryAccess access = level.registryAccess();
        Set<Item> produced = new HashSet<>();
        Recipe<?> pentacle = null;
        Item pentacleItem = BuiltInRegistries.ITEM.get(id("demonic_pentacle"));
        for (RecipeHolder<?> holder : level.getRecipeManager().getRecipes()) {
            Recipe<?> recipe = holder.value();
            ItemStack result = recipe.getResultItem(access);
            if (result.isEmpty()) {
                continue;
            }
            produced.add(result.getItem());
            if (result.is(pentacleItem)) {
                pentacle = recipe;
            }
        }
        List<String> crafted = new ArrayList<>(CRAFTED);
        crafted.addAll(fancyNames());
        helper.assertTrue(crafted.size() == 28, "有配方的应是 28 个，实际 " + crafted.size());
        for (String name : crafted) {
            helper.assertTrue(produced.contains(BuiltInRegistries.ITEM.get(id(name))), "找不到产出它的配方：" + name);
        }
        for (String name : UNCRAFTED) {
            helper.assertFalse(produced.contains(BuiltInRegistries.ITEM.get(id(name))), "不该有配方产出它：" + name);
        }
        helper.assertTrue(pentacle != null, "恶魔五芒星没有配方");
        ItemStack voidCore = new ItemStack(BuiltInRegistries.ITEM.get(id("void_core")));
        boolean usesCore = false;
        for (Ingredient ingredient : pentacle.getIngredients()) {
            usesCore |= ingredient.test(voidCore);
        }
        helper.assertTrue(usesCore, "恶魔五芒星的原料里应有虚空核心（原作 1.12 版写成没人登记的 core_void）");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void batch7Tags(GameTestHelper helper) {
        TagKey<EntityType<?>> soulCapturable = TagKey.create(Registries.ENTITY_TYPE, id("soul_capturable"));
        for (ResourceLocation entity : List.of(ResourceLocation.withDefaultNamespace("villager"), ResourceLocation.withDefaultNamespace("enderman"),
                id("wind_mage"))) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(entity);
            helper.assertTrue(type != null && type.is(soulCapturable), "soul_capturable 里应有 " + entity);
        }
        TagKey<Block> pillars = TagKey.create(Registries.BLOCK, id("espe_pillars"));
        for (String name : List.of("void_crystal_pillar", "demonic_crystal_pillar", "shade_crystal_pillar")) {
            helper.assertTrue(block(name).defaultBlockState().is(pillars), name + " 应在 espe_pillars 里");
        }
        for (String tag : List.of("mrucuec_casing", "mru_coil_base")) {
            helper.assertTrue(block("demonic_plating").defaultBlockState().is(TagKey.create(Registries.BLOCK, id(tag))), "恶魔护板应在 " + tag + " 里");
        }
        expectItemTag(helper, "cores/magic", "demonic_core");
        expectItemTag(helper, "plates/magic", "demonic_plate");
        expectItemTag(helper, "mru_vision", "void_helmet");
        for (String name : fancyNames()) {
            expectItemTag(helper, "fancy_blocks", name);
        }
        helper.succeed();
    }

    private static Block block(String name) {
        return BuiltInRegistries.BLOCK.get(id(name));
    }

    private static void expectItemTag(GameTestHelper helper, String tag, String item) {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(id(item)));
        helper.assertTrue(stack.is(TagKey.create(Registries.ITEM, id(tag))), item + " 应在 essentialcraft5:" + tag + " 里");
    }
}
