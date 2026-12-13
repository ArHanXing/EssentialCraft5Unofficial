package com.flameforge.essentialcraft5.worldgen.hoanna.placement;

import com.flameforge.essentialcraft5.hoanna.Radiation;
import com.flameforge.essentialcraft5.registry.ECHoannaFramework;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

// 按辐射底数放：「最热的区块」在世界里看得见焦痕、辐晶簇，和辐射数值对得上；底数只由区块坐标决定，不看世界。
public final class RadiationHotspot extends PlacementFilter {

    public static final MapCodec<RadiationHotspot> CODEC = Codec.intRange(0, 64).fieldOf("min_base")
            .xmap(RadiationHotspot::new, RadiationHotspot::minBase);

    private final int minBase;

    public RadiationHotspot(int minBase) {
        this.minBase = minBase;
    }

    public int minBase() {
        return minBase;
    }

    public boolean test(int chunkX, int chunkZ) {
        return Radiation.chunkBase(chunkX, chunkZ) >= minBase;
    }

    @Override
    protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos pos) {
        return test(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
    }

    @Override
    public PlacementModifierType<?> type() {
        return ECHoannaFramework.RADIATION_HOTSPOT.get();
    }
}
