package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.matrix.MatrixSystems;
import com.flameforge.essentialcraft5.player.PlayerSystems;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * 所有 DeferredRegister。具体内容按类型放在 EC* 类里（ECBlocks、ECItems……）。
 * <p>
 * 注册名规则（原作靠 metadata 区分子类型，1.13 起取消了，要拆成独立 id）：
 * 全小写下划线，从原作注册名转换（moonWell → moon_well）；原作是 meta 子类型的，用子类型名
 * （storage:0 → soul_shard，device:4 → creative_mru_storage）。新旧名对照写进各 EC* 类的注释。
 * 一旦发布就不能再改名，改名要用 MissingMappingsEvent 接旧名。
 */
public final class ECRegistries {

    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(EssentialCraft5.MODID);
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(EssentialCraft5.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(BuiltInRegistries.BLOCK_ENTITY_TYPE, EssentialCraft5.MODID);
    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(BuiltInRegistries.MENU, EssentialCraft5.MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, EssentialCraft5.MODID);
    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(BuiltInRegistries.RECIPE_TYPE, EssentialCraft5.MODID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(BuiltInRegistries.RECIPE_SERIALIZER, EssentialCraft5.MODID);
    // mru_presence 仍在 ECMRUCU 里用 RegisterEvent 自己注册
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(BuiltInRegistries.ENTITY_TYPE, EssentialCraft5.MODID);
    // mru_corruption 仍在 ECMRUCU 里用 RegisterEvent 注册
    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
            DeferredRegister.create(BuiltInRegistries.MOB_EFFECT, EssentialCraft5.MODID);
    // sound.mrucu_noise 仍在 ECMRUCU 里用 RegisterEvent 注册
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(BuiltInRegistries.SOUND_EVENT, EssentialCraft5.MODID);
    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(BuiltInRegistries.PARTICLE_TYPE, EssentialCraft5.MODID);
    // elder_mrucu 照旧在 ECMRUCU 里用 RegisterEvent 注册，注册名不变
    public static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(BuiltInRegistries.FEATURE, EssentialCraft5.MODID);
    public static final DeferredRegister<PlacementModifierType<?>> PLACEMENT_MODIFIER_TYPES =
            DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, EssentialCraft5.MODID);
    public static final DeferredRegister<StructurePlacementType<?>> STRUCTURE_PLACEMENT_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, EssentialCraft5.MODID);

    private ECRegistries() {
    }

    public static void register(IEventBus modBus) {
        // 先让各内容类完成静态初始化（把条目登记进上面的 DeferredRegister），再挂到总线上
        ECBlocks.init();
        ECItems.init();
        ECBlockEntities.init();
        ECMenus.init();
        ECCreativeTabs.init();
        ECRecipes.init();
        // Curios 配置要在 ECConfig.register 之前登记；风之 Tier 要在模组构造阶段登记排序
        ECEntities.init();
        ECEffects.init();
        ECSounds.init();
        ECMachineSounds.init();
        ECParticles.init();
        CuriosCompat.init();
        // 登记 general.corruption、general.wind_affinity，也要在 ECConfig.register 之前
        PlayerSystems.init();
        // 同样要在 ECConfig.register 之前
        MatrixSystems.init();
        ECAttunement.init();

        // 各内容模块（顺序 = 创造模式物品栏里的顺序）
        ECMaterials.init();
        ECWorldGen.init();
        ECBootstrap.init();
        // 创造栏里挨着灵魂石、矩阵换能器
        ECMatrix.init();
        ECMRUCU.init();
        ECRadiatingChamber.init();
        ECMagicianTable.init();
        ECGenerators.init();
        ECAlloys.init();
        ECEnrichment.init();
        ECCrystal.init();
        ECEssence.init();
        ECSolar.init();
        ECMithriline.init();
        ECDevices.init();
        // 附魔升级：增幅台（中期）、升华台（后期），创造栏里挨着魔力附魔台
        ECEnchantUpgrade.init();
        ECMagmatic.init();
        ECGear.init();
        ECCharms.init();
        ECStaffs.init();
        ECWind.init();
        ECWindGear.init();
        ECWindMage.init();
        ECCorruption.init();
        ECPentacle.init();
        ECBaubles.init();
        ECFarmDevices.init();
        ECSeparators.init();
        ECCrafter.init();
        ECRedstoneTools.init();
        ECLogistics.init();
        ECStorage.init();
        ECMirror.init();
        ECDigger.init();
        ECTesla.init();
        ECReactor.init();
        ECGuns.init();
        ECWeaponMaker.init();
        ECLeyProjector.init();
        // 排在投影仪后面，创造栏里挨着投影仪
        ECLeyCondenser.init();
        ECScrolls.init();
        ECCultivator.init();
        ECDecomposer.init();
        ECLeyDetector.init();
        ECHomewardCompass.init();
        ECEssentialTools.init();
        ECMatrixTuner.init();
        ECDecorations.init();
        // 海纳尔框架（维度键、天灾同步包）要在它那几个模块之前
        ECHoanna.init();
        ECHoannaNature.init();
        ECHoannaPortal.init();
        ECHoannaSky.init();
        ECHoannaHazards.init();
        ECHoannaStructures.init();
        ECVoid.init();
        ECBuilder.init();
        ECVoidMachines.init();
        ECUltraGenerators.init();
        ECCreative.init();
        ECDemonic.init();
        ECCrystalPillars.init();
        ECDemon.init();
        ECEmberForge.init();
        ECVoidArmor.init();
        ECHologram.init();
        ECComputer.init();
        ECHoloWeapons.init();
        // 排在两件全息武器后面，创造栏里挨着它们
        ECHoloDecoy.init();
        ECForceDome.init();
        ECModules.init();
        ECSurvivalModules.init();
        ECCombatModules.init();
        ECUtilityModules.init();
        // 本模组唯一的联动：MRU → Forge 能量 / 植物魔法魔力
        ECConverters.init();
        ECMobFramework.init();
        ECBossFramework.init();
        ECMobDrops.init();
        ECWildMobs.init();
        ECMRUGolem.init();
        ECNetherEndMobs.init();
        ECMatrixShade.init();
        ECHoannaMaterials.init();
        ECHoannaFramework.init();
        ECHoannaResources.init();
        ECHoannaFeatures.init();
        ECHoannaStorm.init();
        ECHoannaSurvey.init();
        ECHoannaNativesA.init();
        ECHoannaNativesB.init();
        ECHoannaNativesC.init();
        ECShade.init();
        ECCalamityHeart.init();
        ECTownSentry.init();
        ECSealedVault.init();
        ECSunkenDistrict.init();
        ECInquisitoriumOutpost.init();
        ECGuide.init();
        ECVfx.init();

        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITY_TYPES.register(modBus);
        MENU_TYPES.register(modBus);
        CREATIVE_TABS.register(modBus);
        RECIPE_TYPES.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
        ENTITY_TYPES.register(modBus);
        MOB_EFFECTS.register(modBus);
        SOUND_EVENTS.register(modBus);
        PARTICLE_TYPES.register(modBus);
        FEATURES.register(modBus);
        PLACEMENT_MODIFIER_TYPES.register(modBus);
        STRUCTURE_PLACEMENT_TYPES.register(modBus);
        com.flameforge.essentialcraft5.data.ECDataComponents.register(modBus);
        com.flameforge.essentialcraft5.player.PlayerDataEvents.register(modBus);
    }
}
