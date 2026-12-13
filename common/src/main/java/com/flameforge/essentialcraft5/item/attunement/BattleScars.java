package com.flameforge.essentialcraft5.item.attunement;

import com.flameforge.essentialcraft5.network.GearFx;
import com.flameforge.essentialcraft5.network.S2CGearFxPacket;
import com.flameforge.essentialcraft5.registry.ECGearSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

public final class BattleScars {

    // 只认记下时的那个物品对象
    private static final class Dealt {
        final ItemStack stack;
        double amount;

        Dealt(ItemStack stack) {
            this.stack = stack;
        }
    }

    private static final Map<Player, Dealt> DEALT = Collections.synchronizedMap(new WeakHashMap<>());

    private BattleScars() {
    }

    public static int level(ItemStack stack) {
        int max = GearGrowthConfig.scarMaxLevel();
        if (max <= 0) {
            return 0;
        }
        return Math.min(max, Attunement.scar(stack) / GearGrowthConfig.scarPointsPerLevel());
    }

    public static void noteDealt(Player player, ItemStack stack, float amount) {
        if (!(amount > 0F) || !Float.isFinite(amount) || stack.isEmpty()) {
            return;
        }
        Dealt dealt = DEALT.get(player);
        if (dealt == null || dealt.stack != stack) {
            dealt = new Dealt(stack);
            DEALT.put(player, dealt);
        }
        dealt.amount += amount;
    }

    static void flushDealt(Player player, ItemStack current) {
        Dealt dealt = DEALT.get(player);
        if (dealt == null) {
            return;
        }
        if (dealt.stack != current || current.isEmpty()) {
            DEALT.remove(player);
            return;
        }
        long whole = (long) dealt.amount;
        if (whole > 0L) {
            Attunement.addDealt(current, whole);
            dealt.amount -= whole;
        }
    }

    public static double pendingDealt(Player player) {
        Dealt dealt = DEALT.get(player);
        return dealt != null && dealt.stack == player.getMainHandItem() ? dealt.amount : 0D;
    }

    public static void forget(Player player) {
        DEALT.remove(player);
    }

    static void onLevelUp(ServerPlayer player, ItemStack stack, int level) {
        player.displayClientMessage(Component.translatable("message.essentialcraft5.gear.scar_up",
                stack.getHoverName(), AttunementLook.scarMark(level)).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        S2CGearFxPacket.sendAround(player.serverLevel(), GearFx.SCAR_UP, player, player.position().add(0D, 1D, 0D), level);
        ECGearSounds.play(player.level(), player.position(), ECGearSounds.SCAR_UP, SoundSource.PLAYERS, 0.8F, 1F);
    }
}
