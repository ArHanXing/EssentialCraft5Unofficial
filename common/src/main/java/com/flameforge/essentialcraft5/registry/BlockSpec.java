package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.datagen.ECBlockLoot;
import com.flameforge.essentialcraft5.datagen.ECBlockStateProvider;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

// datagen 按它生成方块状态、模型、战利品表和标签，模块不用改 datagen 代码。
// 默认掉自己、进 mineable/pickaxe、带同名 BlockItem；模型没有默认，漏了 datagen 会报错。
// 这里的 lambda 只在 datagen 时执行，游戏运行时碰不到 datagen 的类。
public final class BlockSpec {

    @FunctionalInterface
    public interface ModelGen {
        void generate(ECBlockStateProvider provider, Block block);
    }

    @FunctionalInterface
    public interface LootGen {
        void generate(ECBlockLoot loot, Block block);
    }

    final ModelGen model;
    LootGen loot = ECBlockLoot::self;
    final List<TagKey<Block>> blockTags = new ArrayList<>(List.of(BlockTags.MINEABLE_WITH_PICKAXE));
    final List<TagKey<Item>> itemTags = new ArrayList<>();
    Function<Block, Item> itemFactory = block -> new BlockItem(block, new Item.Properties());
    boolean creativeTab = true;
    boolean decoration = false;

    private BlockSpec(ModelGen model) {
        this.model = model;
    }

    public static BlockSpec of(ModelGen model) {
        return new BlockSpec(model);
    }

    public BlockSpec loot(LootGen loot) {
        this.loot = loot;
        return this;
    }

    @SafeVarargs
    public final BlockSpec blockTags(TagKey<Block>... tags) {
        blockTags.clear();
        Collections.addAll(blockTags, tags);
        return this;
    }

    @SafeVarargs
    public final BlockSpec addBlockTags(TagKey<Block>... tags) {
        Collections.addAll(blockTags, tags);
        return this;
    }

    @SafeVarargs
    public final BlockSpec itemTags(TagKey<Item>... tags) {
        Collections.addAll(itemTags, tags);
        return this;
    }

    // 传 null 表示没有物品（技术性方块）
    public BlockSpec item(Function<Block, Item> factory) {
        this.itemFactory = factory;
        return this;
    }

    public BlockSpec hidden() {
        this.creativeTab = false;
        return this;
    }

    public boolean inCreativeTab() {
        return creativeTab && itemFactory != null;
    }

    // 进创造栏「装饰」页、不进「方块」页，开发展示厅的方块排也跳过；和 hidden() 同时用时哪一页都不进
    public BlockSpec decoration() {
        this.decoration = true;
        return this;
    }

    public boolean isDecoration() {
        return decoration;
    }

    public ModelGen model() {
        return model;
    }

    public LootGen lootGen() {
        return loot;
    }

    public List<TagKey<Block>> blockTagList() {
        return blockTags;
    }

    public List<TagKey<Item>> itemTagList() {
        return itemTags;
    }

    // 贴图路径相对 textures/，如 "block/creativemrustorage"
    public static ModelGen cubeAll(String texture) {
        return (provider, block) -> provider.cubeAll(block, texture);
    }

    public static ModelGen existing(String model) {
        return (provider, block) -> provider.existing(block, model);
    }

    // particle 是破坏粒子用的贴图
    public static ModelGen obj(String objName, String particle) {
        return (provider, block) -> provider.obj(block, objName, particle);
    }

    // 植物类模型都画在 cutout 层

    public static ModelGen cross(String texture) {
        return (provider, block) -> provider.cross(block, texture);
    }

    // 染色要模块自己在客户端注册 BlockColor / ItemColor，方块用 BiomeColors.getAverageGrassColor
    public static ModelGen tintedCross(String texture) {
        return (provider, block) -> provider.tintedCross(block, texture);
    }

    public static ModelGen cactus(String side, String top, String bottom) {
        return (provider, block) -> provider.cactus(block, side, top, bottom);
    }
}
