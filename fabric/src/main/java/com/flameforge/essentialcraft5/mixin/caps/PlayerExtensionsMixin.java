package com.flameforge.essentialcraft5.mixin.caps;

import com.flameforge.essentialcraft5.shim.common.extensions.IForgePlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Player.class)
abstract class PlayerExtensionsMixin implements IForgePlayer {
}
