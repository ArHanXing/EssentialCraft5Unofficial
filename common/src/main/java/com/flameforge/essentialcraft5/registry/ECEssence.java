package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.api.IElementalCrystal;
import com.flameforge.essentialcraft5.block.CrystalControllerBlock;
import com.flameforge.essentialcraft5.block.CrystalExtractorBlock;
import com.flameforge.essentialcraft5.block.MagicLightBlock;
import com.flameforge.essentialcraft5.blockentity.CrystalControllerBlockEntity;
import com.flameforge.essentialcraft5.blockentity.CrystalExtractorBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.datagen.ECBlockLoot;
import com.flameforge.essentialcraft5.item.EssenceItem;
import com.flameforge.essentialcraft5.item.MagicalLanternItem;
import com.flameforge.essentialcraft5.menu.CrystalControllerMenu;
import com.flameforge.essentialcraft5.menu.CrystalExtractorMenu;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.List;

/**
 * 精华与焦点模块：水晶控制器、水晶提取器、魔力光源（方块）；精华 ×16、元素燃料 ×4、焦点 ×4、魔力灯笼（物品）。
 * <p>
 * 新旧注册名：crystalController → crystal_controller；crystalExtractor → crystal_extractor；torch（BlockMagicLight）→ magic_light；
 * essence:0~15 → {common, uncommon, rare, exceptional}_{fire, water, earth, air}_essence（meta = 稀有度 × 4 + 元素）；
 * elementalFuel:0~3 → {fire, water, earth, air}_elemental_fuel；fFocus / wFocus / eFocus / aFocus → {fire, water, earth, air}_focus；
 * magicalLantern → magical_lantern。
 * <p>
 * 元素水晶（ECCrystal 模块）只通过 {@link IElementalCrystal} 访问，不 import 它的类。
 * 物品标签 {@code essentialcraft5:essences}、{@code focuses} 由本模块建（tools/tags/ecessence.json），代码常量是 {@link #ESSENCES}、{@link #FOCUSES}。
 * 工作台配方在 data/essentialcraft5/recipes/essence/（tools/gen/essence_recipes.py 生成），文字在 tools/lang/keys/ecessence.json，
 * 研究手册章节 assets/essentialcraft5/guide/essence.json。客户端部分（界面、光源粒子）见 client/EssenceClient。
 */
public final class ECEssence {

    public static final TagKey<Item> ESSENCES = ECTags.modItem("essences");
    public static final TagKey<Item> FOCUSES = ECTags.modItem("focuses");

