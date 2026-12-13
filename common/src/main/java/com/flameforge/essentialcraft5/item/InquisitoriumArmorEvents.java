package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.network.GearFx;
import com.flameforge.essentialcraft5.network.GearFxLimiter;
import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementConfig;
import com.flameforge.essentialcraft5.item.attunement.ArmorGrowth;
import com.flameforge.essentialcraft5.item.attunement.GearPool;
import com.flameforge.essentialcraft5.item.attunement.AttunementGains;
import com.flameforge.essentialcraft5.item.module.MatrixFilterEvents;
import com.flameforge.essentialcraft5.registry.ECAttunement;
import com.flameforge.essentialcraft5.registry.ECInquisitorium;
import com.flameforge.essentialcraft5.registry.ECTags;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import com.flameforge.essentialcraft5.util.ECLandedHit;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.Tags;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

// 抗魔、首领减伤、无视护甲、定罪增伤进总闸的池子（LivingHurtEvent NORMAL，护甲之前），和别的项相加后过上限；都要有攻击者、不是自己，magic() 自伤照扣。
// 壁垒要护甲后的数，放在 LivingDamageEvent HIGH，赶在按最终伤害记账的监听器之前；事件里的数已经扣过黄心，向 ECLandedHit#absorbed 要回来按整下算，多减的退回黄心。
// 定罪等伤害真的落下才记，混合端被插件拦下的攻击到不了那里；黄心整下吃掉的也算打实。
// 不缓存穿没穿齐，每次现查四个盔甲槽；定罪表只在内存里，按服务器刻数到期，重登、死亡后从零开始，不跟着换装清。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class InquisitoriumArmorEvents {

    private static final Logger LOGGER = LogUtils.getLogger();

    public static final int ABSOLUTION_STAGE = 1;
    public static final int CONVICTION_STAGE = 2;
    public static final int BULWARK_STAGE = 3;
    public static final int TOP_STAGE = 4;
    public static final int EDICT_INTERVAL = 20;

    private static final class Conviction {
        final WeakReference<LivingEntity> target;
        long until;

        Conviction(LivingEntity target, long until) {
            this.target = new WeakReference<>(target);
            this.until = until;
        }
    }

    // 自己挨打、自己的箭在别的维度命中可能同时查改，里外两层都要能并发用
    private static final Map<Player, List<Conviction>> CONVICTIONS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Player, Long> ABSOLUTION_UNTIL = Collections.synchronizedMap(new WeakHashMap<>());

    @Nullable
    private static Field durationField;
    private static boolean durationFieldFailed;
    @Nullable
    private static volatile Long testNow;

    private InquisitoriumArmorEvents() {
    }

    public static int setStage(@Nullable Entity entity) {
        if (!(entity instanceof Player player) || player instanceof FakePlayer) {
            return -1;
        }
        return Attunement.fullSetStage(player, ECAttunement.INQUISITORIUM_ARMOR);
    }

    private static boolean excluded(DamageSource source) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(ECTags.UNSHIELDABLE);
    }

    private static boolean hasOtherAttacker(DamageSource source, LivingEntity victim) {
        Entity attacker = source.getEntity();
        return attacker != null && attacker != victim;
    }

    private static double fraction(double value) {
        return Double.isFinite(value) ? Math.max(0D, Math.min(1D, value)) : 0D;
    }

    // 抗魔和 4 阶无视护甲互斥，魔法走抗魔；进总闸的减伤池，和别的减伤先相加再封顶
    public static double incomingReductions(LivingEntity victim, DamageSource source) {
        int stage = setStage(victim);
        if (stage < 0 || excluded(source) || !hasOtherAttacker(source, victim)) {
            return 0D;
        }
        ECInquisitorium.Config.Attuned attuned = ECInquisitorium.Config.attuned();
        double reduction = 0D;
        // 接管了 law.magic_resistance / boss_resistance、attuned.magic_resistance_stage_1
        if (ECDamageKinds.isMagic(source)) {
            reduction += fraction(ArmorGrowth.inqMagicResistance(stage));
        } else if (stage >= TOP_STAGE && source.is(DamageTypeTags.BYPASSES_ARMOR)) {
            reduction += fraction(attuned.piercingResistance());
        }
        Entity attacker = source.getEntity();
        if (attacker != null && attacker.getType().is(Tags.EntityTypes.BOSSES)) {
            reduction += fraction(ArmorGrowth.inqBossResistance(stage));
        }
        return reduction;
    }

    // 只看审判庭这一项；实际结算和别的减伤相加、过封顶，见 GearCombatEvents
    public static double incomingMultiplier(LivingEntity victim, DamageSource source) {
        return Math.max(0D, 1D - incomingReductions(victim, source));
    }

    public static void registerGearSources() {
        GearPool.registerDefense("inquisitorium",
                context -> incomingReductions(context.target(), context.source()));
        GearPool.registerOffense("conviction",
                context -> context.source().getEntity() instanceof Player attacker ? convictionBonus(attacker, context.target(), context.source()) : 0D);
    }

    // 「亲手」同虚空回击、相性、矩阵特性：反伤、饰品打出的、尖刺圆盾的范围伤害和裁决之刃的裁断不加；弹射物照加，那是他自己射的
    public static double convictionBonus(LivingEntity attacker, LivingEntity target, DamageSource source) {
        int stage = setStage(attacker);
        if (stage < 0 || attacker == target || source.getEntity() != attacker || AttunementGains.notOwnHit(source)
                || source.is(VerdictBladeItem.VERDICT) || !isConvicted((Player) attacker, target)) {
            return 0D;
        }
        double bonus;
        if (stage >= CONVICTION_STAGE) {
            ECInquisitorium.Config.Attuned attuned = ECInquisitorium.Config.attuned();
            bonus = attuned.convictionBonus() + (target.getType().is(Tags.EntityTypes.BOSSES) ? attuned.convictionBossBonus() : 0D);
        } else {
            bonus = ECInquisitorium.Config.law().convictionBonus();
        }
        if (!(bonus > 0D) || !Double.isFinite(bonus)) {
            return 0D;
        }
        return target instanceof Player ? bonus * Math.max(0D, AttunementConfig.pvpEffectScale()) : bonus;
    }

    public static float bulwark(LivingEntity victim, DamageSource source, float amount) {
        int stage = setStage(victim);
        if (stage < BULWARK_STAGE || !(amount > 0F) || !Float.isFinite(amount) || excluded(source) || !hasOtherAttacker(source, victim)) {
            return amount;
        }
        ECInquisitorium.Config.Attuned attuned = ECInquisitorium.Config.attuned();
        boolean top = stage >= TOP_STAGE;
        double threshold = fraction(top ? attuned.bulwarkThresholdTop() : attuned.bulwarkThreshold());
        double reduction = fraction(top ? attuned.bulwarkReductionTop() : attuned.bulwarkReduction());
        double limit = victim.getMaxHealth() * threshold;
        if (!(reduction > 0D) || !(amount > limit)) {
            return amount;
        }
        return (float) (limit + (amount - limit) * (1D - reduction));
    }

    // amount 是 LivingDamageEvent 里已经扣过黄心的数，absorbed 是黄心吃掉的；按两者之和算，减掉的先从 amount 扣，扣到 0 还有剩的退回黄心
    public static float[] applyBulwark(LivingEntity victim, DamageSource source, float amount, float absorbed) {
        float whole = amount + Math.max(0F, absorbed);
        float cut = whole - bulwark(victim, source, whole);
        if (!(cut > 0F) || !Float.isFinite(cut)) {
            return new float[]{amount, 0F};
        }
        return amount >= cut ? new float[]{amount - cut, 0F} : new float[]{0F, cut - amount};
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInquisitoriumBulwark(LivingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || setStage(victim) < BULWARK_STAGE) {
            return;
        }
        float amount = event.getAmount();
        float[] result = applyBulwark(victim, event.getSource(), amount, ECLandedHit.absorbed(event));
        if (result[1] > 0F) {
            victim.setAbsorptionAmount(victim.getAbsorptionAmount() + result[1]);
        }
        if (result[0] != amount) {
            event.setAmount(result[0]);
        }
    }

    // 各世界的 gameTime 不一定一样，换维度会错，所以用服务器刻；测试可钉住
    public static long now(Entity entity) {
        Long override = testNow;
        if (override != null) {
            return override;
        }
        MinecraftServer server = entity.level().getServer();
        return server != null ? server.getTickCount() : entity.level().getGameTime();
    }

    // 黄心整下吃掉的一下事件里是 0，可它确实打中了（原版也记成造成了伤害），照样定罪
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onInquisitoriumConvict(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) {
            return;
        }
        if (!ECLandedHit.landed(event)) {
            return;
        }
        DamageSource source = event.getSource();
        if (source.getEntity() instanceof LivingEntity attacker && attacker != player && !ECDamageKinds.isReflected(source)) {
            convict(player, attacker);
        }
    }

    public static boolean convict(Player player, LivingEntity target) {
        if (setStage(player) < 0 || target == player || !target.isAlive()) {
            return false;
        }
        ECInquisitorium.Config.Law law = ECInquisitorium.Config.law();
        int ticks = law.convictionTicks();
        int max = law.convictionMaxTargets();
        if (ticks <= 0 || max <= 0) {
            return false;
        }
        long now = now(player);
        List<Conviction> list = CONVICTIONS.computeIfAbsent(player, p -> new CopyOnWriteArrayList<>());
        prune(list, now);
        for (Conviction conviction : list) {
            if (conviction.target.get() == target) {
                conviction.until = now + ticks;
                return false;
            }
        }
        while (list.size() >= max) {
            Conviction soonest = list.get(0);
            for (Conviction conviction : list) {
                if (conviction.until < soonest.until) {
                    soonest = conviction;
                }
            }
            list.remove(soonest);
        }
        list.add(new Conviction(target, now + ticks));
        if (target.level() instanceof ServerLevel level) {
            GearFxLimiter.send(level, GearFx.CONVICT, target, target.position().add(0D, target.getBbHeight() * 0.6D, 0D), ticks, 10);
        }
        return true;
    }

    public static boolean isConvicted(Player player, LivingEntity target) {
        List<Conviction> list = CONVICTIONS.get(player);
        if (list == null || list.isEmpty()) {
            return false;
        }
        long now = now(player);
        for (Conviction conviction : list) {
            if (conviction.target.get() == target) {
                return now < conviction.until && !target.isRemoved();
            }
        }
        return false;
    }

    public static int convictedCount(Player player) {
        List<Conviction> list = CONVICTIONS.get(player);
        if (list == null) {
            return 0;
        }
        prune(list, now(player));
        return list.size();
    }

    private static void prune(List<Conviction> list, long now) {
        list.removeIf(conviction -> {
            LivingEntity target = conviction.target.get();
            return target == null || target.isRemoved() || now >= conviction.until;
        });
    }

    private static void forget(Player player, LivingEntity target) {
        List<Conviction> list = CONVICTIONS.get(player);
        if (list != null) {
            list.removeIf(conviction -> conviction.target.get() == target);
        }
    }

    // 不收已取消的：图腾救下不算
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onInquisitoriumAbsolution(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }
        DamageSource source = event.getSource();
        if (source.getEntity() instanceof Player killer && killer != victim && !AttunementGains.notOwnHit(source)) {
            absolve(killer, victim);
        }
    }

    @Nullable
    public static MobEffect absolve(Player killer, LivingEntity victim) {
        if (setStage(killer) < ABSOLUTION_STAGE || !isConvicted(killer, victim)) {
            return null;
        }
        long now = now(killer);
        Long until = ABSOLUTION_UNTIL.get(killer);
        if (until != null && now < until) {
            return null;
        }
        MobEffect removed = cleanseOne(killer);
        forget(killer, victim);
        if (removed == null) {
            return null;
        }
        int cooldown = ECInquisitorium.Config.attuned().absolutionCooldown();
        if (cooldown > 0) {
            ABSOLUTION_UNTIL.put(killer, now + cooldown);
        }
        killer.displayClientMessage(Component.translatable("message.essentialcraft5.inquisitorium_armor.absolution", removed.getDisplayName())
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return removed;
    }

    // 和透镜剥增益的顺序相反：无限时长的有害效果多半是别的模组每刻补挂的，清了下一刻又回来，冷却却用掉了；
    // 先清有限的，挑错了也只是晚一点清。
    @Nullable
    public static MobEffect cleanseOne(LivingEntity entity) {
        MobEffectInstance pick = null;
        for (MobEffectInstance instance : entity.getActiveEffects()) {
            if (instance.getEffect().getCategory() != MobEffectCategory.HARMFUL || MatrixFilterEvents.isUnfilterable(instance.getEffect())) {
                continue;
            }
            if (pick == null || outranks(instance, pick)) {
                pick = instance;
            }
        }
        if (pick == null) {
            return null;
        }
        MobEffect effect = pick.getEffect();
        return entity.removeEffect(effect) ? effect : null;
    }

    private static boolean outranks(MobEffectInstance a, MobEffectInstance b) {
        if (a.isInfiniteDuration() != b.isInfiniteDuration()) {
            return !a.isInfiniteDuration();
        }
        return !a.isInfiniteDuration() && a.getDuration() > b.getDuration();
    }

    @SubscribeEvent
    public static void onInquisitoriumEdictTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.player.level().isClientSide() && event.player.tickCount % EDICT_INTERVAL == 0) {
            edict(event.player);
        }
    }

    // 每刻多走 reduction / (1 − reduction) 刻，时长就缩到 1 − reduction；默认 0.4 → 13 刻（实际 ×20/33 ≈ 0.606）
    public static int edictCut(double reduction) {
        if (!(reduction > 0D) || !Double.isFinite(reduction)) {
            return 0;
        }
        double r = Math.min(0.9D, reduction);
        return (int) Math.round(EDICT_INTERVAL * r / (1D - r));
    }

    // GameTest 里的玩家不 tick，直接调
    public static int edict(LivingEntity entity) {
        int stage = setStage(entity);
        if (stage < 0) {
            return 0;
        }
        // 接管了 law.edict_reduction；1 阶起 ×0.5
        return shortenHarmful(entity, edictCut(ArmorGrowth.inqEdict(stage)));
    }

    // 至少留 1 刻，让它按原版流程到期、移除属性修饰符；无限时长的、unfilterable 里的不动。
    // 反射改私有的剩余时长（SRG 名 f_19503_，同医师腰带），改完发效果更新包，不重新加效果：重新加会重算属性、发事件。
    // 别的模组做成有害效果的冷却、代价同样会被缩，不该缩的由整合包作者放进 essentialcraft5:unfilterable。
    // 只缩表层，被同种更强效果盖住的 hiddenEffect 不动，等它露出来再缩，同医师腰带。
    public static int shortenHarmful(LivingEntity entity, int ticks) {
        Field field = durationField();
        if (field == null || ticks <= 0) {
            return 0;
        }
        int changed = 0;
        for (MobEffectInstance instance : entity.getActiveEffects()) {
            if (instance.getEffect().getCategory() != MobEffectCategory.HARMFUL || instance.isInfiniteDuration()
                    || MatrixFilterEvents.isUnfilterable(instance.getEffect())) {
                continue;
            }
            int duration = instance.getDuration();
            int cut = Math.min(ticks, duration - 1);
            if (cut <= 0) {
                continue;
            }
            try {
                field.setInt(instance, duration - cut);
            } catch (IllegalAccessException e) {
                return changed;
            }
            changed++;
            if (entity instanceof ServerPlayer serverPlayer && serverPlayer.connection != null) {
                serverPlayer.connection.send(new ClientboundUpdateMobEffectPacket(serverPlayer.getId(), instance));
            }
        }
        return changed;
    }

    @Nullable
    private static Field durationField() {
        if (durationField == null && !durationFieldFailed) {
            try {
                durationField = ObfuscationReflectionHelper.findField(MobEffectInstance.class, "f_19503_");
            } catch (RuntimeException e) {
                durationFieldFailed = true;
                LOGGER.error("[EC5] 审判庭律令找不到 MobEffectInstance.duration（f_19503_），缩短有害效果失效", e);
            }
        }
        return durationField;
    }

    @SubscribeEvent
    public static void onInquisitoriumServerStopped(ServerStoppedEvent event) {
        CONVICTIONS.clear();
        ABSOLUTION_UNTIL.clear();
    }

    public static void setTestNow(@Nullable Long tick) {
        testNow = tick;
    }

    public static void forgetForTest(Player player) {
        CONVICTIONS.remove(player);
        ABSOLUTION_UNTIL.remove(player);
    }
}
