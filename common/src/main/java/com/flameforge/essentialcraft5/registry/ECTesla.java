package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.MRUCoilBlock;
import com.flameforge.essentialcraft5.block.MRUCoilHardenerBlock;
import com.flameforge.essentialcraft5.blockentity.MRUCoilBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.PlayerListItem;
import com.flameforge.essentialcraft5.menu.MRUCoilMenu;
import com.flameforge.essentialcraft5.structure.StructurePattern;
import com.flameforge.essentialcraft5.structure.StructurePatterns;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

// 线圈是本模组唯一会打玩家的东西：打敌对生物和白名单以外的玩家，主人永远不打，PvP 关了也打，不看领地。
// 判定只用 COIL_FOUNDATION（7×7 十字圆形的 25 格底座，原点在底座正中），基座层数另数；COIL_STRUCTURE 只给手册和进度用。
// 底座方块走 MRU_COIL_BASE 标签，以后的虚空石、恶魔护板在各自的标签文件里追加。
// 新旧名：mruCoil → mru_coil、mruCoilHardener → mru_coil_hardener、genItem:43 → mru_magnet、playerList → player_list。
public final class ECTesla {

    public static final TagKey<Block> MRU_COIL_BASE = ECTags.modBlock("mru_coil_base");

    public static final TagKey<EntityType<?>> MRU_COIL_IMMUNE =
            TagKey.create(Registries.ENTITY_TYPE, EssentialCraft5.id("mru_coil_immune"));

    public static final DeferredBlock<MRUCoilBlock> MRU_COIL = ECBlocks.register("mru_coil",
            () -> new MRUCoilBlock(ECBlocks.machine(MapColor.COLOR_PURPLE, 1F, ECBlocks.legacyResistance(1F, 100F, true)).noOcclusion()),
            BlockSpec.of(BlockSpec.existing("mru_coil")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MRUCoilBlockEntity>> MRU_COIL_BE =
            ECBlockEntities.type("mru_coil", MRUCoilBlockEntity::new, MRU_COIL);

    public static final DeferredHolder<MenuType<?>, MenuType<MRUCoilMenu>> MRU_COIL_MENU = ECMenus.register("mru_coil", MRUCoilMenu::new);

    // 原作的方块实体只为客户端冒火花，这里不要方块实体
    public static final DeferredBlock<MRUCoilHardenerBlock> MRU_COIL_HARDENER = ECBlocks.register("mru_coil_hardener",
            () -> new MRUCoilHardenerBlock(ECBlocks.machine(MapColor.COLOR_PURPLE, 1F, ECBlocks.legacyResistance(1F, 100F, true)).noOcclusion()),
            BlockSpec.of(BlockSpec.obj("mrucoilhardener", "block/model/mrucoilhardener")));

    public static final DeferredItem<Item> MRU_MAGNET = ECItems.register("mru_magnet",
            () -> new Item(new Item.Properties()), ItemSpec.generated("item/misc/mrumagnet"));

    public static final DeferredItem<PlayerListItem> PLAYER_LIST = ECItems.register("player_list",
            () -> new PlayerListItem(new Item.Properties().stacksTo(1)), ItemSpec.generated("minecraft:item/paper"));

    // 字段必须写在它引用的 RegistryObject 之后；规则里的方块都是 Supplier，用到时才取

    public static final ResourceLocation COIL_STRUCTURE_ID = EssentialCraft5.id("mru_coil");

    public static final StructurePattern.Rule BASE_RULE = StructurePattern.Rule.tag(MRU_COIL_BASE,
            () -> ECAlloys.MAGIC_PLATING.get().defaultBlockState(), "structure.essentialcraft5.mru_coil.base");

    public static final StructurePattern.Rule HARDENER_RULE =
            StructurePattern.Rule.block(MRU_COIL_HARDENER, "structure.essentialcraft5.mru_coil.hardener").optional();

    // 原点在最下面那层基座正下方（没有基座时线圈正下方），中心格本身也要是底座方块
    public static final StructurePattern COIL_FOUNDATION = StructurePatterns.register(EssentialCraft5.id("mru_coil_foundation"),
            StructurePattern.builder()
                    .where('P', BASE_RULE)
                    .where('C', BASE_RULE)
                    .anchor('C')
                    .layer("  PPP  ",
                            "   P   ",
                            "P PPP P",
                            "PPPCPPP",
                            "P PPP P",
                            "   P   ",
                            "  PPP  ")
                    .build());

    // 不参与判定：基座层数可变，线圈自己数基座、再用 COIL_FOUNDATION 判底座
    public static final StructurePattern COIL_STRUCTURE = StructurePatterns.register(EssentialCraft5.id("mru_coil"),
            StructurePattern.builder()
                    .where('P', BASE_RULE)
                    .where('H', HARDENER_RULE)
                    .where('M', StructurePattern.Rule.block(MRU_COIL))
                    .anchor('M')
                    .layer("  PPP  ", "   P   ", "P PPP P", "PPPPPPP", "P PPP P", "   P   ", "  PPP  ")
                    .layer("       ", "       ", "       ", "   H   ", "       ", "       ", "       ")
                    .layer("       ", "       ", "       ", "   H   ", "       ", "       ", "       ")
                    .layer("       ", "       ", "       ", "   M   ", "       ", "       ", "       ")
                    .build());

    private ECTesla() {
    }

    public static void init() {
        ECConfig.machine(MRUCoilBlockEntity.Config::define);
    }
}
