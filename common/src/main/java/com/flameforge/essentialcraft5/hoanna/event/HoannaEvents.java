package com.flameforge.essentialcraft5.hoanna.event;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.hoanna.HoannaHazardsConfig;
import com.flameforge.essentialcraft5.hoanna.HoannaTide;
import com.flameforge.essentialcraft5.network.S2CHoannaEventPacket;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECHoannaStorm;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;

import java.util.function.Predicate;

// 海纳尔里没人就不计时、不掷骰，同原作维度卸载时的实际效果；常规掷骰按 gameTime 而不是 worldTime，关了日夜循环也照常。
// 黎明、黄昏要上一 tick 也有人在才算，没人时错过的不补；睡觉跳天、/time set 都算。
// 日阵每 tick、没人时也查，天黑就结束：只看倒计时的话中途离开、夜里回来会接着烧一整夜，画面上又看不出来。截短不重发状态包。
// 状态包只在开始、结束、指令、登录、换维度、重生时发；原作每人每 220 tick 把整份标签发给所有维度的人。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class HoannaEvents {

    public static final int ROLL_INTERVAL = 20;
    public static final int SAVE_INTERVAL = 20;
    public static final long DAY_TICKS = 24_000L;
    // 原版 12000 是日落，天光从这里开始变暗
    public static final int SUN_ARRAY_DUSK = 12_000;
    // 没有 display 的进度，只能代码授予
    public static final ResourceLocation GUIDE_EVENT = EssentialCraft5.id("guide/hoanna/event");
    public static final String ONGOING_KEY = "message.essentialcraft5.hoanna_event.ongoing";

    private static final HoannaEvent[] ROLLABLE = HoannaEvent.rollable();

    private HoannaEvents() {
    }

    public static HoannaEvent current(ServerLevel level) {
        return ECHoanna.isHoanna(level) ? HoannaEventData.get(level).event() : HoannaEvent.NONE;
    }

    public static boolean isActive(ServerLevel level, HoannaEvent event) {
        return !event.isNone() && current(level) == event;
    }

    // 调用方保证 level 是海纳尔；已经天黑时不开日阵，什么都不改，正在发生的天灾也不停
    public static boolean start(ServerLevel level, HoannaEvent event, int ticks) {
        if (event.isNone()) {
            stop(level);
            return false;
        }
        int duration = ticks > 0 ? ticks : event.duration(level.random);
        if (event == HoannaEvent.SUN_ARRAY) {
            duration = Math.min(duration, daylightLeft(level.getDayTime()));
            if (duration <= 0) {
                return false;
            }
        } else if (event == HoannaEvent.LEY_STORM) {
            duration = Math.min(duration, LeyStorm.ticksToDawn(level.getDayTime()));
        }
        HoannaEventData data = HoannaEventData.get(level);
        if (data.active()) {
            finish(level, data);
        }
        data.begin(event, duration);
        if (event == HoannaEvent.LEY_STORM) {
            data.setStormDawn(LeyStorm.nextDawn(level.getDayTime()));
        }
        for (ServerPlayer player : level.players()) {
            if (!(player instanceof FakePlayer)) {
                player.sendSystemMessage(Component.translatable(event.startKey()).withStyle(ChatFormatting.RED));
                awardGuideStep(player);
                if (event == HoannaEvent.LEY_STORM) {
                    notify(player, ECHoannaStorm.LEY_STORM_START.get());
                }
            }
        }
        S2CHoannaEventPacket.broadcast(level, new S2CHoannaEventPacket(event, duration, duration));
        return true;
    }

    public static int daylightLeft(long dayTime) {
        return SUN_ARRAY_DUSK - (int) Math.floorMod(dayTime, DAY_TICKS);
    }

    // 没有天灾时什么都不做，原作 /hoannaevent stop 在这里空指针
    public static HoannaEvent stop(ServerLevel level) {
        HoannaEventData data = HoannaEventData.get(level);
        if (!data.active()) {
            return HoannaEvent.NONE;
        }
        return finish(level, data);
    }

    private static HoannaEvent finish(ServerLevel level, HoannaEventData data) {
        HoannaEvent ended = data.event();
        data.clear();
        for (ServerPlayer player : level.players()) {
            if (!(player instanceof FakePlayer)) {
                player.sendSystemMessage(Component.translatable(ended.endKey()).withStyle(ChatFormatting.GREEN));
                if (ended == HoannaEvent.LEY_STORM) {
                    notify(player, ECHoannaStorm.LEY_STORM_END.get());
                }
            }
        }
        S2CHoannaEventPacket.broadcast(level, S2CHoannaEventPacket.none());
        return ended;
    }

    private static void notify(ServerPlayer player, SoundEvent sound) {
        player.playNotifySound(sound, SoundSource.AMBIENT, 1F, 1F);
    }

    @SubscribeEvent
    public static void onHoannaLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.side == LogicalSide.SERVER
                && event.level instanceof ServerLevel level && ECHoanna.isHoanna(level)) {
            tick(level, !level.players().isEmpty());
        }
    }

    // 日阵的黄昏检查放在「没人就返回」之前：放在后面的话，玩家夜里进海纳尔时 syncTo 会先发日阵进行中、打手册勾，下一 tick 又马上说结束。
    // 服务端每 tick 先跑完所有世界的 LevelTickEvent 再处理玩家，所以灼烧那边看不到一个该在黄昏结束的日阵。
    public static void tick(ServerLevel level, boolean occupied) {
        HoannaEventData data = HoannaEventData.get(level);
        boolean endedAtDusk = false;
        if (data.event() == HoannaEvent.SUN_ARRAY) {
            int daylight = daylightLeft(level.getDayTime());
            if (daylight <= 0) {
                finish(level, data);
                endedAtDusk = true;
            } else {
                data.limitRemaining(daylight);
            }
        } else if (data.event() == HoannaEvent.LEY_STORM) {
            long dayTime = level.getDayTime();
            long dawn = data.stormDawn();
            if (dawn == HoannaEventData.UNSET_DAY) {
                // 旧存档没记截止的黎明：按现在的下一个黎明补上
                dawn = LeyStorm.nextDawn(dayTime);
                data.setStormDawn(dawn);
            }
            if (dayTime >= dawn) {
                // 到黎明结束；不挡这一刻的掷骰：黎明那一次日阵只有这一刻能掷
                finish(level, data);
            } else {
                data.limitRemaining((int) Math.min(Integer.MAX_VALUE, dawn - dayTime));
            }
        }
        if (!occupied) {
            return;
        }
        long now = level.getGameTime();
        boolean continuous = data.lastSeenTick == now - 1;
        data.lastSeenTick = now;
        long day = Math.floorDiv(level.getDayTime(), DAY_TICKS);
        boolean dawn = false;
        if (day != data.lastDay()) {
            dawn = continuous && data.lastDay() != HoannaEventData.UNSET_DAY;
            data.setLastDay(day);
        }
        long duskIndex = LeyStorm.duskIndex(level.getDayTime());
        boolean dusk = false;
        if (duskIndex != data.lastDusk) {
            dusk = continuous && data.lastDusk != HoannaEventData.UNSET_DAY;
            data.lastDusk = duskIndex;
        }
        if (endedAtDusk) {
            return;   // 同倒计时结束的那一 tick：刚结束就不掷骰
        }

        if (data.active()) {
            if (data.countDown() <= 0) {
                finish(level, data);
            } else if (now % SAVE_INTERVAL == 0) {
                data.setDirty();
            }
            return;
        }

        double multiplier = HoannaHazardsConfig.chanceMultiplier();
        if (multiplier <= 0D) {
            return;
        }
        RandomSource random = level.random;
        if (dusk && duskRoll(level, random)) {
            return;
        }
        Predicate<HoannaEvent> enabled = HoannaHazardsConfig::eventEnabled;
        HoannaEvent rolled = HoannaEvent.NONE;
        if (dawn) {
            rolled = rollDawn(random, multiplier, enabled);
        }
        if (rolled.isNone() && now % ROLL_INTERVAL == 0) {
            rolled = rollRegular(random, multiplier, enabled);
        }
        if (!rolled.isNone()) {
            start(level, rolled, rolled.duration(random));
        }
    }

    // 随机数用量固定：一次 nextInt、一次 nextFloat；日阵在这里永远不成立，原作要求 worldTime % 24000 == 0
    public static HoannaEvent rollRegular(RandomSource random, double multiplier, Predicate<HoannaEvent> enabled) {
        HoannaEvent candidate = ROLLABLE[random.nextInt(ROLLABLE.length)];
        float roll = random.nextFloat();
        if (candidate.dawnOnly() || !enabled.test(candidate)) {
            return HoannaEvent.NONE;
        }
        return roll <= candidate.chance() * multiplier ? candidate : HoannaEvent.NONE;
    }

    public static boolean duskRoll(ServerLevel level, RandomSource random) {
        if (HoannaEventData.get(level).active()) {
            return false;
        }
        HoannaEvent rolled = LeyStorm.rollDusk(random, HoannaHazardsConfig.chanceMultiplier(), HoannaTide.isSpringTide(level),
                HoannaHazardsConfig.eventEnabled(HoannaEvent.LEY_STORM), HoannaHazardsConfig.leyStormChance());
        return !rolled.isNone() && start(level, rolled, rolled.duration(random));
    }

    // 同样先 nextInt(4) 挑中日阵，每日约 1/4 × 0.3 = 7.5%
    public static HoannaEvent rollDawn(RandomSource random, double multiplier, Predicate<HoannaEvent> enabled) {
        HoannaEvent candidate = ROLLABLE[random.nextInt(ROLLABLE.length)];
        float roll = random.nextFloat();
        if (!candidate.dawnOnly() || !enabled.test(candidate)) {
            return HoannaEvent.NONE;
        }
        return roll <= candidate.chance() * multiplier ? candidate : HoannaEvent.NONE;
    }

    @SubscribeEvent
    public static void onHoannaEventLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncTo(player, true);
        }
    }

    @SubscribeEvent
    public static void onHoannaEventRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncTo(player, !event.isEndConquered());
        }
    }

    @SubscribeEvent
    public static void onHoannaEventDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncTo(player, true);
        }
    }

    // 必须在登录、换维度、重生之后调：客户端每 tick 发现不在海纳尔就清零，先发会被清掉
    public static void syncTo(ServerPlayer player, boolean announce) {
        if (player instanceof FakePlayer) {
            return;
        }
        ServerLevel level = player.serverLevel();
        if (!ECHoanna.isHoanna(level)) {
            S2CHoannaEventPacket.send(player, S2CHoannaEventPacket.none());
            return;
        }
        HoannaEventData data = HoannaEventData.get(level);
        if (!data.active()) {
            S2CHoannaEventPacket.send(player, S2CHoannaEventPacket.none());
            return;
        }
        S2CHoannaEventPacket.send(player, new S2CHoannaEventPacket(data.event(), data.remaining(), data.total()));
        awardGuideStep(player);
        if (announce) {
            player.displayClientMessage(Component.translatable(ONGOING_KEY, Component.translatable(data.event().nameKey()))
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    public static void awardGuideStep(ServerPlayer player) {
        Advancement advancement = player.server.getAdvancements().getAdvancement(GUIDE_EVENT);
        if (advancement == null) {
            return;
        }
        AdvancementProgress progress = player.getAdvancements().getOrStartProgress(advancement);
        if (progress.isDone()) {
            return;
        }
        for (String criterion : progress.getRemainingCriteria()) {
            player.getAdvancements().award(advancement, criterion);
        }
    }
}
