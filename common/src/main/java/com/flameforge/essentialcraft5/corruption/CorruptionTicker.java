package com.flameforge.essentialcraft5.corruption;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.item.creative.CreativeWardItem;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

// 旁观者和死人不抽取、也不发作：原作不查，旁观的管理员身上有损伤会被抽到效果；创造模式照原作照常。
// 手册「腐化效果」那几步没有物品可拿，进度用 minecraft:impossible 条件，由这里发。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class CorruptionTicker {

    /** 抽到效果时发给本人的话（原作 essentialcraft.txt.corruption，红字）；不说是哪个效果，照原作 */
    public static final String GAINED_KEY = "message." + EssentialCraft5.MODID + ".corruption.gained";
    /** 抽到效果时红字下面那一行灰字：去五芒星看是哪一个（只在「治得了才抽」开着时发，这时一定治得了） */
    public static final String GAINED_HINT_KEY = "message." + EssentialCraft5.MODID + ".corruption.gained_hint";
    public static final String FIRST_DAMAGE_KEY = "message." + EssentialCraft5.MODID + ".corruption.first_damage";
    public static final String PRESENCE_NOTICE_KEY = "message." + EssentialCraft5.MODID + ".corruption.presence_notice";
    public static final int NOTICE_INTERVAL = 6000;

    /** 上次动作栏提醒的游戏时间（按玩家对象记，重生 / 重新登录后从头算；各个世界的聚集体结算时都来记） */
    private static final Map<ServerPlayer, Long> LAST_NOTICE = Collections.synchronizedMap(new WeakHashMap<>());

    public static final ResourceLocation STEP_MATRIX_DAMAGE = EssentialCraft5.id("guide/corruption/matrix_damage");
    public static final ResourceLocation STEP_BODY = EssentialCraft5.id("guide/corruption/body");
    public static final ResourceLocation STEP_MIND = EssentialCraft5.id("guide/corruption/mind");
    // 心智悖论不再是药水效果，原版 effects_changed 认不到，由 CorruptionBehaviors 给上时发
    public static final ResourceLocation STEP_PARADOX = EssentialCraft5.id("guide/corruption/paradox");
    public static final ResourceLocation STEP_MATRIX = EssentialCraft5.id("guide/corruption/matrix");

    private CorruptionTicker() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.side != LogicalSide.SERVER
                || !(event.player instanceof ServerPlayer player) || player instanceof FakePlayer
                || player.tickCount % CorruptionEffects.TICK_INTERVAL != 0) {
            return;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            return;
        }
        // 带着无尽护佑护符（只放创造栏，item/creative/CreativeWardItem）时矩阵损伤保持 0，也就抽不到新效果；已有的效果照常发作
        if (data.getMatrixDamage() != 0 && CreativeWardItem.protects(player)) {
            data.setMatrixDamage(0);
        }
        // 超过上限的（旧存档里攒了几百万的、指令设的）夹回上限
        int cap = CorruptionEffects.maxMatrixDamage();
        if (data.getMatrixDamage() > cap) {
            data.setMatrixDamage(cap);
        }
        updateGuideProgress(player, data);
        if (!player.isAlive() || player.isSpectator()) {
            return;   // 不抽也不发作（runEffects 里另有同样的检查，GameTest 会直接调它）
        }
        if (!CorruptionEffects.effectsEnabled()) {
            return;
        }
        RandomSource random = player.getRandom();
        if (player.tickCount % CorruptionEffects.DRAW_INTERVAL == 0) {
            drawSlot(player, data, random);
        }
        runEffects(player, data, random);
    }

    /** 抽中一个以后要跳过几次抽取：每分钟一次，跳过 {@code draw_cooldown_minutes} − 1 次，下一次能抽中正好在 N 分钟后（0、1 = 不跳） */
    public static int cooldownSlots() {
        return Math.max(0, CorruptionEffects.drawCooldownMinutes() - 1);
    }

    @Nullable
    public static CorruptionEffects.Effect drawSlot(ServerPlayer player, IPlayerData data, RandomSource random) {
        int cooldown = data.getCorruptionCooldown();
        if (cooldown > 0) {
            data.setCorruptionCooldown(cooldown - 1);
            return null;
        }
        CorruptionEffects.Effect effect = draw(player, data, random);
        if (effect != null) {
            data.setCorruptionCooldown(cooldownSlots());
        }
        return effect;
    }

    // 损伤不会自然消退，只在抽中时减少
    @Nullable
    public static CorruptionEffects.Effect draw(ServerPlayer player, IPlayerData data, RandomSource random) {
        int damage = data.getMatrixDamage();
        if (!CorruptionEffects.rollDraw(damage, random)) {
            return null;
        }
        CorruptionEffects.Effect effect = CorruptionEffects.draw(damage, data.getCorruptionEffects(), random,
                candidate -> CorruptionGate.drawable(candidate, data));
        if (effect == null || !data.addCorruptionEffect(effect.id())) {
            return null;
        }
        data.setMatrixDamage(Math.max(0, damage - CorruptionEffects.drawThreshold(effect)));
        player.sendSystemMessage(Component.translatable(GAINED_KEY).withStyle(ChatFormatting.RED));
        if (CorruptionEffects.drawRequiresCureTier()) {
            player.sendSystemMessage(Component.translatable(GAINED_HINT_KEY).withStyle(ChatFormatting.GRAY));
        }
        return effect;
    }

    // 认不出的 id、被配置关掉的、治不了的都跳过但留在列表里，重新打开后恢复
    public static int runEffects(ServerPlayer player, IPlayerData data, RandomSource random) {
        if (!player.isAlive() || player.isSpectator()) {
            return 0;
        }
        int fired = 0;
        // 复制一份：发作的后果（扔东西触发的事件、死亡）理论上可能回头改列表
        for (String id : List.copyOf(data.getCorruptionEffects())) {
            CorruptionEffects.Effect effect = CorruptionEffects.byId(id);
            if (effect == null || !effect.isEnabled() || !CorruptionGate.active(effect, data)) {
                continue;
            }
            if (!player.isAlive()) {
                break;   // 前一个效果把人打死了
            }
            if (CorruptionBehaviors.tick(player, data, effect, random)) {
                fired++;
            }
        }
        return fired;
    }

    // 那句说明讲的是攒多了会凝成腐化效果，总开关关着的世界里不成立，所以关着时不发
    public static boolean updateGuideProgress(ServerPlayer player, IPlayerData data) {
        List<String> effects = data.getCorruptionEffects();
        if (data.getMatrixDamage() <= 0 && effects.isEmpty()) {
            return false;
        }
        boolean noticed = false;
        if (award(player, STEP_MATRIX_DAMAGE) && data.getMatrixDamage() > 0 && CorruptionEffects.effectsEnabled()) {
            player.sendSystemMessage(Component.translatable(FIRST_DAMAGE_KEY).withStyle(ChatFormatting.LIGHT_PURPLE));
            noticed = true;
        }
        boolean body = false;
        boolean mind = false;
        boolean matrix = false;
        for (String id : effects) {
            CorruptionEffects.Effect effect = CorruptionEffects.byId(id);
            if (effect != null) {
                switch (effect.category()) {
                    case BODY -> body = true;
                    case MIND -> mind = true;
                    case MATRIX -> matrix = true;
                }
            }
        }
        if (body) {
            award(player, STEP_BODY);
        }
        if (mind) {
            award(player, STEP_MIND);
        }
        if (matrix) {
            award(player, STEP_MATRIX);
        }
        return noticed;
    }

    // 常驻基地的人不被刷屏；按玩家对象记，重生、重新登录后的第一次照样提醒
    public static boolean noticePresence(ServerPlayer player) {
        long now = player.level().getGameTime();
        Long last = LAST_NOTICE.get(player);
        if (last != null && now >= last && now - last < NOTICE_INTERVAL) {
            return false;
        }
        LAST_NOTICE.put(player, now);
        player.displayClientMessage(Component.translatable(PRESENCE_NOTICE_KEY).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }

    public static boolean award(ServerPlayer player, ResourceLocation id) {
        Advancement advancement = player.server.getAdvancements().getAdvancement(id);
        if (advancement == null) {
            return false;
        }
        AdvancementProgress progress = player.getAdvancements().getOrStartProgress(advancement);
        if (progress.isDone()) {
            return false;
        }
        for (String criterion : progress.getRemainingCriteria()) {
            player.getAdvancements().award(advancement, criterion);
        }
        return true;
    }
}
