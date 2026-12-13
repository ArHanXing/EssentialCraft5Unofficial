package com.flameforge.essentialcraft5.mixin.living;

import java.util.ArrayList;
import java.util.List;

import com.flameforge.essentialcraft5.shim.core.living.DeathDrops;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingDropsEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingExperienceDropEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

@Mixin(LivingEntity.class)
public abstract class LivingLootMixin implements DeathDrops {
    @Shadow protected Player lastHurtByPlayer;
    @Shadow protected int lastHurtByPlayerTime;
    @Unique private List<ItemEntity> ec5$captured;

    @Override
    public boolean ec5$captureDrop(ItemEntity drop) {
        return ec5$captured != null && ec5$captured.add(drop);
    }

    @WrapMethod(method = "dropAllDeathLoot", require = 1)
    private void ec5$deathDrops(ServerLevel level, DamageSource source, Operation<Void> original) {
        LivingEntity entity = (LivingEntity) (Object) this;
        List<ItemEntity> drops = new ArrayList<>();
        List<ItemEntity> previousDrops = ec5$captured;
        ec5$captured = drops;
        try {
            original.call(level, source);
        } finally {
            ec5$captured = previousDrops;
        }
        if (!GAME_BUS.post(new LivingDropsEvent(entity, source, drops, lastHurtByPlayerTime > 0)).isCanceled()) {
            drops.forEach(level::addFreshEntity);
        }
    }

    // Player.die 调过父类后还会按旁观状态单独结算一次。
    @WrapWithCondition(method = "die", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;dropAllDeathLoot(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;)V"))
    private boolean ec5$dropOnce(LivingEntity entity, ServerLevel level, DamageSource source) {
        return !(entity instanceof Player);
    }

    @ModifyExpressionValue(method = "dropExperience", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getExperienceReward(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;)I"))
    private int ec5$experience(int amount) {
        LivingExperienceDropEvent event = new LivingExperienceDropEvent((LivingEntity) (Object) this, lastHurtByPlayer, amount);
        return GAME_BUS.post(event).isCanceled() ? 0 : event.getDroppedExperience();
    }
}
