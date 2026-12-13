package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.item.MobMaterialItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.registries.RegistryObject;

// 几路怪物都要掉、手册和升阶配方都要引用，所以单独放一个注册类，不归哪一只怪
// 异变残质、异变之心现在是换色的占位图，正式贴图另画后同名覆盖
public final class ECMobDrops {

    public static final RegistryObject<MobMaterialItem> ANCIENT_CORE = ECItems.register("ancient_core",
            () -> new MobMaterialItem(new Item.Properties().rarity(Rarity.UNCOMMON), "ancient_core"), ItemSpec.generated("item/ancient_core"));

    public static final RegistryObject<MobMaterialItem> MATRIX_CRYSTAL = ECItems.register("matrix_crystal",
            () -> new MobMaterialItem(new Item.Properties().rarity(Rarity.RARE), "matrix_crystal") {
                @Override
                protected String descriptionKey() {
                    return matrixCrystalTooltipKey();
                }
            }, ItemSpec.generated("item/matrix_crystal"));

    public static final RegistryObject<MobMaterialItem> ABERRANT_RESIDUE = ECItems.register("aberrant_residue",
            () -> new MobMaterialItem(new Item.Properties().rarity(Rarity.UNCOMMON), "aberrant_residue"), ItemSpec.generated("item/aberrant_residue"));

    public static final RegistryObject<MobMaterialItem> ABERRANT_HEART = ECItems.register("aberrant_heart",
            () -> new MobMaterialItem(new Item.Properties().rarity(Rarity.RARE), "aberrant_heart"), ItemSpec.generated("item/aberrant_heart"));

    private ECMobDrops() {
    }

    public static String matrixCrystalTooltipKey() {
        String key = MobMaterialItem.tooltipKey("matrix_crystal");
        return ECMatrixShade.Config.values().summon().crystalStep() > 0 ? key : key + "_no_bonus";
    }

    public static void init() {
    }
}
