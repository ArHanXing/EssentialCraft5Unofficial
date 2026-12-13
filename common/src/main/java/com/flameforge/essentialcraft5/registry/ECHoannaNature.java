package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.DreadCactusBlock;
import com.flameforge.essentialcraft5.block.HoannaFlowerBlock;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.IntRange;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.AlternativesEntry;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount;
import net.minecraft.world.level.storage.loot.functions.ApplyExplosionDecay;
import net.minecraft.world.level.storage.loot.functions.LimitCount;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.predicates.MatchTool;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

// 群系、地物、biome_modifier 是 tools/gen/hoanna_biomes.py 生成的数据，改表重跑，别手改。和原作不同的地方：
// 恐惧泥土、果实块、根系不透光（原作顺手填的 0，地下洞穴漏天光、不刷怪）；恐惧泥土进 #minecraft:dirt，原作配的枯灌木才长得出来。
// 草丛用原版 TallGrassBlock，瞬间挖、不能叠成柱，剪刀掉本体、徒手 1/8 掉小麦种子；仙人掌中毒节流、创造不中毒。
// 根系不进 #minecraft:logs（原作是矿辞 log）：进了会让附近树叶不腐烂、能当燃料、能合成，它只是墓穴的装饰。
public final class ECHoannaNature {

    // 掉落表是 datagen 按这些数生成的，HoannaNatureTests 也按它们核

    /** 草丛徒手掉小麦种子的概率（原作 nextInt(8) == 0） */
    public static final float TALL_GRASS_SEED_CHANCE = 0.125F;
    public static final int FRUIT_MIN = 3;
    public static final int FRUIT_MAX = 7;
    public static final int FRUIT_CAP = 9;
    public static final int FRUIT_NUTRITION = 8;
    public static final float FRUIT_SATURATION = 10F;

    // 原作声音 GROUND 对应 1.20 的 GRAVEL、PLANT 对应 GRASS

