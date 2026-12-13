package com.flameforge.essentialcraft5.worldgen.hoanna;

import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECHoannaNature;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SurfaceRules;

import java.util.List;

// 拼在原版主世界规则前面，第一个命中的生效；改了要重跑 runData，hoannaSurfaceRulesWrapped 对生成物。前提是 default_block 为石头。
// 每条都包 abovePreliminarySurface：不包的话 stone_depth floor 会把地下洞穴的地面也铺成恐惧泥土 / 沙子。
// DEEP_UNDER_FLOOR 只多 0~6 格：1.12 原作沙漠沙子下面的砂岩只有 0~3 格加高出海平面的格数，用不着原版沙漠那 30 格。
// 必须返回 List（可以为空）：sequence 零参数会抛「Need at least 1 rule」。方块按 get() 取，只在 runData 和测试时调。
public final class HoannaSurfaceRules {

    private HoannaSurfaceRules() {
    }

    public static List<SurfaceRules.RuleSource> rules() {
        SurfaceRules.RuleSource dreadDirt = state(ECHoannaNature.DREAD_DIRT.get().defaultBlockState());
        SurfaceRules.RuleSource sand = state(Blocks.SAND.defaultBlockState());
        SurfaceRules.RuleSource sandstone = state(Blocks.SANDSTONE.defaultBlockState());
        SurfaceRules.RuleSource gravel = state(Blocks.GRAVEL.defaultBlockState());
        SurfaceRules.RuleSource stone = state(Blocks.STONE.defaultBlockState());
        return List.of(
                surface(SurfaceRules.ifTrue(SurfaceRules.isBiome(ECHoanna.DREADLANDS),
                        SurfaceRules.ifTrue(SurfaceRules.UNDER_FLOOR, dreadDirt))),
                surface(SurfaceRules.ifTrue(SurfaceRules.isBiome(ECHoanna.HOANNA_DESERT), SurfaceRules.sequence(
                        SurfaceRules.ifTrue(SurfaceRules.UNDER_FLOOR, SurfaceRules.sequence(SurfaceRules.ifTrue(SurfaceRules.ON_CEILING, sandstone), sand)),
                        SurfaceRules.ifTrue(SurfaceRules.DEEP_UNDER_FLOOR, sandstone)))),
                surface(SurfaceRules.ifTrue(SurfaceRules.isBiome(ECHoanna.HOANNA_SEA),
                        SurfaceRules.ifTrue(SurfaceRules.ON_FLOOR,
                                // waterBlockCheck(−1, 0) = 「这一格不在水面以下」（原版陆地地表的条件）；取反 = 水下的地表
                                SurfaceRules.ifTrue(SurfaceRules.not(SurfaceRules.waterBlockCheck(-1, 0)),
                                        SurfaceRules.sequence(SurfaceRules.ifTrue(SurfaceRules.ON_CEILING, stone), gravel))))));
    }

    private static SurfaceRules.RuleSource surface(SurfaceRules.RuleSource rule) {
        return SurfaceRules.ifTrue(SurfaceRules.abovePreliminarySurface(), rule);
    }

    private static SurfaceRules.RuleSource state(BlockState state) {
        return SurfaceRules.state(state);
    }
}
