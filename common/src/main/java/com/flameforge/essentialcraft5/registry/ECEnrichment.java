package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.EnrichmentControllerBlock;
import com.flameforge.essentialcraft5.block.EnrichmentMachineBlock;
import com.flameforge.essentialcraft5.block.EnrichmentPartBlock;
import com.flameforge.essentialcraft5.block.EnrichmentRedstoneControllerBlock;
import com.flameforge.essentialcraft5.block.IntersectorBlock;
import com.flameforge.essentialcraft5.blockentity.EnrichmentAcceptorBlockEntity;
import com.flameforge.essentialcraft5.blockentity.EnrichmentControllerBlockEntity;
import com.flameforge.essentialcraft5.blockentity.EnrichmentEjectorBlockEntity;
import com.flameforge.essentialcraft5.blockentity.EnrichmentHoldingChamberBlockEntity;
import com.flameforge.essentialcraft5.blockentity.EnrichmentRedstoneControllerBlockEntity;
import com.flameforge.essentialcraft5.blockentity.EnrichmentStateCheckerBlockEntity;
import com.flameforge.essentialcraft5.blockentity.IntersectorBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.CondensedMatrixItem;
import com.flameforge.essentialcraft5.menu.EnrichmentAcceptorMenu;
import com.flameforge.essentialcraft5.menu.EnrichmentStateCheckerMenu;
import com.flameforge.essentialcraft5.menu.IntersectorMenu;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

// 富集仓部件原作注册名 ecXxx 一律改成 ec_xxx（ecHoldingChamber → ec_holding_chamber），intersector 不变。
// 稳定器 ecBalancer → ec_balancer 在 ECPentacle 注册，控制器每 20 tick 给仓内聚集体续 40 tick 稳定期。
// 外壳标签 CASING 由本模块建，别的模块往自己的标签文件里加护板；凝结分支要数的护板是方块标签 essentialcraft5:condense_casing。
// 凝结的判定和产物规矩在 EnrichmentControllerBlockEntity 类注释。
public final class ECEnrichment {

    // 对应原作 StructureRegistry 的 MRUCUEC 列表
    public static final TagKey<Block> CASING = ECTags.modBlock("mrucuec_casing");

    public static final DeferredBlock<EnrichmentControllerBlock> EC_CONTROLLER = ECBlocks.register("ec_controller",
            () -> new EnrichmentControllerBlock(part()),
            BlockSpec.of(BlockSpec.cubeAll("block/mrucueccontroller")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EnrichmentControllerBlockEntity>> EC_CONTROLLER_BE =
            ECBlockEntities.type("ec_controller", EnrichmentControllerBlockEntity::new, EC_CONTROLLER);

    public static final DeferredBlock<EnrichmentPartBlock> EC_HOLDING_CHAMBER = ECBlocks.register("ec_holding_chamber",
            () -> new EnrichmentPartBlock(part(), () -> ECEnrichment.EC_HOLDING_CHAMBER_BE.get()),
            BlockSpec.of(BlockSpec.cubeAll("block/mrucuecmruholdingchamber")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EnrichmentHoldingChamberBlockEntity>> EC_HOLDING_CHAMBER_BE =
            ECBlockEntities.type("ec_holding_chamber", EnrichmentHoldingChamberBlockEntity::new, EC_HOLDING_CHAMBER);

    public static final DeferredBlock<EnrichmentMachineBlock<EnrichmentAcceptorBlockEntity>> EC_ACCEPTOR = ECBlocks.register("ec_acceptor",
            () -> new EnrichmentMachineBlock<>(part(), () -> ECEnrichment.EC_ACCEPTOR_BE.get(), true),
            BlockSpec.of(BlockSpec.cubeAll("block/mrucuecmruacceptor")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EnrichmentAcceptorBlockEntity>> EC_ACCEPTOR_BE =
            ECBlockEntities.type("ec_acceptor", EnrichmentAcceptorBlockEntity::new, EC_ACCEPTOR);

    public static final DeferredHolder<MenuType<?>, MenuType<EnrichmentAcceptorMenu>> EC_ACCEPTOR_MENU =
            ECMenus.register("ec_acceptor", EnrichmentAcceptorMenu::new);

    public static final DeferredBlock<EnrichmentPartBlock> EC_EJECTOR = ECBlocks.register("ec_ejector",
            () -> new EnrichmentPartBlock(part(), () -> ECEnrichment.EC_EJECTOR_BE.get()),
            BlockSpec.of(BlockSpec.cubeAll("block/mrucuecmruejector")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EnrichmentEjectorBlockEntity>> EC_EJECTOR_BE =
            ECBlockEntities.type("ec_ejector", EnrichmentEjectorBlockEntity::new, EC_EJECTOR);

    public static final DeferredBlock<EnrichmentMachineBlock<EnrichmentStateCheckerBlockEntity>> EC_STATE_CHECKER = ECBlocks.register("ec_state_checker",
            () -> new EnrichmentMachineBlock<>(part(), () -> ECEnrichment.EC_STATE_CHECKER_BE.get(), false),
            BlockSpec.of(BlockSpec.cubeAll("block/mrucuecmrustatechecker")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EnrichmentStateCheckerBlockEntity>> EC_STATE_CHECKER_BE =
            ECBlockEntities.type("ec_state_checker", EnrichmentStateCheckerBlockEntity::new, EC_STATE_CHECKER);

    public static final DeferredHolder<MenuType<?>, MenuType<EnrichmentStateCheckerMenu>> EC_STATE_CHECKER_MENU =
            ECMenus.register("ec_state_checker", EnrichmentStateCheckerMenu::new);

    public static final DeferredBlock<EnrichmentRedstoneControllerBlock> EC_REDSTONE_CONTROLLER = ECBlocks.register("ec_redstone_controller",
            () -> new EnrichmentRedstoneControllerBlock(part()),
            BlockSpec.of(BlockSpec.cubeAll("block/mrucuecredstonecontroller")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EnrichmentRedstoneControllerBlockEntity>> EC_REDSTONE_CONTROLLER_BE =
            ECBlockEntities.type("ec_redstone_controller", EnrichmentRedstoneControllerBlockEntity::new, EC_REDSTONE_CONTROLLER);

    public static final DeferredBlock<IntersectorBlock> INTERSECTOR = ECBlocks.register("intersector",
            () -> new IntersectorBlock(ECBlocks.machine(MapColor.STONE, 1F, ECBlocks.legacyResistance(1F, 1F, true)).noOcclusion()),
            BlockSpec.of(BlockSpec.existing("intersector")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<IntersectorBlockEntity>> INTERSECTOR_BE =
            ECBlockEntities.type("intersector", IntersectorBlockEntity::new, INTERSECTOR);

    public static final DeferredHolder<MenuType<?>, MenuType<IntersectorMenu>> INTERSECTOR_MENU =
            ECMenus.register("intersector", IntersectorMenu::new);

    public static final DeferredItem<CondensedMatrixItem> CONDENSED_MATRIX = ECItems.register("condensed_matrix",
            () -> new CondensedMatrixItem(new Item.Properties().rarity(Rarity.UNCOMMON)), ItemSpec.generated("item/condensed_matrix"));

    private ECEnrichment() {
    }

    private static BlockBehaviour.Properties part() {
        return ECBlocks.machine(MapColor.COLOR_PURPLE, 3F, ECBlocks.legacyResistance(3F, 15F, false));
    }

    public static void init() {
        ECConfig.machine(EnrichmentControllerBlockEntity.Config::define);
        ECConfig.machine(IntersectorBlockEntity.Config::define);
    }
}