    public static final DeferredBlock<Block> DREAD_DIRT = ECBlocks.register("dread_dirt",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT)
                    .strength(1F, ECBlocks.legacyResistance(1F, 1F, true)).sound(SoundType.GRAVEL)),
            BlockSpec.of(BlockSpec.cubeAll("block/firstworld/dreaddirt"))
                    .blockTags(BlockTags.MINEABLE_WITH_SHOVEL, BlockTags.DIRT).decoration());

    public static final DeferredBlock<DreadCactusBlock> DREAD_CACTUS = ECBlocks.register("dread_cactus",
            () -> new DreadCactusBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).randomTicks()
                    .strength(1F, ECBlocks.legacyResistance(1F, 1F, true)).sound(SoundType.GRASS)
                    .noOcclusion().pushReaction(PushReaction.DESTROY)),
            BlockSpec.of(BlockSpec.cactus("block/firstworld/cactus_side", "block/firstworld/cactus_top", "block/firstworld/cactus_bottom"))
                    .blockTags().decoration());

    // 属性照原版蒲公英
    public static final DeferredBlock<HoannaFlowerBlock> GREEN_FLOWER = ECBlocks.register("green_flower",
            () -> new HoannaFlowerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().instabreak()
                    .sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY)),
            BlockSpec.of(BlockSpec.cross("block/firstworld/flower_green")).blockTags().decoration());

    // 属性照原版矮草；剪刀认 #c:tools/shear，模组剪刀也算
    public static final DeferredBlock<TallGrassBlock> HOANNA_TALL_GRASS = ECBlocks.register("hoanna_tall_grass",
            () -> new TallGrassBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).replaceable().noCollission().instabreak()
                    .sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XYZ).ignitedByLava().pushReaction(PushReaction.DESTROY)),
            BlockSpec.of(BlockSpec.tintedCross("block/firstworld/tallgrass"))
                    .blockTags(BlockTags.REPLACEABLE, BlockTags.REPLACEABLE_BY_TREES)
                    .loot((loot, block) -> loot.table(block, LootTable.lootTable().withPool(LootPool.lootPool()
                            .setRolls(ConstantValue.exactly(1F))
                            .add(AlternativesEntry.alternatives(
                                    LootItem.lootTableItem(block)
                                            .when(MatchTool.toolMatches(ItemPredicate.Builder.item().of(Tags.Items.TOOLS_SHEAR))),
                                    LootItem.lootTableItem(Items.WHEAT_SEEDS)
                                            .when(LootItemRandomChanceCondition.randomChance(TALL_GRASS_SEED_CHANCE))
                                            .apply(ApplyExplosionDecay.explosionDecay()))))))
                    .decoration());

    /** 魔力果实（原作 ItemFruit = ItemFood(8, 10F)）：海纳尔唯一的天然食物，一个补 8 点饥饿并把饱和度补满 */
    public static final DeferredItem<Item> MAGICAL_FRUIT = ECItems.register("magical_fruit",
            () -> new Item(new Item.Properties().food(new FoodProperties.Builder().nutrition(FRUIT_NUTRITION).saturationModifier(FRUIT_SATURATION).build())),
            ItemSpec.generated("item/fruit"));

    // 原作 3~7 + nextInt(1 + 时运)、封顶 9，就是原版 uniform_bonus_count ×1 + limit_count 9；
    // 原作 Material.CACTUS，推动时碎
    public static final DeferredBlock<Block> MAGICAL_FRUIT_BLOCK = ECBlocks.register("magical_fruit_block",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT)
                    .strength(1F, ECBlocks.legacyResistance(1F, 1F, true)).sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY)),
            BlockSpec.of(BlockSpec.cubeAll("block/firstworld/magicalfruit"))
                    .blockTags(BlockTags.MINEABLE_WITH_AXE)
                    .loot((loot, block) -> loot.table(block, loot.silkTouchOr(block, LootItem.lootTableItem(MAGICAL_FRUIT.get())
                            .apply(SetItemCountFunction.setCount(UniformGenerator.between(FRUIT_MIN, FRUIT_MAX)))
                            .apply(ApplyBonusCount.addUniformBonusCount(loot.enchantment(Enchantments.FORTUNE), 1))
                            .apply(LimitCount.limitCount(IntRange.upperBound(FRUIT_CAP))))))
                    .decoration());

    // 古代墓穴的拼件经 HoannaStructureBlocks.root() 按注册名取它，生存里只能从墓穴挖
    public static final DeferredBlock<Block> ROOT = ECBlocks.register("root",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).instrument(NoteBlockInstrument.BASS)
                    .strength(1F, ECBlocks.legacyResistance(1F, 1F, true)).sound(SoundType.WOOD).ignitedByLava()),
            BlockSpec.of(BlockSpec.cubeAll("block/firstworld/root")).blockTags(BlockTags.MINEABLE_WITH_AXE).decoration());

    public static final ResourceKey<ConfiguredFeature<?, ?>> HOANNA_TREES_CONFIGURED = configured("hoanna_trees");
    public static final ResourceKey<ConfiguredFeature<?, ?>> GREEN_FLOWER_PATCH_CONFIGURED = configured("green_flower_patch");
    public static final ResourceKey<ConfiguredFeature<?, ?>> HOANNA_GRASS_PATCH_CONFIGURED = configured("hoanna_grass_patch");
    public static final ResourceKey<ConfiguredFeature<?, ?>> DREAD_CACTUS_PATCH_CONFIGURED = configured("dread_cactus_patch");
    public static final ResourceKey<ConfiguredFeature<?, ?>> MAGICAL_FRUIT_PATCH_CONFIGURED = configured("magical_fruit_patch");

    public static final ResourceKey<PlacedFeature> HOANNA_TREES = placed("hoanna_trees");
    public static final ResourceKey<PlacedFeature> GREEN_FLOWER_PATCH = placed("green_flower_patch");
    public static final ResourceKey<PlacedFeature> HOANNA_GRASS_PATCH = placed("hoanna_grass_patch");
    public static final ResourceKey<PlacedFeature> DREAD_CACTUS_PATCH = placed("dread_cactus_patch");
    public static final ResourceKey<PlacedFeature> MAGICAL_FRUIT_PATCH = placed("magical_fruit_patch");
    // rarity_filter 3，约每 32 区块一座；feature 仍是 elder_mrucu，主世界那份稀有度 16，不进海纳尔
    public static final ResourceKey<PlacedFeature> ELDER_MRUCU_HOANNA = placed("elder_mrucu_hoanna");

    private ECHoannaNature() {
    }

    private static ResourceKey<ConfiguredFeature<?, ?>> configured(String name) {
        return ResourceKey.create(Registries.CONFIGURED_FEATURE, EssentialCraft5.id(name));
    }

    private static ResourceKey<PlacedFeature> placed(String name) {
        return ResourceKey.create(Registries.PLACED_FEATURE, EssentialCraft5.id(name));
    }

    public static void init() {
    }
}
