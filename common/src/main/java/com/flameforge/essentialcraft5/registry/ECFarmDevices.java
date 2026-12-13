package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.FarmDeviceBlock;
import com.flameforge.essentialcraft5.blockentity.BreederBlockEntity;
import com.flameforge.essentialcraft5.blockentity.ItemShufflerBlockEntity;
import com.flameforge.essentialcraft5.blockentity.ShearingStationBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

// 原作 device 带 9 个 meta，这里只移植 1 → item_shuffler、3 → breeder、5 → shearing_station；meta 0 补种器不做，机器不放方块。
// 原作硬度 1、抗爆 1，先硬度后抗爆，整块不透明
public final class ECFarmDevices {

    public static final TagKey<EntityType<?>> SHEARING_STATION_BLACKLIST =
            TagKey.create(Registries.ENTITY_TYPE, EssentialCraft5.id("shearing_station_blacklist"));

    public static final DeferredBlock<FarmDeviceBlock<ItemShufflerBlockEntity>> ITEM_SHUFFLER = ECBlocks.register("item_shuffler",
            () -> new FarmDeviceBlock<>(ECBlocks.machine(MapColor.STONE, 1F, ECBlocks.legacyResistance(1F, 1F, false)),
                    () -> ECFarmDevices.ITEM_SHUFFLER_BE.get()),
            BlockSpec.of(BlockSpec.cubeAll("block/itemshuffler")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ItemShufflerBlockEntity>> ITEM_SHUFFLER_BE =
            ECBlockEntities.type("item_shuffler", ItemShufflerBlockEntity::new, ITEM_SHUFFLER);

    public static final DeferredBlock<FarmDeviceBlock<BreederBlockEntity>> BREEDER = ECBlocks.register("breeder",
            () -> new FarmDeviceBlock<>(ECBlocks.machine(MapColor.STONE, 1F, ECBlocks.legacyResistance(1F, 1F, false)),
                    () -> ECFarmDevices.BREEDER_BE.get()),
            BlockSpec.of(BlockSpec.cubeAll("block/breeder")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BreederBlockEntity>> BREEDER_BE =
            ECBlockEntities.type("breeder", BreederBlockEntity::new, BREEDER);

    public static final DeferredBlock<FarmDeviceBlock<ShearingStationBlockEntity>> SHEARING_STATION = ECBlocks.register("shearing_station",
            () -> new FarmDeviceBlock<>(ECBlocks.machine(MapColor.STONE, 1F, ECBlocks.legacyResistance(1F, 1F, false)),
                    () -> ECFarmDevices.SHEARING_STATION_BE.get()),
            BlockSpec.of(BlockSpec.cubeAll("block/shearingstation")));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ShearingStationBlockEntity>> SHEARING_STATION_BE =
            ECBlockEntities.type("shearing_station", ShearingStationBlockEntity::new, SHEARING_STATION);

    private ECFarmDevices() {
    }

    public static void init() {
        ECConfig.machine(ItemShufflerBlockEntity.Config::define);
        ECConfig.machine(BreederBlockEntity.Config::define);
        ECConfig.machine(ShearingStationBlockEntity.Config::define);
    }
}
