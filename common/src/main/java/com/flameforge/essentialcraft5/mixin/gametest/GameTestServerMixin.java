package com.flameforge.essentialcraft5.mixin.gametest;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.WorldLoader;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 原版 GameTest 服建世界时给的维度表是空的，数据包里定义的维度（海纳尔）不会建出来；
 * 专用服的做法是拿数据包的维度表，这里照着补上，海纳尔相关的测试才有真世界可用
 */
@Mixin(GameTestServer.class)
public abstract class GameTestServerMixin {

    @Redirect(method = "lambda$create$1", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/WorldDimensions;bake(Lnet/minecraft/core/Registry;)Lnet/minecraft/world/level/levelgen/WorldDimensions$Complete;"))
    private static WorldDimensions.Complete ec5$withDatapackDimensions(WorldDimensions dimensions, Registry<LevelStem> empty,
                                                                       LevelSettings settings, WorldLoader.DataLoadContext context) {
        return dimensions.bake(context.datapackDimensions().registryOrThrow(Registries.LEVEL_STEM));
    }
}
