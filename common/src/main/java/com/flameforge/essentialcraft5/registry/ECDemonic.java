package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.DyeableBlock;
import com.flameforge.essentialcraft5.item.CapturedSoulItem;
import com.flameforge.essentialcraft5.item.SoulScriberItem;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

// genitem 52 / 54 / 53 → ackronite_ingot / demonic_plate / demonic_core；soul → captured_soul。
// 原作 1.12 版这条线做不出来（恶魔五芒星的配方写错了矿辞），这些数值 1.12 版的玩家没玩到过，照原作的数写。
// 恶魔核心、恶魔板进 cores/magic、plates/magic：原作同时登记了 coreMagic / plateMagic，现有收这两个标签的配方都能拿它们代用。
// 阿克罗尼特只能从恶魔交易来；别处按注册名预写的魔术师台升级、MRU 抗性、枪身、灵魂五芒星 3 档的格子，注册了就生效。
public final class ECDemonic {

    public static final DeferredItem<Item> ACKRONITE_INGOT = ECItems.register("ackronite_ingot",
            () -> new Item(new Item.Properties()), ItemSpec.generated("item/misc/ackroniteingot"));

    public static final DeferredItem<Item> DEMONIC_PLATE = ECItems.register("demonic_plate",
            () -> new Item(new Item.Properties()), ItemSpec.generated("item/misc/demonicplate"));

    public static final DeferredItem<Item> DEMONIC_CORE = ECItems.register("demonic_core",
            () -> new Item(new Item.Properties()), ItemSpec.generated("item/misc/demoniccore"));

    public static final DeferredItem<CapturedSoulItem> CAPTURED_SOUL = ECItems.register("captured_soul",
            () -> new CapturedSoulItem(new Item.Properties()), ItemSpec.generated("item/creaturesoul"));

    public static final DeferredBlock<DyeableBlock> DEMONIC_PLATING = ECBlocks.register("demonic_plating",
            () -> new DyeableBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED)
                    .instrument(NoteBlockInstrument.BASEDRUM)
                    .strength(3F, ECBlocks.legacyResistance(3F, 100F, false))
                    .requiresCorrectToolForDrops(), false),
            BlockSpec.of(ECMaterials.dyeableModel("block/demonicplatingblock", null)));

    // 原作 setFull3D，所以用手持模型
    public static final DeferredItem<SoulScriberItem> SOUL_SCRIBER = ECItems.register("soul_scriber",
            () -> new SoulScriberItem(new Item.Properties()), ItemSpec.handheld("item/tools/soulscriber").tags(ItemTags.SWORDS));

    private ECDemonic() {
    }

    public static void init() {
    }
}
