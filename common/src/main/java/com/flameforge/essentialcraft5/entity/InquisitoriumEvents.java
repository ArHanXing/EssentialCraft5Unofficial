package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECInquisitorium;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

// 认打实用 LivingDamageEvent（LOWEST、不收已取消、数值 > 0）：领地模组、混合端插件拦下的不发这个事件
// 盾牌整下挡掉、MRU 盔甲挡满的到这里是 0 或者根本不来
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class InquisitoriumEvents {

    private InquisitoriumEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSentinelHitLanded(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() <= 0F) {
            return;
        }
        InquisitoriumSentinelEntity sentinel = sentinelBehind(event.getSource());
        if (sentinel == null || !sentinel.isParticipant(player.getUUID())) {
            return;
        }
        addMatrixDamage(player, ECInquisitorium.Rules.values().matrixDamagePerHit());
    }

    @Nullable
    public static InquisitoriumSentinelEntity sentinelBehind(DamageSource source) {
        Entity attacker = source.getEntity();
        if (attacker instanceof InquisitoriumSentinelEntity sentinel) {
            // 拉回扣血是 mobAttack(哨兵)，直接实体就是它自己；轨道打击不带直接实体
            return source.getDirectEntity() == sentinel ? null : sentinel;
        }
        if (attacker instanceof PlayerCloneEntity clone && clone.boss() instanceof InquisitoriumSentinelEntity sentinel) {
            return sentinel;
        }
        return null;
    }

    public static int addMatrixDamage(ServerPlayer player, int amount) {
        if (amount <= 0 || !player.gameMode.isSurvival() || player.getAbilities().invulnerable || !player.isAlive()) {
            return 0;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        return data == null ? 0 : CorruptionEffects.addMatrixDamage(data, amount);
    }
}
