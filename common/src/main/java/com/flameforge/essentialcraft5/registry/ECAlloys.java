package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.DyeableBlock;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.client.model.generators.BlockModelBuilder;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

// genItem:N 见各字段，magicPurifyed* 改拼成 magic_purified_*；magicPlating / platingPale → magic_plating / pale_plating。
// fFence / magicFence → fortified_stone_fence / magic_fence；crystalLamp:0~5 拆成六种 *_crystal_lamp。
// 淡青四样只进本模组的「原版或淡青」标签，不进 c 命名空间的共享标签：原作 allowPaleItemsInOtherRecipes 能把 1 颗钻石变成 4 颗「钻石」。
// 黄金法球和淡青块的配方是预写的，带 neoforge:item_exists，等注册它们的模块上了才生效。
public final class ECAlloys {

    // 原作 genItem:3；和水晶提取器抽的「元素精华」不是一种东西
    public static final DeferredItem<Item> MAGICAL_ESSENCE = item("magical_essence", "magicalessence");
    // 原作 genItem:20
    public static final DeferredItem<Item> CRYSTAL_DUST = item("crystal_dust", "crystaldust");
    // 原作 genItem:79
    public static final DeferredItem<Item> MAGIC_PURIFIED_BLAZE_ALLOY = item("magic_purified_blaze_alloy", "magicpurifyedblazealloy");
    // 原作 genItem:9
    public static final DeferredItem<Item> MAGIC_PURIFIED_GLASS_ALLOY = item("magic_purified_glass_alloy", "magicpurifyedglassalloy");
    // 原作 genItem:11
    public static final DeferredItem<Item> MAGIC_PURIFIED_REDSTONE_ALLOY = item("magic_purified_redstone_alloy", "magicpurifyedredstonealloy");
    // 原作 genItem:10
    public static final DeferredItem<Item> MAGIC_PURIFIED_GOLD_ALLOY = item("magic_purified_gold_alloy", "magicpurifyedgoldalloy");
    // 原作 genItem:0
    public static final DeferredItem<Item> COMBINED_MAGICAL_ALLOYS = item("combined_magical_alloys", "combinedmagicalalloys");
    // 原作 genItem:32
    public static final DeferredItem<Item> SUN_IMBUED_GLASS = item("sun_imbued_glass", "sunimbuedglass");
    // 原作 genItem:44
    public static final DeferredItem<Item> MRU_RESONATING_CRYSTAL = item("mru_resonating_crystal", "mruresonatingcrystal");

    // 原作 genItem:38
    public static final DeferredItem<Item> PALE_PEARL = item("pale_pearl", "palepearl");
    // 原作 genItem:39
    public static final DeferredItem<Item> PALE_INGOT = item("pale_ingot", "paleingot");
    // 原作 genItem:41，原作显示名 Pale Plating，和方块同名
    public static final DeferredItem<Item> PALE_PLATE = item("pale_plate", "paleplate");
    // 原作 genItem:42
    public static final DeferredItem<Item> PALE_CORE = item("pale_core", "palecore");

    // 原作硬度 3、抗爆 15，先硬度后抗爆，换算成抗爆 9
    public static final DeferredBlock<DyeableBlock> MAGIC_PLATING = plating("magic_plating", MapColor.COLOR_PURPLE, 15F,
            "block/magicplatingblock");
    // 原作硬度 3、抗爆 100，先硬度后抗爆，换算成抗爆 60
    public static final DeferredBlock<DyeableBlock> PALE_PLATING = plating("pale_plating", MapColor.LAPIS, 100F,
            "block/paleplatingblock");

    public static final DeferredBlock<FenceBlock> FORTIFIED_STONE_FENCE = fence("fortified_stone_fence", MapColor.STONE,
            "block/fortifiedstone");
    public static final DeferredBlock<FenceBlock> MAGIC_FENCE = fence("magic_fence", MapColor.COLOR_PURPLE,
            "block/magicplatingblock");

