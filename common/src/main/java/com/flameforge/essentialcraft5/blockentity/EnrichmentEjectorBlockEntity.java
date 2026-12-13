package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.api.ICapabilityHost;
import com.flameforge.essentialcraft5.api.IMRUHandler;
import com.flameforge.essentialcraft5.enrichment.ControllerMRUView;
import com.flameforge.essentialcraft5.registry.ECEnrichment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

// 平衡值报控制器的真实值，原作恒报 1.0
public class EnrichmentEjectorBlockEntity extends EnrichmentPartBlockEntity implements ICapabilityHost {

    private final IMRUHandler mruView = new ControllerMRUView(link, ControllerMRUView.Mode.OUTPUT);

    public EnrichmentEjectorBlockEntity(BlockPos pos, BlockState state) {
        super(ECEnrichment.EC_EJECTOR_BE.get(), pos, state);
    }

    @Override
    public @Nullable IMRUHandler mruCapability(@Nullable Direction side) {
        return mruView;
    }
}