    public static final DeferredBlock<CrystalControllerBlock> CRYSTAL_CONTROLLER = ECBlocks.register("crystal_controller",
            () -> new CrystalControllerBlock(ECBlocks.machine(MapColor.STONE, 1F, ECBlocks.legacyResistance(1F, 1F, true)).noOcclusion()),
            BlockSpec.of(BlockSpec.obj("crystalcontroller", "block/model/crystalcontroller")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CrystalControllerBlockEntity>> CRYSTAL_CONTROLLER_BE =
            ECBlockEntities.type("crystal_controller", CrystalControllerBlockEntity::new, CRYSTAL_CONTROLLER);

    public static final DeferredHolder<MenuType<?>, MenuType<CrystalControllerMenu>> CRYSTAL_CONTROLLER_MENU =
            ECMenus.register("crystal_controller", CrystalControllerMenu::new);

    public static final DeferredBlock<CrystalExtractorBlock> CRYSTAL_EXTRACTOR = ECBlocks.register("crystal_extractor",
            () -> new CrystalExtractorBlock(ECBlocks.machine(MapColor.STONE, 1F, ECBlocks.legacyResistance(1F, 1F, true)).noOcclusion()),
            BlockSpec.of(BlockSpec.obj("crystalextractor", "block/model/crystalextractor")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CrystalExtractorBlockEntity>> CRYSTAL_EXTRACTOR_BE =
            ECBlockEntities.type("crystal_extractor", CrystalExtractorBlockEntity::new, CRYSTAL_EXTRACTOR);

    public static final DeferredHolder<MenuType<?>, MenuType<CrystalExtractorMenu>> CRYSTAL_EXTRACTOR_MENU =
            ECMenus.register("crystal_extractor", CrystalExtractorMenu::new);

    // 没有物品，原作的方块物品也拿不到；渲染形状 INVISIBLE，模型只留破坏粒子，同原作
    public static final DeferredBlock<MagicLightBlock> MAGIC_LIGHT = ECBlocks.register("magic_light",
            () -> new MagicLightBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE)
                    .noCollission()
                    .noOcclusion()
                    .instabreak()
                    .lightLevel(state -> 15)
                    .pushReaction(PushReaction.DESTROY)),
            BlockSpec.of((provider, block) -> provider.simpleBlock(block,
                            provider.models().getBuilder("magic_light").texture("particle", provider.modLoc("block/firstworld/root"))))
                    .loot(ECBlockLoot::none)
                    .blockTags()
                    .item(null));

    public static final DeferredItem<EssenceItem> COMMON_FIRE_ESSENCE = registerEssence(0, IElementalCrystal.Element.FIRE);
    public static final DeferredItem<EssenceItem> COMMON_WATER_ESSENCE = registerEssence(0, IElementalCrystal.Element.WATER);
    public static final DeferredItem<EssenceItem> COMMON_EARTH_ESSENCE = registerEssence(0, IElementalCrystal.Element.EARTH);
    public static final DeferredItem<EssenceItem> COMMON_AIR_ESSENCE = registerEssence(0, IElementalCrystal.Element.AIR);
    public static final DeferredItem<EssenceItem> UNCOMMON_FIRE_ESSENCE = registerEssence(1, IElementalCrystal.Element.FIRE);
    public static final DeferredItem<EssenceItem> UNCOMMON_WATER_ESSENCE = registerEssence(1, IElementalCrystal.Element.WATER);
    public static final DeferredItem<EssenceItem> UNCOMMON_EARTH_ESSENCE = registerEssence(1, IElementalCrystal.Element.EARTH);
    public static final DeferredItem<EssenceItem> UNCOMMON_AIR_ESSENCE = registerEssence(1, IElementalCrystal.Element.AIR);
    public static final DeferredItem<EssenceItem> RARE_FIRE_ESSENCE = registerEssence(2, IElementalCrystal.Element.FIRE);
    public static final DeferredItem<EssenceItem> RARE_WATER_ESSENCE = registerEssence(2, IElementalCrystal.Element.WATER);
    public static final DeferredItem<EssenceItem> RARE_EARTH_ESSENCE = registerEssence(2, IElementalCrystal.Element.EARTH);
    public static final DeferredItem<EssenceItem> RARE_AIR_ESSENCE = registerEssence(2, IElementalCrystal.Element.AIR);
    public static final DeferredItem<EssenceItem> EXCEPTIONAL_FIRE_ESSENCE = registerEssence(3, IElementalCrystal.Element.FIRE);
    public static final DeferredItem<EssenceItem> EXCEPTIONAL_WATER_ESSENCE = registerEssence(3, IElementalCrystal.Element.WATER);
    public static final DeferredItem<EssenceItem> EXCEPTIONAL_EARTH_ESSENCE = registerEssence(3, IElementalCrystal.Element.EARTH);
    public static final DeferredItem<EssenceItem> EXCEPTIONAL_AIR_ESSENCE = registerEssence(3, IElementalCrystal.Element.AIR);

    /** 按原作 meta 排：下标 = 稀有度 × 4 + 元素 */
    private static final List<DeferredItem<EssenceItem>> ESSENCE_TABLE = List.of(
            COMMON_FIRE_ESSENCE, COMMON_WATER_ESSENCE, COMMON_EARTH_ESSENCE, COMMON_AIR_ESSENCE,
            UNCOMMON_FIRE_ESSENCE, UNCOMMON_WATER_ESSENCE, UNCOMMON_EARTH_ESSENCE, UNCOMMON_AIR_ESSENCE,
            RARE_FIRE_ESSENCE, RARE_WATER_ESSENCE, RARE_EARTH_ESSENCE, RARE_AIR_ESSENCE,
            EXCEPTIONAL_FIRE_ESSENCE, EXCEPTIONAL_WATER_ESSENCE, EXCEPTIONAL_EARTH_ESSENCE, EXCEPTIONAL_AIR_ESSENCE);

    public static final DeferredItem<Item> FIRE_ELEMENTAL_FUEL = fuel("fire", "fiery");
    public static final DeferredItem<Item> WATER_ELEMENTAL_FUEL = fuel("water", "watery");
    public static final DeferredItem<Item> EARTH_ELEMENTAL_FUEL = fuel("earth", "earthen");
    public static final DeferredItem<Item> AIR_ELEMENTAL_FUEL = fuel("air", "windy");

    public static final DeferredItem<Item> FIRE_FOCUS = focus("fire");
    public static final DeferredItem<Item> WATER_FOCUS = focus("water");
    public static final DeferredItem<Item> EARTH_FOCUS = focus("earth");
    public static final DeferredItem<Item> AIR_FOCUS = focus("air");

    public static final DeferredItem<MagicalLanternItem> MAGICAL_LANTERN = ECItems.register("magical_lantern",
            () -> new MagicalLanternItem(new Item.Properties().stacksTo(1)),
            ItemSpec.handheld("item/tools/elementalpurifier"));

    private ECEssence() {
    }

    public static void init() {
        ECConfig.machine(CrystalControllerBlockEntity.Config::define);
        ECConfig.machine(CrystalExtractorBlockEntity.Config::define);
    }

    // 稀有度 0 普通 …… 3 卓越
    public static EssenceItem essence(int rarity, IElementalCrystal.Element element) {
        return ESSENCE_TABLE.get(rarity * 4 + element.ordinal()).get();
    }

    public static List<DeferredItem<EssenceItem>> essences() {
        return ESSENCE_TABLE;
    }

    private static DeferredItem<EssenceItem> registerEssence(int rarity, IElementalCrystal.Element element) {
        String name = element.getSerializedName();
        return ECItems.register(EssenceItem.RARITY_NAMES.get(rarity) + "_" + name + "_essence",
                () -> new EssenceItem(new Item.Properties(), element, rarity),
                ItemSpec.generated("item/elemental/essence" + name));
    }

    private static DeferredItem<Item> fuel(String element, String texture) {
        return ECItems.register(element + "_elemental_fuel",
                () -> new Item(new Item.Properties().stacksTo(16).rarity(Rarity.RARE)),
                ItemSpec.generated("item/elemental/efuel_" + texture));
    }

    private static DeferredItem<Item> focus(String element) {
        return ECItems.register(element + "_focus",
                () -> new Item(new Item.Properties().durability(3000)),
                ItemSpec.generated("item/elemental/efocus" + element));
    }
}
