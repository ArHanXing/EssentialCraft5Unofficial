package com.flameforge.essentialcraft5.mixin.living;

import java.util.ArrayList;
import java.util.List;

import com.flameforge.essentialcraft5.shim.core.living.DeathDrops;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingDropsEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingExperienceDropEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

@Mixin(LivingEntity.class)
public abstract class LivingLootMixin implements DeathDrops {
    @Shadow protected Player lastHurtByPlayer;
    @Shadow protected int lastHurtByPlayerTime;
    @Unique private List<ItemEntity> ec5$captured;
    @Unique private int ec5$looting;

    @Override
    public boolean ec5$captureDrop(ItemEntity drop) {
        return ec5$captured != null && ec5$captured.add(drop);
    }

    @WrapMethod(method = "dropAllDeathLoot", require = 1)
    private void ec5$deathDrops(DamageSource source, Operation<Void> original) {
        LivingEntity entity = (LivingEntity) (Object) this;
        int looting = source.getEntity() instanceof LivingEntity killer ? EnchantmentHelper.getMobLooting(killer) : 0;
        List<ItemEntity> drops = new ArrayList<>();
        List<ItemEntity> previousDrops = ec5$captured;
        int previousLooting = ec5$looting;
        ec5$captured = drops;
        ec5$looting = looting;
        try {
            original.call(source);
        } finally {
            ec5$captured = previousDrops;
            ec5$looting = previousLooting;
        }
        if (!GAME_BUS.post(new LivingDropsEvent(entity, source, drops, looting, lastHurtByPlayerTime > 0))) {
            drops.forEach(entity.level()::addFreshEntity);
        }
    }

    @ModifyArg(method = "dropAllDeathLoot", index = 1, require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;dropCustomDeathLoot(Lnet/minecraft/world/damagesource/DamageSource;IZ)V"))
    private int ec5$customLooting(int level) {
        return ec5$looting;
    }

    @ModifyExpressionValue(method = "dropExperience", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getExperienceReward()I"))
    private int ec5$experience(int amount) {
        LivingExperienceDropEvent event = new LivingExperienceDropEvent((LivingEntity) (Object) this, lastHurtByPlayer, amount);
        return GAME_BUS.post(event) ? 0 : event.getDroppedExperience();
    }
}
