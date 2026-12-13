package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.enrichment.EnrichmentLink;
import com.flameforge.essentialcraft5.enrichment.EnrichmentPart;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public abstract class EnrichmentPartBlockEntity extends BlockEntity implements EnrichmentPart {

    protected final EnrichmentLink link = new EnrichmentLink(this);

    protected EnrichmentPartBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public EnrichmentLink enrichmentLink() {
        return link;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        link.save(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        link.load(tag);
    }
}
