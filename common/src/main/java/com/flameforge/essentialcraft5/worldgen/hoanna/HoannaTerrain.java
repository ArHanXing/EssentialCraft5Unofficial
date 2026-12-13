package com.flameforge.essentialcraft5.worldgen.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.Registry;
import net.minecraft.data.worldgen.SurfaceRuleData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.SurfaceRules;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

// 原版噪声和具名密度函数都复制到 essentialcraft5:hoanna/ 下再引用：所有维度共用世界种子，直接引用原版 id 地貌会和主世界逐格相同。
// 雕刻器按「世界种子 + 序号」播种、和 id 无关，所以海纳尔群系的 carver 列表前面垫了 3 个 probability 0 的占位，和主世界错开。
// 副本是 runData 用原版 bootstrap 重算、只改 id，升级 Minecraft 后重跑就跟上；hoannaNoiseCopiesMatchVanilla 守着。
// 含水层要开，关了 63 以下的洞穴会被水淹；ore_veins 关，原作没有铜铁大矿脉。
public final class HoannaTerrain {

    public static final String COPY_PREFIX = "hoanna/";
    public static final int SEA_LEVEL = 63;

    private HoannaTerrain() {
    }

    public static ResourceLocation copyId(ResourceLocation vanilla) {
        if (!ResourceLocation.DEFAULT_NAMESPACE.equals(vanilla.getNamespace())) {
            throw new IllegalArgumentException("只复制原版的噪声 / 密度函数：" + vanilla);
        }
        return EssentialCraft5.id(COPY_PREFIX + vanilla.getPath());
    }

    @Nullable
    public static ResourceLocation vanillaId(ResourceLocation copy) {
        if (!EssentialCraft5.MODID.equals(copy.getNamespace()) || !copy.getPath().startsWith(COPY_PREFIX)) {
            return null;
        }
        return ResourceLocation.withDefaultNamespace(copy.getPath().substring(COPY_PREFIX.length()));
    }

    public static <T> ResourceKey<T> copyKey(ResourceKey<T> vanilla) {
        ResourceKey<? extends Registry<T>> registry = ResourceKey.createRegistryKey(vanilla.registry());
        return ResourceKey.create(registry, copyId(vanilla.location()));
    }

    public static NoiseGeneratorSettings settings(NoiseGeneratorSettings base) {
        return new NoiseGeneratorSettings(base.noiseSettings(), Blocks.STONE.defaultBlockState(), Blocks.WATER.defaultBlockState(),
                base.noiseRouter(), surfaceRule(), base.spawnTarget(), SEA_LEVEL,
                true,
                true,
                false,   // 原作没有铜铁大矿脉
                false);
    }

    public static SurfaceRules.RuleSource surfaceRule() {
        List<SurfaceRules.RuleSource> rules = new ArrayList<>(HoannaSurfaceRules.rules());
        rules.add(SurfaceRuleData.overworld());
        return SurfaceRules.sequence(rules.toArray(new SurfaceRules.RuleSource[0]));
    }
}