    // 水晶灯：原作硬度 0.4、抗爆 1，先硬度后抗爆，换算成抗爆 0.6

    // 原作 setLightLevel(1F)，即 15
    public static final int LAMP_LIGHT = 15;

    public static final DeferredBlock<Block> FIRE_CRYSTAL_LAMP = lamp("fire_crystal_lamp", "fire");
    public static final DeferredBlock<Block> WATER_CRYSTAL_LAMP = lamp("water_crystal_lamp", "water");
    public static final DeferredBlock<Block> EARTH_CRYSTAL_LAMP = lamp("earth_crystal_lamp", "earth");
    public static final DeferredBlock<Block> AIR_CRYSTAL_LAMP = lamp("air_crystal_lamp", "air");
    public static final DeferredBlock<Block> ELEMENTAL_CRYSTAL_LAMP = lamp("elemental_crystal_lamp", "elemental");
    public static final DeferredBlock<Block> MITHRILINE_CRYSTAL_LAMP = lamp("mithriline_crystal_lamp", "mithriline");

    private ECAlloys() {
    }

    // 只为触发类加载，静态字段那时就登记进 DeferredRegister 了
    public static void init() {
    }

    private static DeferredItem<Item> item(String name, String texture) {
        return ECItems.register(name, () -> new Item(new Item.Properties()), ItemSpec.generated("item/misc/" + texture));
    }

    // 原作用 CTM 贴图 X_ct，这边没有 CTM，和魔力强化石一样用不带 _ct 的那张
    private static DeferredBlock<DyeableBlock> plating(String name, MapColor color, float legacyResistance, String texture) {
        return ECBlocks.register(name, () -> new DyeableBlock(BlockBehaviour.Properties.of()
                        .mapColor(color)
                        .instrument(NoteBlockInstrument.BASEDRUM)
                        .strength(3F, ECBlocks.legacyResistance(3F, legacyResistance, false))
                        .requiresCorrectToolForDrops(), false),
                BlockSpec.of(dyeableModel(texture)));
    }

    // 原作硬度 3、抗爆 15，换算成抗爆 9。
    // 不进 c:fences：那是给「任意栅栏」配方用的共享标签
    private static DeferredBlock<FenceBlock> fence(String name, MapColor color, String texture) {
        return ECBlocks.register(name, () -> new FenceBlock(BlockBehaviour.Properties.of()
                        .mapColor(color)
                        .instrument(NoteBlockInstrument.BASEDRUM)
                        .strength(3F, ECBlocks.legacyResistance(3F, 15F, false))
                        .requiresCorrectToolForDrops()),
                BlockSpec.of((provider, block) -> {
                            ResourceLocation tex = provider.tex(texture);
                            provider.fenceBlock((FenceBlock) block, tex);
                            provider.itemModels().fenceInventory(provider.name(block), tex);
                        })
                        .addBlockTags(BlockTags.FENCES)
                        .itemTags(ItemTags.FENCES));
    }

    private static DeferredBlock<Block> lamp(String name, String texture) {
        return ECBlocks.register(name, () -> new Block(BlockBehaviour.Properties.of()
                        .mapColor(MapColor.STONE)
                        .instrument(NoteBlockInstrument.BASEDRUM)
                        .strength(0.4F, ECBlocks.legacyResistance(0.4F, 1F, false))
                        .lightLevel(state -> LAMP_LIGHT)
                        .requiresCorrectToolForDrops()),
                BlockSpec.of(BlockSpec.cubeAll("block/lamp/" + texture)));
    }

    private static BlockSpec.ModelGen dyeableModel(String texture) {
        return (provider, block) -> {
            ResourceLocation tex = provider.tex(texture);
            BlockModelBuilder model = provider.models().withExistingParent(provider.name(block), provider.modLoc("block/cube_colored"))
                    .texture("particle", tex);
            for (Direction direction : Direction.values()) {
                model.texture(direction.getSerializedName(), tex);
            }
            provider.simpleBlockWithItem(block, model);
        };
    }
}
