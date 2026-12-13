package com.flameforge.essentialcraft5.item.module.combat;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.gun.GunAttunement;
import com.flameforge.essentialcraft5.gun.RayHitGate;
import com.flameforge.essentialcraft5.item.PerThreadList;
import com.flameforge.essentialcraft5.item.bauble.BaubleEffects;
import com.flameforge.essentialcraft5.item.attunement.GearGrowthConfig;
import com.flameforge.essentialcraft5.item.ember.InlayEvents;
import com.flameforge.essentialcraft5.item.module.ModuleCache;
import com.flameforge.essentialcraft5.registry.ECCombatModules;
import com.flameforge.essentialcraft5.registry.ECGuns;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// 按原版 LivingEntity.hurt 的判断认被受击无敌整下吞掉的一下，本刻末看事件最终没被取消才入账；同一下到了 LivingHurtEvent 说明没被吞掉（混合端门槛是无敌时长的一半、插件能改），撤掉待入账。
// 结算并进 LivingHurtEvent（最高优先级）的输入值，后面的减半、翻倍、护甲照常按并进后的数算，也照常过对方的单次封顶；近战不改 CriticalHitEvent，横扫、暴击判定都照旧。
// 举盾挡得住的攻击不登记结算：纯 Forge 在 LivingHurtEvent 之前扣成 0，混合端却在之后才格挡，补伤会被挡掉还把账清了、盾牌多掉耐久，两种环境结果不同。
// ζ 硬清受击无敌，戴着 ζ 时没有可记的，累加器自然闲着；待入账、待结算各线程用各的，账本是并发表。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class AccumulatorEvents {

    // f_20898_ → lastHurt，查自 createSrgToMcp 的 output.srg
    public static final String LAST_HURT_SRG = "f_20898_";
    // 结算本来就封顶在这一下 × max_ratio，这里只防浮点越加越大
    public static final float MAX_BALANCE = 1_000_000F;
    public static final int MAX_PENDING = 256;
    public static final int PRUNE_INTERVAL = 200;

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final class Entry {
        float amount;
        int lastTick;
    }

    private record PendingAccrual(LivingAttackEvent event, UUID attacker, UUID target, float amount, int tick) {
    }

    private static final class Strike {
        final DamageSource source;
        final LivingEntity target;
        final UUID attacker;
        final float base;
        final double ratio;
        @Nullable
        LivingHurtEvent hurt;
        boolean settled;

        Strike(DamageSource source, LivingEntity target, UUID attacker, float base, double ratio) {
            this.source = source;
            this.target = target;
            this.attacker = attacker;
            this.base = base;
            this.ratio = ratio;
        }
    }

    private static final Map<UUID, LinkedHashMap<UUID, Entry>> ACCOUNTS = new ConcurrentHashMap<>();
    private static final PerThreadList<PendingAccrual> ACCRUALS = new PerThreadList<>();
    private static final PerThreadList<Strike> STRIKES = new PerThreadList<>();
    @Nullable
    private static Field lastHurtField;
    private static boolean lastHurtFailed;
    private static int lastPrune;

    private AccumulatorEvents() {
    }

    public static final class Config {

        public record Values(double maxRatio, int forgetTicks, int maxEntries) {
        }

        public static final Values DEFAULTS = new Values(1.0D, 40, 32);

        @Nullable
        private static ForgeConfigSpec.DoubleValue maxRatio;
        @Nullable
        private static ForgeConfigSpec.IntValue forgetTicks;
        @Nullable
        private static ForgeConfigSpec.IntValue maxEntries;
        @Nullable
        private static volatile Values testOverride;

        private Config() {
        }

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.comment("Accumulator Module: damage swallowed by the target's hurt cooldown is stored and added to your next hit that lands.",
                    "累加器模块：打进对方受击无敌、被整下吞掉的伤害记账，下一下打实时一起结算").push("accumulator");
            maxRatio = builder.comment("At most this many times the landing hit's own damage is added (1.0 = the hit can at most double).",
                            "结算时最多补上这一下伤害的几倍（1.0 = 最多翻一倍）")
                    .defineInRange("max_ratio", DEFAULTS.maxRatio(), 0D, 10D);
            forgetTicks = builder.comment("Stored damage is lost after this many ticks without another swallowed hit on the same target.",
                            "同一个目标这么多刻（tick）没再记账，这笔账作废")
                    .defineInRange("forget_ticks", DEFAULTS.forgetTicks(), 1, 1200);
            maxEntries = builder.comment("How many targets one player can hold stored damage on at once (the oldest is dropped).",
                            "每名玩家最多同时记几个目标的账（满了丢最久没记账的）")
                    .defineInRange("max_entries", DEFAULTS.maxEntries(), 1, 256);
            builder.pop();
        }

        public static Values values() {
            Values override = testOverride;
            if (override != null) {
                return override;
            }
            if (maxRatio == null) {
                return DEFAULTS;
            }
            return new Values(ECConfig.get(maxRatio), ECConfig.get(forgetTicks), ECConfig.get(maxEntries));
        }

        // 同一段同步代码里设、测、置回
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }

    public static float balance(Player attacker, Entity target) {
        return attacker.getServer() == null ? 0F : balance(attacker.getUUID(), target.getUUID(), attacker.getServer().getTickCount());
    }

    private static float balance(UUID attacker, UUID target, int now) {
        LinkedHashMap<UUID, Entry> account = ACCOUNTS.get(attacker);
        Entry entry = account == null ? null : account.get(target);
        if (entry == null) {
            return 0F;
        }
        if (!fresh(entry.lastTick, now, Config.values().forgetTicks())) {
            remove(attacker, target);
            return 0F;
        }
        return entry.amount;
    }

    // 重启后刻数从 0 算，比现在还晚的当过期
    static boolean fresh(int t, int now, int window) {
        int age = now - t;
        return age >= 0 && age <= window;
    }

    public static boolean settleable(DamageSource source, ServerPlayer attacker) {
        if (BaubleEffects.isBaubleDamage() || InlayEvents.isNotWeaponHit()) {
            return false;
        }
        if (source.is(ECGuns.MRU_RAY)) {
            return source.getEntity() == attacker;
        }
        return source.getDirectEntity() == attacker && source.getEntity() == attacker
                && !source.is(DamageTypes.THORNS) && !source.is(DamageTypeTags.IS_PROJECTILE) && !source.is(DamageTypeTags.IS_EXPLOSION)
                && !ECDamageKinds.isMagic(source);
    }

    static double ratio(ServerPlayer attacker, DamageSource source) {
        double ratio = -1D;
        if (ModuleCache.active(attacker, ECCombatModules.ACCUMULATOR)) {
            ratio = Config.values().maxRatio();
        }
        if (GunAttunement.accumulates(attacker, source)) {
            ratio = Math.max(ratio, Math.max(0D, GearGrowthConfig.gunAccumulateRatio()));
        }
        return ratio;
    }

    // 反射读不到时不记账，只少一个功能
    @Nullable
    static Float lastHurt(LivingEntity entity) {
        Field field = lastHurtField();
        if (field == null) {
            return null;
        }
        try {
            return field.getFloat(entity);
        } catch (IllegalAccessException | IllegalArgumentException e) {
            return null;
        }
    }

    @Nullable
    private static Field lastHurtField() {
        if (lastHurtField == null && !lastHurtFailed) {
            try {
                lastHurtField = ObfuscationReflectionHelper.findField(LivingEntity.class, LAST_HURT_SRG);
            } catch (RuntimeException e) {
                lastHurtFailed = true;
                LOGGER.error("[EC5] 累加器模块找不到 LivingEntity.lastHurt（{}），被受击无敌吞掉的伤害不再记账", LAST_HURT_SRG, e);
            }
        }
        return lastHurtField;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAccumulatorAttack(LivingAttackEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) {
            return;
        }
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer attacker) || !ECProtection.isRealPlayer(attacker) || attacker == target) {
            return;
        }
        float amount = event.getAmount();
        if (!(amount > 0F) || !settleable(source, attacker)) {
            return;
        }
        double ratio = ratio(attacker, source);
        if (ratio < 0D) {
            return;
        }
        int now = attacker.server.getTickCount();
        if (target.invulnerableTime > 10 && !source.is(DamageTypeTags.BYPASSES_COOLDOWN)) {
            // 原版 LivingEntity.hurt：受击无敌里这一下不比上一下重就整下吞掉；比上一下重的只打出差额，不记也不结算
            Float last = lastHurt(target);
            List<PendingAccrual> accruals = ACCRUALS.mine();
            if (last != null && amount <= last && !target.isDamageSourceBlocked(source) && accruals.size() < MAX_PENDING) {
                accruals.add(new PendingAccrual(event, attacker.getUUID(), target.getUUID(), amount, now));
            }
            return;
        }
        // 举盾挡得住的不登记：混合端在 LivingHurtEvent 之后才格挡，登记了会把账白白清掉（见类注释「结算」）
        List<Strike> strikes = STRIKES.mine();
        if (strikes.size() < MAX_PENDING && !target.isDamageSourceBlocked(source) && balance(attacker.getUUID(), target.getUUID(), now) > 0F) {
            strikes.add(new Strike(source, target, attacker.getUUID(), amount, ratio));
        }
    }

    // 收已取消的：走到这里就说明这一下没被吞掉，先撤掉它的待入账；已取消的事件只做这一步
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onAccumulatorHurt(LivingHurtEvent event) {
        if (!ACCRUALS.mine().isEmpty()) {
            dropAccrual(event.getSource(), event.getEntity());
        }
        if (event.isCanceled() || STRIKES.mine().isEmpty()) {
            return;
        }
        Strike strike = find(event.getSource(), event.getEntity());
        if (strike == null || strike.hurt != null || !(event.getAmount() > 0F) || strike.target.getServer() == null) {
            return;
        }
        float balance = balance(strike.attacker, strike.target.getUUID(), strike.target.getServer().getTickCount());
        float bonus = (float) Math.min(balance, strike.base * strike.ratio);
        if (!(bonus > 0F)) {
            return;
        }
        event.setAmount(event.getAmount() + bonus);
        strike.hurt = event;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAccumulatorDamage(LivingDamageEvent event) {
        List<Strike> strikes = STRIKES.mine();
        if (strikes.isEmpty()) {
            return;
        }
        for (Strike strike : strikes) {
            if (strike.hurt != null && !strike.settled && strike.source == event.getSource() && strike.target == event.getEntity()) {
                settle(strike);
            }
        }
    }

    @SubscribeEvent
    public static void onAccumulatorServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        flush();
        int now = event.getServer().getTickCount();
        if (!ACCOUNTS.isEmpty() && (now - lastPrune >= PRUNE_INTERVAL || now < lastPrune)) {
            prune(now);
        }
    }

    @SubscribeEvent
    public static void onAccumulatorLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACCOUNTS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onAccumulatorServerStopped(ServerStoppedEvent event) {
        ACCOUNTS.clear();
        ACCRUALS.clear();
        STRIKES.clear();
        lastPrune = 0;
    }

    // 先清账再入账：LivingHurtEvent 最终被取消或改成 0 的也算打到了；走到了 LivingHurtEvent 的待入账已经在那里撤掉
    public static void flush() {
        if (!STRIKES.isEmpty()) {
            for (Strike strike : STRIKES.drain()) {
                if (strike.hurt != null && !strike.settled && RayHitGate.hurtZeroed(strike.hurt)) {
                    settle(strike);
                }
            }
        }
        if (!ACCRUALS.isEmpty()) {
            List<PendingAccrual> batch = ACCRUALS.drain();
            for (PendingAccrual pending : batch) {
                if (!pending.event().isCanceled()) {
                    accrue(pending.attacker(), pending.target(), pending.amount(), pending.tick());
                }
            }
        }
    }

    public static void forgetForTest(Player attacker) {
        ACCOUNTS.remove(attacker.getUUID());
    }

    private static void dropAccrual(DamageSource source, LivingEntity target) {
        UUID id = target.getUUID();
        ACCRUALS.mine().removeIf(pending -> pending.event().getSource() == source && pending.target().equals(id));
    }

    @Nullable
    private static Strike find(DamageSource source, LivingEntity target) {
        for (Strike strike : STRIKES.mine()) {
            if (strike.source == source && strike.target == target) {
                return strike;
            }
        }
        return null;
    }

    private static void settle(Strike strike) {
        strike.settled = true;
        remove(strike.attacker, strike.target.getUUID());
    }

    private static void accrue(UUID attacker, UUID target, float amount, int tick) {
        Config.Values cfg = Config.values();
        LinkedHashMap<UUID, Entry> account = ACCOUNTS.computeIfAbsent(attacker, id -> new LinkedHashMap<>());
        Entry entry = account.remove(target);
        if (entry == null || !fresh(entry.lastTick, tick, cfg.forgetTicks())) {
            entry = new Entry();
        }
        entry.amount = Math.min(MAX_BALANCE, entry.amount + amount);
        entry.lastTick = tick;
        account.put(target, entry);
        Iterator<UUID> oldest = account.keySet().iterator();
        while (account.size() > cfg.maxEntries() && oldest.hasNext()) {
            oldest.next();
            oldest.remove();
        }
    }

    private static void remove(UUID attacker, UUID target) {
        LinkedHashMap<UUID, Entry> account = ACCOUNTS.get(attacker);
        if (account != null && account.remove(target) != null && account.isEmpty()) {
            ACCOUNTS.remove(attacker);
        }
    }

    private static void prune(int now) {
        lastPrune = now;
        int window = Config.values().forgetTicks();
        for (Iterator<LinkedHashMap<UUID, Entry>> it = ACCOUNTS.values().iterator(); it.hasNext(); ) {
            LinkedHashMap<UUID, Entry> account = it.next();
            account.values().removeIf(entry -> !fresh(entry.lastTick, now, window));
            if (account.isEmpty()) {
                it.remove();
            }
        }
    }
}
