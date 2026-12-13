package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.MRUConverterBlock;
import com.flameforge.essentialcraft5.blockentity.MRUConverterBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MRUConverterBlockEntity.ConverterTier;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.MRUConverterMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

// 本模组唯一的联动，「不做任何联动」只对这一组机器例外：MRU 换成 Forge 能量或植物魔法的魔力，推给贴着它六个面、收得下的方块。
// 五台共用方块类、方块实体类和菜单类型，档位是 ConverterTier；无尽档注册在 ECCreative，方块实体类型也另有一个。
// 植物魔法是可选的：魔力只经 compat/botania/ManaBridge 推，没装时魔力按钮灰掉，任何类都不会去加载植物魔法的类型。
public final class ECConverters {

    public static final DeferredBlock<MRUConverterBlock> MRU_CONVERTER = ECBlocks.register("mru_converter",
            () -> new MRUConverterBlock(ConverterTier.BASIC, survival(MapColor.COLOR_PURPLE)),
            BlockSpec.of(MRUConverterBlock.models("basic")));

    public static final DeferredBlock<MRUConverterBlock> PALE_MRU_CONVERTER = ECBlocks.register("pale_mru_converter",
            () -> new MRUConverterBlock(ConverterTier.PALE, survival(MapColor.COLOR_BLUE)),
            BlockSpec.of(MRUConverterBlock.models("pale")));

    public static final DeferredBlock<MRUConverterBlock> MITHRILINE_MRU_CONVERTER = ECBlocks.register("mithriline_mru_converter",
            () -> new MRUConverterBlock(ConverterTier.MITHRILINE, survival(MapColor.COLOR_GREEN)),
            BlockSpec.of(MRUConverterBlock.models("mithriline")));

    public static final DeferredBlock<MRUConverterBlock> DEMONIC_MRU_CONVERTER = ECBlocks.register("demonic_mru_converter",
            () -> new MRUConverterBlock(ConverterTier.DEMONIC, survival(MapColor.COLOR_RED)),
            BlockSpec.of(MRUConverterBlock.models("demonic")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MRUConverterBlockEntity>> MRU_CONVERTER_BE =
            ECBlockEntities.type("mru_converter", MRUConverterBlockEntity::new,
                    MRU_CONVERTER, PALE_MRU_CONVERTER, MITHRILINE_MRU_CONVERTER, DEMONIC_MRU_CONVERTER);

    // 客户端按额外数据里的档位定槽数，无尽档没有宝石槽
    public static final DeferredHolder<MenuType<?>, MenuType<MRUConverterMenu>> MRU_CONVERTER_MENU =
            ECMenus.register("mru_converter", MRUConverterMenu::new);

    private ECConverters() {
    }

    private static BlockBehaviour.Properties survival(MapColor color) {
        return ECBlocks.machine(color, 1F, ECBlocks.legacyResistance(1F, 1F, true));
    }

    // 无尽档的 infinite.max_mru_per_tick 也在 machines.mru_converter 这一小节里，ECCreative 不用另外登记
    public static void init() {
        ECConfig.machine(MRUConverterBlockEntity.Config::define);
    }
}
