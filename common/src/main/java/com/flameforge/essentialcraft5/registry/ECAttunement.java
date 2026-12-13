package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.command.AttunementCommands;
import com.flameforge.essentialcraft5.command.ECCommands;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.attunement.AttunementConfig;
import com.flameforge.essentialcraft5.item.attunement.AttunementFamily;
import com.flameforge.essentialcraft5.item.attunement.GearCombatEvents;
import com.flameforge.essentialcraft5.item.attunement.GearGrowthConfig;
import com.flameforge.essentialcraft5.item.InquisitoriumArmorEvents;
import com.flameforge.essentialcraft5.item.MatrixTraits;
import com.flameforge.essentialcraft5.item.VerdictSeal;
import com.flameforge.essentialcraft5.item.VoidArmorEvents;
import com.flameforge.essentialcraft5.matrix.MatrixResonance;
import com.flameforge.essentialcraft5.network.ECNetwork;
import com.flameforge.essentialcraft5.network.S2CGearFxPacket;
import com.flameforge.essentialcraft5.recipe.AttunementAscensionRecipe;
import com.flameforge.essentialcraft5.recipe.AttunementTransferRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;

// 同调转移只许从低档转到高档，枪这条线和剑不互转。
// 点数怎么来、写盘、预算、每阶通用加成在 AttunementGains、AttunementBudget、AttunementBonuses，各自挂 @EventBusSubscriber
public final class ECAttunement {

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<AttunementAscensionRecipe>> ASCENSION_SERIALIZER =
            ECRecipes.serializer("attunement_ascension", AttunementAscensionRecipe.Serializer::new);
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<AttunementTransferRecipe>> TRANSFER_SERIALIZER =
            ECRecipes.serializer("attunement_transfer", AttunementTransferRecipe.Serializer::new);

    public static final AttunementFamily MHS_ARMOR = AttunementFamily.register("mhs_armor", AttunementFamily.Kind.ARMOR, 2, 1);
    public static final AttunementFamily WIND_ARMOR = AttunementFamily.register("wind_armor", AttunementFamily.Kind.ARMOR, 3, 2);
    public static final AttunementFamily VOID_ARMOR = AttunementFamily.register("void_armor", AttunementFamily.Kind.ARMOR, 4, 3);
    public static final AttunementFamily INQUISITORIUM_ARMOR = AttunementFamily.register("inquisitorium_armor", AttunementFamily.Kind.ARMOR, 4, 3);
    public static final AttunementFamily COMPUTER_ARMOR = AttunementFamily.register("computer_armor", AttunementFamily.Kind.ARMOR, 5, 4);
    public static final AttunementFamily EMBER_SWORD = AttunementFamily.register("ember_sword", AttunementFamily.Kind.WEAPON, 2, 1);
    public static final AttunementFamily VERDICT_BLADE = AttunementFamily.register("verdict_blade", AttunementFamily.Kind.WEAPON, 5, 2);
    // 枪这条线只在同家族之间转移
    public static final AttunementFamily MRU_GUN = AttunementFamily.register("mru_gun", AttunementFamily.Kind.WEAPON, 4, 1, AttunementFamily.Line.GUN);

    private ECAttunement() {
    }

    // 必须在 ECConfig.register 之前调
    public static void init() {
        ECConfig.general(AttunementConfig::define);
        ECConfig.general(GearGrowthConfig::define);
        ECCommands.addSubcommand(AttunementCommands::build);
        ECGearSounds.init();
        ECNetwork.registerS2C(S2CGearFxPacket.class, S2CGearFxPacket::encode, S2CGearFxPacket::decode, S2CGearFxPacket::handleClient);
        GearCombatEvents.registerWeaponSources();
        VerdictSeal.registerGearSources();
        MatrixResonance.registerGearSources();
        MatrixTraits.registerGearSources();
        InquisitoriumArmorEvents.registerGearSources();
        VoidArmorEvents.registerGearSources();
        com.flameforge.essentialcraft5.item.attunement.ArmorGrowth.register();
        com.flameforge.essentialcraft5.item.attunement.ArmorAwakenings.registerGearSources();
    }
}
