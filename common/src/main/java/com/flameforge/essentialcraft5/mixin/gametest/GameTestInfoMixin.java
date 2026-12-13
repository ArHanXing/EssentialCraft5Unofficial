package com.flameforge.essentialcraft5.mixin.gametest;

import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.StructureUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.20.5 起每个测试场地四周和头顶都围一圈屏障，测试里看天、找露天落点、在场地外摆东西的都会被挡住。
 * 本模组的测试按没有屏障的场地写的，这里不围
 */
@Mixin(GameTestInfo.class)
public abstract class GameTestInfoMixin {

    @Redirect(method = "prepareTestStructure", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/gametest/framework/StructureUtils;encaseStructure(Lnet/minecraft/world/phys/AABB;Lnet/minecraft/server/level/ServerLevel;Z)V"))
    private void ec5$noBarriers(AABB bounds, ServerLevel level, boolean closed) {
    }
}
