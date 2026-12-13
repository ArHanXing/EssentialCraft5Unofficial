package com.flameforge.essentialcraft5.enrichment;

// 稳定器不是部件（不用方块实体、不用认领），方块类实现 EnrichmentStabilizer 即可
public interface EnrichmentPart {

    EnrichmentLink enrichmentLink();

    default boolean countsAsHoldingChamber() {
        return false;
    }
}
