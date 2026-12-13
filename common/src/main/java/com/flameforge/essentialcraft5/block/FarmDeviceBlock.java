package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.FarmDeviceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.function.Supplier;

// 原作 canProvidePower 恒为 true，只让红石线连过来、并不输出信号，不移植
public class FarmDeviceBlock<E extends FarmDeviceBlockEntity> extends PulseMachineBlock<E> {

    private final Supplier<BlockEntityType<E>> type;

    public FarmDeviceBlock(Properties properties, Supplier<BlockEntityType<E>> type) {
        super(properties, false, false);
        this.type = type;
    }

    @Override
    protected BlockEntityType<E> blockEntityType() {
        return type.get();
    }

    @Override
    protected boolean opensMenu() {
        return false;
    }
}
