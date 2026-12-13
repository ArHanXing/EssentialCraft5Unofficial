package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.EnchantUpgraderBlockEntity;
import com.flameforge.essentialcraft5.enchant.EnchantUpgrades.Tier;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.function.Supplier;

public class EnchantUpgraderBlock extends MachineBlock<EnchantUpgraderBlockEntity> {

    private final Tier tier;
    private final Supplier<BlockEntityType<EnchantUpgraderBlockEntity>> type;

    public EnchantUpgraderBlock(Properties properties, Tier tier, Supplier<BlockEntityType<EnchantUpgraderBlockEntity>> type) {
        super(properties, true);
        this.tier = tier;
        this.type = type;
    }

    public Tier tier() {
        return tier;
    }

    @Override
    public BlockEntityType<EnchantUpgraderBlockEntity> blockEntityType() {
        return type.get();
    }
}
