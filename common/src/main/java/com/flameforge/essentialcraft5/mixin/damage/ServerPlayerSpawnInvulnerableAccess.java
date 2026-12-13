package com.flameforge.essentialcraft5.mixin.damage;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerPlayer.class)
public interface ServerPlayerSpawnInvulnerableAccess {
    @Accessor("spawnInvulnerableTime")
    int ec5$spawnInvulnerableTime();
}
