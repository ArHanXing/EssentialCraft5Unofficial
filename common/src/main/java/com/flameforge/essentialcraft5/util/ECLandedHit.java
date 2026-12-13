package com.flameforge.essentialcraft5.util;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// 打实 = LivingDamageEvent 没被取消，并且最终伤害 > 0 或者打掉了伤害吸收；判打实的新代码都调这里。
// 黄心整下吃掉的一下事件里是 0，所以在 LivingHurtEvent 最低优先级记下伤害吸收，到 LivingDamageEvent 按同一目标、同一伤害源对象比。
// 不改成 LivingHurtEvent 没取消、伤害 > 0：混合端插件只把伤害改成 0 的那一下也满足它。
// 同一下第一次被问时算出结果按事件对象记住，中途有人改伤害吸收（审判庭壁垒在 HIGH 退回黄心）也不影响后面的监听器。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ECLandedHit {

    public static final int MAX_ENTRIES = 4096;
    private static final float ABSORPTION_EPS = 1.0E-4F;

    // 目标和伤害源都按对象比，不能按内容相等
    private record NoteKey(LivingEntity target, DamageSource source) {
        @Override
        public boolean equals(Object other) {
            return other instanceof NoteKey key && key.target == target && key.source == source;
        }

        @Override
        public int hashCode() {
            return 31 * System.identityHashCode(target) + System.identityHashCode(source);
        }
    }

    private static final Map<NoteKey, Float> NOTES = new ConcurrentHashMap<>();
    private static final Map<LivingDamageEvent, Float> RESOLVED = new ConcurrentHashMap<>();

    private ECLandedHit() {
    }

    // 在 LivingDamageEvent 的监听器里调
    public static boolean landed(LivingDamageEvent event) {
        return !event.isCanceled() && (event.getAmount() > 0F || absorbed(event) > 0F);
    }

    // 不看事件取消没有，要连取消一起判断用 landed
    public static float absorbed(LivingDamageEvent event) {
        Float known = RESOLVED.get(event);
        if (known != null) {
            return known;
        }
        LivingEntity target = event.getEntity();
        float eaten = 0F;
        Float before = NOTES.isEmpty() ? null : NOTES.remove(new NoteKey(target, event.getSource()));
        if (before != null) {
            float diff = before - target.getAbsorptionAmount();
            eaten = diff > ABSORPTION_EPS && Float.isFinite(diff) ? diff : 0F;
        }
        if (RESOLVED.size() < MAX_ENTRIES) {
            RESOLVED.put(event, eaten);
        }
        return eaten;
    }

    // 伤害 ≤ 0 不记：原版见到 ≤ 0 不再往下走
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLandedHitHurtNote(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || !(event.getAmount() > 0F)) {
            return;
        }
        NoteKey key = new NoteKey(target, event.getSource());
        float absorption = target.getAbsorptionAmount();
        if (!(absorption > 0F)) {
            if (!NOTES.isEmpty()) {
                NOTES.remove(key);
            }
            return;
        }
        if (NOTES.size() < MAX_ENTRIES || NOTES.containsKey(key)) {
            NOTES.put(key, absorption);
        }
    }

    @SubscribeEvent
    public static void onLandedHitServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            clear();
        }
    }

    @SubscribeEvent
    public static void onLandedHitServerStopped(ServerStoppedEvent event) {
        clear();
    }

    private static void clear() {
        if (!NOTES.isEmpty()) {
            NOTES.clear();
        }
        if (!RESOLVED.isEmpty()) {
            RESOLVED.clear();
        }
    }
}
