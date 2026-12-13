package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.FacingMachineBlock;
import com.flameforge.essentialcraft5.block.MagicalHopperBlock;
import com.flameforge.essentialcraft5.blockentity.MagicalHopperBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.FilterItem;
import com.flameforge.essentialcraft5.menu.FilterMenu;
import com.flameforge.essentialcraft5.menu.MagicalHopperMenu;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

// 新旧名：magicalHopper → magical_hopper；itemFilter meta 0 / 2 → whitelist_filter / blacklist_filter，
// meta 1 / 3 → advanced_whitelist_filter / advanced_blacklist_filter；原名魔力仓库节点过滤器，魔力仓库去掉了。
// 别的模块要用过滤器只认 api/IItemFilter 和物品标签 essentialcraft5:filters，不 import 这里的类。
public final class ECLogistics {

    /** 原作 registerBlockSimple(…, "magicalHopper", 1, 1, 15)：先抗爆后硬度，不透光（普通实心方块） */
    public static final DeferredBlock<MagicalHopperBlock> MAGICAL_HOPPER = ECBlocks.register("magical_hopper",
            () -> new MagicalHopperBlock(ECBlocks.machine(MapColor.STONE, 1F, ECBlocks.legacyResistance(1F, 1F, true))),
            BlockSpec.of((provider, block) -> {
                // 原作 blockstate magicalhopper.json：原版 orientable（正面朝北），top / side = 强化石，front = 漏斗口；uvlock。
                // 朝上 / 朝下照原作转 x（原作写的 -90 在 1.20 要写 270）
                ModelFile model = provider.models().orientable(provider.name(block), provider.tex("block/fortifiedstone"),
                        provider.tex("block/magicalhopper"), provider.tex("block/fortifiedstone"));
                provider.getVariantBuilder(block).forAllStates(state -> {
                    Direction facing = FacingMachineBlock.facing(state);
                    int x = facing == Direction.DOWN ? 90 : facing == Direction.UP ? 270 : 0;
                    int y = facing.getAxis().isHorizontal() ? ((int) facing.toYRot() + 180) % 360 : 0;
                    return ConfiguredModel.builder().modelFile(model).rotationX(x).rotationY(y).uvLock(true).build();
                });
                provider.simpleBlockItem(block, model);
            }));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MagicalHopperBlockEntity>> MAGICAL_HOPPER_BE =
            ECBlockEntities.type("magical_hopper", MagicalHopperBlockEntity::new, MAGICAL_HOPPER);

    public static final DeferredHolder<MenuType<?>, MenuType<MagicalHopperMenu>> MAGICAL_HOPPER_MENU =
            ECMenus.register("magical_hopper", MagicalHopperMenu::new);

    public static final DeferredItem<FilterItem> WHITELIST_FILTER = ECItems.register("whitelist_filter",
            () -> new FilterItem(new Item.Properties().stacksTo(1), false), ItemSpec.generated("item/itemfilter"));

    public static final DeferredItem<FilterItem> BLACKLIST_FILTER = ECItems.register("blacklist_filter",
            () -> new FilterItem(new Item.Properties().stacksTo(1), true), ItemSpec.generated("item/itemfilterb"));

    // 普通过滤器加 4 块虚空板升级，保留 NBT 的有序配方把样本和开关原样带过来；拿白名单当中心做不出高级黑名单
    public static final DeferredItem<FilterItem> ADVANCED_WHITELIST_FILTER = ECItems.register("advanced_whitelist_filter",
            () -> new FilterItem(new Item.Properties().stacksTo(1), false, true), ItemSpec.generated("item/itemfilteradvanced"));

    public static final DeferredItem<FilterItem> ADVANCED_BLACKLIST_FILTER = ECItems.register("advanced_blacklist_filter",
            () -> new FilterItem(new Item.Properties().stacksTo(1), true, true), ItemSpec.generated("item/itemfilteradvancedb"));

    public static final DeferredHolder<MenuType<?>, MenuType<FilterMenu>> FILTER_MENU = ECMenus.register("filter", FilterMenu::new);

    private ECLogistics() {
    }

    public static void init() {
        ECConfig.machine(MagicalHopperBlockEntity.Config::define);
    }
}
