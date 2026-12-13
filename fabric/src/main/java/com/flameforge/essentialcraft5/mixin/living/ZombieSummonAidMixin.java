package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.event.ForgeEventFactory;
import com.flameforge.essentialcraft5.shim.event.entity.living.ZombieEvent.SummonAidEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

@Mixin(Zombie.class)
public abstract class ZombieSummonAidMixin {
    @ModifyExpressionValue(method = "hurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/monster/Zombie;getTarget()Lnet/minecraft/world/entity/LivingEntity;"))
    private LivingEntity ec5$callForAid(LivingEntity target, @Local(argsOnly = true) DamageSource source,
                                         @Share("forcedAid") LocalRef<SummonAidEvent> forced,
                                         @Cancellable CallbackInfoReturnable<Boolean> callback) {
        Zombie zombie = (Zombie) (Object) this;
        if (target == null && source.getEntity() instanceof LivingEntity attacker) {
            target = attacker;
        }
        SummonAidEvent event = new SummonAidEvent(zombie, zombie.level(), zombie.getBlockX(), zombie.getBlockY(),
                zombie.getBlockZ(), target, zombie.getAttributeValue(Attributes.SPAWN_REINFORCEMENTS_CHANCE));
        GAME_BUS.post(event);
        if (event.getResult() == Event.Result.DENY) {
            callback.setReturnValue(true);
        } else if (event.getResult() == Event.Result.ALLOW) {
            forced.set(event);
            // 没有攻击者也允许叫援军。借本体通过判空，稍后跳过 setTarget。
            return target == null ? zombie : target;
        }
        return target;
    }

    @ModifyExpressionValue(method = "hurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getDifficulty()Lnet/minecraft/world/Difficulty;"))
    private Difficulty ec5$aidDifficulty(Difficulty difficulty, @Share("forcedAid") LocalRef<SummonAidEvent> forced) {
        return forced.get() == null ? difficulty : Difficulty.HARD;
    }

    @WrapOperation(method = "hurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/RandomSource;nextFloat()F"))
    private float ec5$aidRoll(RandomSource random, Operation<Float> original,
                              @Share("forcedAid") LocalRef<SummonAidEvent> forced) {
        // 强制召唤不消耗随机数，概率为 0 时也要通过小于判定。
        return forced.get() == null ? original.call(random) : -1F;
    }

    @ModifyExpressionValue(method = "hurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"))
    private boolean ec5$aidSpawning(boolean allowed, @Share("forcedAid") LocalRef<SummonAidEvent> forced) {
        return allowed || forced.get() != null;
    }

    @WrapOperation(method = "hurt", require = 1, at = @At(value = "NEW",
            target = "(Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/entity/monster/Zombie;"))
    private Zombie ec5$createAid(Level level, Operation<Zombie> original,
                                  @Share("forcedAid") LocalRef<SummonAidEvent> forced) {
        SummonAidEvent event = forced.get();
        return event != null && event.getCustomSummonedAid() != null ? event.getCustomSummonedAid() : original.call(level);
    }

    @WrapWithCondition(method = "hurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/monster/Zombie;setTarget(Lnet/minecraft/world/entity/LivingEntity;)V"))
    private boolean ec5$aidHasTarget(Zombie aid, LivingEntity target, @Share("forcedAid") LocalRef<SummonAidEvent> forced) {
        return forced.get() == null || forced.get().getAttacker() != null;
    }

    @WrapOperation(method = "hurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/monster/Zombie;finalizeSpawn(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;Lnet/minecraft/world/entity/MobSpawnType;Lnet/minecraft/world/entity/SpawnGroupData;Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/entity/SpawnGroupData;"))
    private SpawnGroupData ec5$initAid(Zombie aid, ServerLevelAccessor level, DifficultyInstance difficulty,
                                       MobSpawnType type, SpawnGroupData group, CompoundTag tag,
                                       Operation<SpawnGroupData> original) {
        return ForgeEventFactory.onFinalizeSpawn(aid, level, difficulty, type, group, tag);
    }
}
