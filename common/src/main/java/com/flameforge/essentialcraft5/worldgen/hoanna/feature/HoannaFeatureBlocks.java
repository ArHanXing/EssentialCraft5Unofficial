package com.flameforge.essentialcraft5.worldgen.hoanna.feature;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

// 按注册名取、不 import 注册它们的类，没注册时退回已有方块，地物照样能放；占整格的退回外观相近的原版方块，挂着的小东西退回空气。
// 巢穴核心不在这里，一律走 HoannaNests.placeCore，要写方块实体里的类型。
public final class HoannaFeatureBlocks {

    public static final ResourceLocation LEY_VENT_ID = EssentialCraft5.id("ley_vent");
    public static final ResourceLocation TITANITE_ORE_ID = EssentialCraft5.id("titanite_ore");
    public static final ResourceLocation RADIANT_CLUSTER_ID = EssentialCraft5.id("radiant_cluster");
    public static final ResourceLocation TIDE_BUD_ID = EssentialCraft5.id("tide_bud");
    public static final ResourceLocation UMBRAL_CLUSTER_ID = EssentialCraft5.id("umbral_cluster");
    public static final ResourceLocation FROST_MARROW_ID = EssentialCraft5.id("frost_marrow");
    public static final ResourceLocation ABYSSAL_SALT_CRUST_ID = EssentialCraft5.id("abyssal_salt_crust");
    public static final ResourceLocation RUIN_MILESTONE_ID = EssentialCraft5.id("ruin_milestone");

    public static final List<ResourceLocation> ALL_IDS = List.of(LEY_VENT_ID, TITANITE_ORE_ID, RADIANT_CLUSTER_ID, TIDE_BUD_ID,
            UMBRAL_CLUSTER_ID, FROST_MARROW_ID, ABYSSAL_SALT_CRUST_ID, RUIN_MILESTONE_ID);

    private static final RegistryObject<Block> LEY_VENT = RegistryObject.create(LEY_VENT_ID, ForgeRegistries.BLOCKS);
    private static final RegistryObject<Block> TITANITE_ORE = RegistryObject.create(TITANITE_ORE_ID, ForgeRegistries.BLOCKS);
    private static final RegistryObject<Block> RADIANT_CLUSTER = RegistryObject.create(RADIANT_CLUSTER_ID, ForgeRegistries.BLOCKS);
    private static final RegistryObject<Block> TIDE_BUD = RegistryObject.create(TIDE_BUD_ID, ForgeRegistries.BLOCKS);
    private static final RegistryObject<Block> UMBRAL_CLUSTER = RegistryObject.create(UMBRAL_CLUSTER_ID, ForgeRegistries.BLOCKS);
    private static final RegistryObject<Block> FROST_MARROW = RegistryObject.create(FROST_MARROW_ID, ForgeRegistries.BLOCKS);
    private static final RegistryObject<Block> ABYSSAL_SALT_CRUST = RegistryObject.create(ABYSSAL_SALT_CRUST_ID, ForgeRegistries.BLOCKS);
    private static final RegistryObject<Block> RUIN_MILESTONE = RegistryObject.create(RUIN_MILESTONE_ID, ForgeRegistries.BLOCKS);

    private HoannaFeatureBlocks() {
    }

    public static BlockState leyVent(int charge) {
        return withInt(state(LEY_VENT, Blocks.MAGMA_BLOCK), "charge", charge);
    }

    public static BlockState titaniteOre() {
        return state(TITANITE_ORE, Blocks.SMOOTH_SANDSTONE);
    }

    public static BlockState radiantCluster(Direction facing) {
        return with(state(RADIANT_CLUSTER, Blocks.AIR), BlockStateProperties.FACING, facing);
    }

    public static BlockState umbralCluster(Direction facing, boolean ripe) {
        BlockState state = with(state(UMBRAL_CLUSTER, Blocks.AIR), BlockStateProperties.FACING, facing);
        return withBool(state, "ripe", ripe);
    }

    public static BlockState tideBud(int stage) {
        return withInt(state(TIDE_BUD, Blocks.AIR), "stage", stage);
    }

    public static BlockState frostMarrow() {
        return state(FROST_MARROW, Blocks.BLUE_ICE);
    }

    public static BlockState abyssalSaltCrust() {
        return state(ABYSSAL_SALT_CRUST, Blocks.GRAVEL);
    }

    public static BlockState ruinMilestone() {
        return state(RUIN_MILESTONE, Blocks.CHISELED_STONE_BRICKS);
    }

    public static boolean isRegistered(ResourceLocation id) {
        return ForgeRegistries.BLOCKS.containsKey(id);
    }

    public static BlockState withInt(BlockState state, String name, int value) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty(name);
        if (property instanceof IntegerProperty integer && integer.getPossibleValues().contains(value)) {
            return state.setValue(integer, value);
        }
        return state;
    }

    public static BlockState withBool(BlockState state, String name, boolean value) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty(name);
        if (property instanceof BooleanProperty bool) {
            return state.setValue(bool, value);
        }
        return state;
    }

    public static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, T value) {
        return state.hasProperty(property) && property.getPossibleValues().contains(value) ? state.setValue(property, value) : state;
    }

    private static BlockState state(RegistryObject<Block> block, Block fallback) {
        return (block.isPresent() ? block.get() : fallback).defaultBlockState();
    }
}
