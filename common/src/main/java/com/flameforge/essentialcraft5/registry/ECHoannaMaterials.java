package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.item.HoannaSpecialtyItem;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

// 几路都要引用（升阶配方、勘测图、掉落表、巢穴奖励、六阶祭品），所以先在这里注册，不归哪一路。
// 霜髓只有精准采集才掉本体，否则什么都不掉；滑度同浮冰、不融化（普通方块，不是冰），不当冷凝器的冷源。
// 四种结晶、霜髓和 ECHoannaSurvey 的渊盐进物品标签 hoanna_specialties，矩阵阶六阶的祭品读它。
// 贴图都是换色的占位图，正式贴图另画后同名覆盖。
public final class ECHoannaMaterials {

    public static final TagKey<Item> HOANNA_SPECIALTIES = ECTags.modItem("hoanna_specialties");

    /** 霜髓的滑度（同原版浮冰） */
    public static final float FROST_MARROW_FRICTION = 0.98F;
    public static final int FROST_MARROW_LIGHT = 3;

    public static final DeferredItem<HoannaSpecialtyItem> LEY_CRYSTAL = crystal("ley_crystal", Rarity.COMMON);
    public static final DeferredItem<HoannaSpecialtyItem> RADIANT_CRYSTAL = crystal("radiant_crystal", Rarity.COMMON);
    public static final DeferredItem<HoannaSpecialtyItem> TIDE_CRYSTAL = crystal("tide_crystal", Rarity.COMMON);
    public static final DeferredItem<HoannaSpecialtyItem> UMBRAL_CRYSTAL = crystal("umbral_crystal", Rarity.UNCOMMON);

    public static final DeferredBlock<Block> FROST_MARROW = ECBlocks.register("frost_marrow",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.ICE).instrument(NoteBlockInstrument.CHIME)
                    .strength(2F).friction(FROST_MARROW_FRICTION).lightLevel(state -> FROST_MARROW_LIGHT).sound(SoundType.GLASS)),
            BlockSpec.of(BlockSpec.cubeAll("block/hoanna/frost_marrow")).loot((loot, block) -> loot.silkTouchOnly(block)));

    private ECHoannaMaterials() {
    }

    private static DeferredItem<HoannaSpecialtyItem> crystal(String name, Rarity rarity) {
        return ECItems.register(name, () -> new HoannaSpecialtyItem(new Item.Properties().rarity(rarity), name), ItemSpec.generated("item/" + name));
    }

    public static void init() {
    }
}
