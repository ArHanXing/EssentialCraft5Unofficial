package com.flameforge.essentialcraft5.mixin.damage;

import com.flameforge.essentialcraft5.event.ECZombieSummonAidEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Zombie.class)
public abstract class ZombieSummonAidMixin {
    // 增援判定的第一项是「困难难度」；取消时让它读到和平，整段跳过，hurt 照旧返回真
    @ModifyExpressionValue(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getDifficulty()Lnet/minecraft/world/Difficulty;"))
    private Difficulty ec5$summonAid(Difficulty difficulty) {
        if (NeoForge.EVENT_BUS.post(new ECZombieSummonAidEvent((Zombie) (Object) this)).isCanceled()) {
            return Difficulty.PEACEFUL;
        }
        return difficulty;
    }
}
