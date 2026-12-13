package com.flameforge.essentialcraft5.player;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.item.attunement.AttunementConfig;
import com.flameforge.essentialcraft5.item.attunement.AttunementGains;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// 预算只限速、不限来源，来源由 AttunementGains 的防挂机规则管。默认每小时 360，上限 720，约两小时存满。
// 自然增长用安静写法，只在跨过整 10 点时才标记同步，客户端提示框最多差 10 点。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class AttunementBudget {

    public static final int ACCRUE_INTERVAL = 20;

    private AttunementBudget() {
    }

    @SubscribeEvent
    public static void onAttunementBudgetTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !event.side.isServer()) {
            return;
        }
        Player player = event.player;
        if (!ECProtection.isRealPlayer(player)) {
            return;
        }
        int age = player.tickCount;
        if (age % ACCRUE_INTERVAL == 0) {
            accrue(player, ACCRUE_INTERVAL);
        }
        if (age % AttunementGains.FLUSH_INTERVAL == 0) {
            AttunementGains.flush(player);
        }
    }

    public static void accrue(Player player, int ticks) {
        if (!AttunementConfig.enabled()) {
            return;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            return;
        }
        float gain = AttunementConfig.budgetPerHour() * ticks / 72_000F;
        float cap = AttunementConfig.budgetCap();
        for (IPlayerData.BudgetKind kind : IPlayerData.BudgetKind.values()) {
            float current = data.getAttunementBudget(kind);
            if (current >= cap) {
                continue;
            }
            data.setAttunementBudget(kind, Math.min(cap, current + gain), false);
        }
    }

    public static float get(Player player, IPlayerData.BudgetKind kind) {
        IPlayerData data = PlayerDataEvents.get(player);
        return data == null ? 0F : data.getAttunementBudget(kind);
    }

    public static void set(Player player, IPlayerData.BudgetKind kind, float value) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data != null) {
            float clamped = Math.max(0F, Math.min(AttunementConfig.budgetCap(), Float.isFinite(value) ? value : 0F));
            data.setAttunementBudget(kind, clamped, true);
        }
    }

    public enum Line {
        FULL,
        STATIC,
        FILLING
    }

    // 只看数，两端都能调；没到上限、每小时又不涨时是「不再增长」，不能写成存满
    public static Line line(float current, int cap, int perHour) {
        if (current >= cap) {
            return Line.FULL;
        }
        return perHour <= 0 ? Line.STATIC : Line.FILLING;
    }

    public static long secondsToFull(float current) {
        int perHour = AttunementConfig.budgetPerHour();
        if (perHour <= 0) {
            return -1L;
        }
        float missing = Math.max(0F, AttunementConfig.budgetCap() - current);
        return (long) Math.ceil(missing * 3600D / perHour);
    }
}
