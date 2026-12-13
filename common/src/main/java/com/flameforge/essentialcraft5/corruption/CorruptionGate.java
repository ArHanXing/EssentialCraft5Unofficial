package com.flameforge.essentialcraft5.corruption;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.blockentity.PlayerPentacleBlockEntity;
import com.flameforge.essentialcraft5.menu.PlayerPentacleMenu;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECPentacle;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.function.IntToLongFunction;

// 开过五芒星才抽：泄漏修好以后基地里很早就有大聚集体，还没搭过五芒星的新手不该背着效果玩。
// 哪一档攒满都付不起治它的成本的效果不抽，免得抽到谁也治不了的东西。
// 档位在界面真的打开以后才记：混合端先调 createMenu 再发插件的打开事件，插件拦下时界面没开、档位却记下了。
// 只记自己能动的五芒星：档位只升不降，被骗去开一座别人的高档五芒星就会提前抽到治不了的效果。
public final class CorruptionGate {

    // 4 档五芒星的治疗能力同 3 档，不跟着 MAX_TIER 变：
    // 跟着变的话，3 档攒满也付不起的效果会因为多了 4 档变成治得了而开始抽。
    public static final int CURE_MAX_TIER = 3;

    /** 哪一档都治不了（柱子容量配得太小）：永远不抽、已有的永远潜伏。写死 4（= {@link #CURE_MAX_TIER} + 1），不随最高档变 */
    public static final int NEVER = CURE_MAX_TIER + 1;

    public static final String UNLOCKED_KEY = "message." + EssentialCraft5.MODID + ".corruption.unlocked.";

    private CorruptionGate() {
    }

    /**
     * 治这个效果至少要几档五芒星：类别要求的档位起，第一个柱子攒满时付得起成本的档位，只算到 {@link #CURE_MAX_TIER}；
     * 都付不起返回 {@link #NEVER}（界面也拿它写「要几档才治得了」）
     */
    public static int cureTier(CorruptionEffects.Effect effect) {
        return cureTier(effect.category().minPentacleTier(), effect.cost(), PlayerPentacleBlockEntity::maxEffectiveESPE);
    }

    public static int cureTier(int minTier, long cost, IntToLongFunction capacity) {
        for (int tier = Math.max(0, minTier); tier <= CURE_MAX_TIER; tier++) {
            if (capacity.applyAsLong(tier) >= cost) {
                return tier;
            }
        }
        return NEVER;
    }

    public static boolean drawable(CorruptionEffects.Effect effect, IPlayerData data) {
        return !CorruptionEffects.drawRequiresCureTier() || data.getPentacleTier() >= 0 && cureTier(effect) < NEVER;
    }

    public static boolean active(CorruptionEffects.Effect effect, IPlayerData data) {
        return drawable(effect, data);
    }

    // 第一次打开时把抽取冷却拉满一次，损伤攒了很多的人不会刚打开就抽中
    public static boolean recordPentacle(ServerPlayer player, int tier) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null || tier < 0) {
            return false;
        }
        int clamped = Math.min(tier, ECPentacle.MAX_TIER);
        int before = data.getPentacleTier();
        if (clamped <= before) {
            return false;
        }
        data.setPentacleTier(clamped);
        if (before < 0 && CorruptionEffects.effectsEnabled() && CorruptionEffects.drawRequiresCureTier()) {
            data.setCorruptionCooldown(Math.max(data.getCorruptionCooldown(), CorruptionTicker.cooldownSlots()));
            player.sendSystemMessage(Component.translatable(unlockedKey()).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        return true;
    }

    public static String unlockedKey() {
        return UNLOCKED_KEY + (CorruptionEffects.matrixEffectsEnabled() ? "first" : "first_no_matrix");
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class PentacleOpenEvents {

        private PentacleOpenEvents() {
        }

        @SubscribeEvent
        public static void onPentacleMenuOpen(PlayerContainerEvent.Open event) {
            if (event.getEntity() instanceof ServerPlayer player && event.getContainer() instanceof PlayerPentacleMenu menu) {
                PlayerPentacleBlockEntity pentacle = menu.pentacle();
                if (pentacle != null && !pentacle.isRemoved()) {
                    pentacle.onMenuOpened(player);
                }
            }
        }
    }
}
