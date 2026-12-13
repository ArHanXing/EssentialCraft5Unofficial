package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.block.MagmaticFurnaceBlock;
import com.flameforge.essentialcraft5.block.MagmaticSmelteryBlock;
import com.flameforge.essentialcraft5.blockentity.MagmaticFurnaceBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MagmaticSmelteryBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.MagmaticAlloyItem;
import com.flameforge.essentialcraft5.menu.MagmaticFurnaceMenu;
import com.flameforge.essentialcraft5.menu.MagmaticSmelteryMenu;
import com.flameforge.essentialcraft5.recipe.OreSmeltingRecipe;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

// 新旧注册名：magmaticSmeltery → magmatic_smeltery；magicalAlloy → magmatic_alloy（原名和显示名不符）；
// furnaceMagic 的 meta 0 / 4 / 8 / 12 → fortified_ / magic_ / pale_ / void_magmatic_furnace，虚空级要海纳尔遗迹里的虚空板。
// 矿表是 recipe/magmatic/ore_*.json：原作 OreSmeltingRecipe 里写死的表，只留原版和本模组的矿。
public final class ECMagmatic {

    public static final DeferredHolder<RecipeType<?>, RecipeType<OreSmeltingRecipe>> ORE_SMELTING = ECRecipes.type("ore_smelting");
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<OreSmeltingRecipe>> ORE_SMELTING_SERIALIZER =
            ECRecipes.serializer("ore_smelting", OreSmeltingRecipe.Serializer::new);

    /** 原作 magicalAlloy：registerItemSimple(…, 0, false, 64)；贴图两层，第二层按矿石颜色染色 */
    public static final DeferredItem<MagmaticAlloyItem> MAGMATIC_ALLOY = ECItems.register("magmatic_alloy",
            () -> new MagmaticAlloyItem(new Item.Properties()),
            ItemSpec.of((provider, item) -> provider.generated(item, "item/modular/alloy_layer_0")
                    .texture("layer1", provider.tex("item/modular/alloy_layer_1"))));

    /**
     * 原作 magmaticSmeltery：registerBlockSimple(…, 1, 1, 0)（先抗爆后硬度，不透光度 0 → 透天空光），Material.ROCK + MapColor.PURPLE，
     * OBJ 模型 → 硬度 1、抗爆 1.0
     */
    public static final DeferredBlock<MagmaticSmelteryBlock> MAGMATIC_SMELTERY = ECBlocks.register("magmatic_smeltery",
            () -> new MagmaticSmelteryBlock(ECBlocks.machine(MapColor.COLOR_PURPLE, 1F, ECBlocks.legacyResistance(1F, 1F, true))
                    .noOcclusion()),
            BlockSpec.of(BlockSpec.obj("magmaticsmeltery", "block/model/magmaticsmeltery")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MagmaticSmelteryBlockEntity>> MAGMATIC_SMELTERY_BE =
            ECBlockEntities.type("magmatic_smeltery", MagmaticSmelteryBlockEntity::new, MAGMATIC_SMELTERY);

    public static final DeferredHolder<MenuType<?>, MenuType<MagmaticSmelteryMenu>> MAGMATIC_SMELTERY_MENU =
            ECMenus.register("magmatic_smeltery", MagmaticSmelteryMenu::new);

    /**
     * 原作 furnaceMagic：setHardness(1).setResistance(1).setLightOpacity(15)（先硬度后抗爆 → 抗爆 0.6，实心不透光），
     * Material.ROCK，地图颜色按档位（STONE / PURPLE / LAPIS / BLACK）；外观是原版 orientable 模型（原作 blockstates/furnacemagic.json）
     */
    public static final DeferredBlock<MagmaticFurnaceBlock> FORTIFIED_MAGMATIC_FURNACE = furnace("fortified_magmatic_furnace",
            MagmaticFurnaceBlock.Tier.FORTIFIED);
    public static final DeferredBlock<MagmaticFurnaceBlock> MAGIC_MAGMATIC_FURNACE = furnace("magic_magmatic_furnace",
            MagmaticFurnaceBlock.Tier.MAGIC);
    public static final DeferredBlock<MagmaticFurnaceBlock> PALE_MAGMATIC_FURNACE = furnace("pale_magmatic_furnace",
            MagmaticFurnaceBlock.Tier.PALE);
    // 配方 void_magmatic_furnace.json 早就写好（带两条 neoforge:item_exists），注册以后自动成立。
    // 这个字段必须写在下面的方块实体类型之前：可变参数在类初始化时就取字段的值，写在后面拿到的是 null。
    public static final DeferredBlock<MagmaticFurnaceBlock> VOID_MAGMATIC_FURNACE = furnace("void_magmatic_furnace",
            MagmaticFurnaceBlock.Tier.VOID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MagmaticFurnaceBlockEntity>> MAGMATIC_FURNACE_BE =
            ECBlockEntities.type("magmatic_furnace", MagmaticFurnaceBlockEntity::new,
                    FORTIFIED_MAGMATIC_FURNACE, MAGIC_MAGMATIC_FURNACE, PALE_MAGMATIC_FURNACE, VOID_MAGMATIC_FURNACE);

    public static final DeferredHolder<MenuType<?>, MenuType<MagmaticFurnaceMenu>> MAGMATIC_FURNACE_MENU =
            ECMenus.register("magmatic_furnace", MagmaticFurnaceMenu::new);

    private ECMagmatic() {
    }

    private static DeferredBlock<MagmaticFurnaceBlock> furnace(String name, MagmaticFurnaceBlock.Tier tier) {
        return ECBlocks.register(name,
                () -> new MagmaticFurnaceBlock(ECBlocks.machine(tier.mapColor(), 1F, ECBlocks.legacyResistance(1F, 1F, false)), tier),
                BlockSpec.of((provider, block) -> {
                    // 原版 orientable：炉口朝北，horizontalBlock 按 facing 转（北 0°、东 90°、南 180°、西 270°）
                    ModelFile model = provider.models().orientable(provider.name(block),
                            provider.tex(tier.sideTexture()), provider.tex(tier.frontTexture()), provider.tex(tier.sideTexture()));
                    provider.horizontalBlock(block, model);
                    provider.simpleBlockItem(block, model);
                }));
    }

    public static void init() {
        ECConfig.machine(MagmaticSmelteryBlockEntity.Config::define);
        ECConfig.machine(MagmaticFurnaceBlockEntity.Config::define);
    }
}
