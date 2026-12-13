package com.flameforge.essentialcraft5.item.module;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.item.ComputerArmorEvents;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECEffects;
import com.flameforge.essentialcraft5.registry.ECSurvivalModules;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

// Applicable 用 LOW，结果还是 DEFAULT 才管，别的模组判了免疫、强制生效的不动；跳过 unfilterable 标签（辐射、MRU 腐化这些），免得拦下记成矩阵损伤又带来它们、绕成圈。
// 套装本来就挡住的（中毒、瞬间伤害、凋零、饥饿）不拦，拦了只是白花 MRU、白攒矩阵损伤；先看矩阵记不记得下、再看 MRU 付不付得起，都过了才扣，有害效果只能整个拦或不拦。
// 同一个效果反复来（凋灵玫瑰每刻一次、药水云每秒一次）按次收的话，站在凋灵玫瑰上 10 秒就是 10 万 MRU；
// 所以拦下以后记一段已拦下的时间，期间再来免费，更晚结束的只补记多出来的秒数；记录只在内存里，下线、重生就没了。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class MatrixFilterEvents {

    // 只往末尾加
    public enum Result {
        FILTERED,
        EXTENDED,
        COVERED,
        NOT_HARMFUL,
        UNFILTERABLE,
        NOT_ACTIVE,
        INFINITE,
        NO_ROOM,
        NO_POWER,
        SUIT_NEGATED,
        ALREADY;

        public boolean blocks() {
            return this == FILTERED || this == EXTENDED || this == COVERED;
        }
    }

    private record Cover(int amplifier, long start, long end, int seconds) {
    }

    // 外层带同步：几个维度可能同时给各自的玩家加效果；里层只有处理这名玩家的线程碰
    private static final Map<Player, Map<MobEffect, Cover>> COVERS = Collections.synchronizedMap(new WeakHashMap<>());

    private MatrixFilterEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onMatrixFilterApplicable(MobEffectEvent.Applicable event) {
        if (event.getResult() != Event.Result.DEFAULT || !(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        if (filter(player, event.getEffectInstance()).blocks()) {
            event.setResult(Event.Result.DENY);
        }
    }

    public static Result filter(ServerPlayer player, MobEffectInstance instance) {
        MobEffect effect = instance.getEffect();
        if (effect.getCategory() != MobEffectCategory.HARMFUL) {
            return Result.NOT_HARMFUL;
        }
        if (isUnfilterable(effect)) {
            return Result.UNFILTERABLE;
        }
        if (!ModuleCache.active(player, ECSurvivalModules.MATRIX_FILTER)) {
            return Result.NOT_ACTIVE;
        }
        if (suitNegates(player, effect)) {
            return Result.SUIT_NEGATED;
        }
        if (instance.isInfiniteDuration()) {
            return Result.INFINITE;
        }
        int amplifier = Math.max(0, instance.getAmplifier());
        MobEffectInstance existing = player.getEffect(effect);
        if (existing != null && existing.getAmplifier() >= amplifier
                && (existing.isInfiniteDuration() || existing.getDuration() >= instance.getDuration())) {
            return Result.ALREADY;
        }
        SurvivalModuleConfig.Filter cfg = SurvivalModuleConfig.filter();
        long now = player.level().getGameTime();
        int ticks = effect.isInstantenous() ? 20 : Math.max(1, instance.getDuration());
        long end = now + ticks;
        Map<MobEffect, Cover> covers = COVERS.computeIfAbsent(player, p -> new HashMap<>());
        Cover cover = covers.get(effect);
        if (cover != null && cover.end() <= now) {
            covers.remove(effect);
            cover = null;
        }
        if (cover == null && existing != null && existing.getAmplifier() >= amplifier) {
            // 身上那段（不弱、但比新来的短）当成已经付过钱：下面按「更晚结束」只补记多出来的秒数，不收 MRU
            cover = new Cover(amplifier, now, now + existing.getDuration(), seconds(existing.getDuration()));
        }
        long matrix;
        int mru;
        Cover next;
        Result result;
        if (cover != null && amplifier <= cover.amplifier()) {
            if (end <= cover.end()) {
                return Result.COVERED;
            }
            int seconds = seconds(end - cover.start());
            matrix = (long) (seconds - cover.seconds()) * (cover.amplifier() + 1) * cfg.matrixPerEffectSecond();
            mru = 0;
            next = new Cover(cover.amplifier(), cover.start(), end, seconds);
            result = Result.EXTENDED;
        } else {
            int seconds = seconds(ticks);
            matrix = (long) seconds * (amplifier + 1) * cfg.matrixPerEffectSecond();
            mru = cfg.mruPerEffect();
            next = new Cover(amplifier, now, end, seconds);
            result = Result.FILTERED;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null || matrix > CorruptionEffects.matrixRoom(data)) {
            return Result.NO_ROOM;
        }
        if (mru > 0) {
            ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
            if (!MRUDrain.canAfford(player, chest, mru) || !MRUDrain.playerUseMRU(player, chest, mru)) {
                return Result.NO_POWER;
            }
        }
        CorruptionEffects.addMatrixDamage(data, matrix);
        covers.put(effect, next);
        return result;
    }

    // 中毒、瞬间伤害只打 magic、凋零只打 wither，胸甲整下免疫；饥饿只加消耗，头盔每秒补满饱食度。
    // 按现在穿着的判，不看 require_full_set。
    public static boolean suitNegates(Player player, MobEffect effect) {
        if (effect == MobEffects.POISON || effect == MobEffects.HARM) {
            return ComputerArmorEvents.isImmune(player, player.damageSources().magic());
        }
        if (effect == MobEffects.WITHER) {
            return ComputerArmorEvents.isImmune(player, player.damageSources().wither());
        }
        return effect == MobEffects.HUNGER && ComputerArmorEvents.wears(player, ArmorItem.Type.HELMET);
    }

    private static int seconds(long ticks) {
        return (int) Math.min(Integer.MAX_VALUE, (ticks + 19L) / 20L);
    }

    public static boolean isUnfilterable(MobEffect effect) {
        var tags = ForgeRegistries.MOB_EFFECTS.tags();
        return tags != null && tags.getTag(ECEffects.UNFILTERABLE).contains(effect);
    }

    @SubscribeEvent
    public static void onMatrixFilterServerStopped(ServerStoppedEvent event) {
        COVERS.clear();
    }

    public static void forgetForTest(Player player) {
        COVERS.remove(player);
    }
}
