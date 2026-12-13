package com.flameforge.essentialcraft5.enrichment;

import net.minecraft.world.level.block.state.BlockState;

// 方块类实现这个接口，不需要方块实体、不需要 tick：原作的方块实体每 tick 去设聚集体的 flag，这里改由控制器统一做。
// 方块本身要在 essentialcraft5:mrucuec_casing 标签里，否则外壳判不成形。
// 放进外壳以后最多等一次外壳重扫（最快 20 tick）才生效；拆掉后外壳重扫就停，已续的最多再管 40 tick
public interface EnrichmentStabilizer {

    default boolean stabilizes(BlockState state) {
        return true;
    }
}
