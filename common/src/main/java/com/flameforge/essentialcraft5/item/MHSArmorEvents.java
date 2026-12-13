package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.armor.MRUShieldAbsorbedEvent;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementConfig;
import com.flameforge.essentialcraft5.registry.ECAttunement;
import com.flameforge.essentialcraft5.registry.ECGear;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

// 四件合计最多挡 45%，永远挡不下整下，所以护盾吃掉的 > 0 就算挡下；事件在护盾扣过电、混合端插件放行以后才发。
// 冷却按服务器刻记在内存里，各世界的 gameTime 不一样；只有 10 秒，不进存档。乘出来不到 1 刻就不给，也不记冷却。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class MHSArmorEvents {

    public static final int AFTERFLOW_AMPLIFIER = 0;

    // 护盾挡下时在世界 tick 里记，几个维度可能同时写，带同步
    private static final Map<Player, Long> AFTERFLOW_AT = Collections.synchronizedMap(new WeakHashMap<>());

    private MHSArmorEvents() {
    }

    @SubscribeEvent
    public static void onMHSShieldAbsorbed(MRUShieldAbsorbedEvent event) {
        tryAfterflow(event.getPlayer(), event.getSource().getEntity(), event.getAbsorbed());
    }

    public static boolean tryAfterflow(Player player, @Nullable Entity attacker, float absorbed) {
        if (player.level().isClientSide || !(absorbed > 0F) || Attunement.fullSetStage(player, ECAttunement.MHS_ARMOR) < MHSArmorItem.AFTERFLOW_STAGE) {
            return false;
        }
        ECGear.MHSConfig.Values values = ECGear.MHSConfig.values();
        int ticks = values.afterflowTicks();
        if (attacker instanceof Player && attacker != player) {
            ticks = (int) Math.round(ticks * AttunementConfig.pvpEffectScale());
        }
        if (ticks <= 0) {
            return false;
        }
        long now = now(player);
        Long last = AFTERFLOW_AT.get(player);
        if (last != null && now - last < values.afterflowCooldown()) {
            return false;
        }
        AFTERFLOW_AT.put(player, now);
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, ticks, AFTERFLOW_AMPLIFIER, false, true, true));
        return true;
    }

    private static long now(Player player) {
        MinecraftServer server = player.level().getServer();
        return server != null ? server.getTickCount() : player.level().getGameTime();
    }

    @SubscribeEvent
    public static void onMHSArmorServerStopped(ServerStoppedEvent event) {
        AFTERFLOW_AT.clear();
    }

    public static void setAfterflowForTest(Player player, @Nullable Integer ticksAgo) {
        if (ticksAgo == null) {
            AFTERFLOW_AT.remove(player);
        } else {
            AFTERFLOW_AT.put(player, now(player) - ticksAgo);
        }
    }
}
