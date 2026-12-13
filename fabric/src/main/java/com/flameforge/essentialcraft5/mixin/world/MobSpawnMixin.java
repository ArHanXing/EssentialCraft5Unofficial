package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.common.extensions.IMobExtension;
import com.flameforge.essentialcraft5.shim.common.extensions.MobSpawnAccess;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Mob.class)
abstract class MobSpawnMixin implements IMobExtension, MobSpawnAccess {
    @Unique private boolean essentialcraft5$spawnCancelled;

    @Override
    public boolean ec5$isSpawnCancelled() {
        return essentialcraft5$spawnCancelled;
    }

    @Override
    public void ec5$setSpawnCancelled(boolean cancel) {
        essentialcraft5$spawnCancelled = cancel;
    }
}
