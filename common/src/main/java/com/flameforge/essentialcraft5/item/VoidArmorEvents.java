package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.network.GearFx;
import com.flameforge.essentialcraft5.network.GearFxLimiter;
import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.HoannaWard;
import com.flameforge.essentialcraft5.gun.RayHitGate;
import com.flameforge.essentialcraft5.item.armor.MRUShield;
import com.flameforge.essentialcraft5.item.attunement.ArmorAwakenings;
import com.flameforge.essentialcraft5.item.attunement.ArmorGrowth;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.GearCaps;
import com.flameforge.essentialcraft5.item.attunement.AttunementGains;
import com.flameforge.essentialcraft5.item.attunement.GearPool;
import com.flameforge.essentialcraft5.matrix.MatrixResonance;
import com.flameforge.essentialcraft5.registry.ECAttunement;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECVoidArmor;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import com.flameforge.essentialcraft5.util.ECLandedHit;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import com.flameforge.essentialcraft5.event.damage.ECLivingHurtEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

// 闪避是取消事件、不设 0：σ 指环不看伤害是不是 0，设 0 照样反弹；没有攻击者的伤害照原作 20%，同调不让腐化扣血变轻；相位 10 刻是定好的，拉长等于全免窗口翻倍。
// 靴子 2 阶起在更早的 LivingFallEvent 里把倍率设 0：到受伤事件原版已经放过音效、设好受伤冷却；受伤事件里的取消留着，兜住末影珍珠这类摔落。
// 混合端上闪避以后的几件事挂在 MRUShield.defer，等这一下放行才做；回击记录的伤害源用弱引用，强引用会让表放不掉玩家对象，下线、换玩家对象时删旧记录。
// 脱下夹回生命：原版换装不按新的最大生命夹；物品数据一变就发换装事件，同种盔甲阶没往下掉的不算脱下。头盔饱食在 LOWEST、不收已取消的，被救活的不算。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class VoidArmorEvents {

    /** 0 阶闪避几率（原作 {@code nextFloat() <= 0.2F}） */
    public static final float DODGE_CHANCE = 0.2F;
    /** 胸甲 1 阶起的闪避几率（旧值，已由 general.gear_growth.void_armor.dodge 接管，不再读） */
    public static final float DODGE_CHANCE_STAGE_1 = 0.25F;
    /** 胸甲 4 阶的闪避几率（旧值，已由 general.gear_growth.void_armor.dodge 接管，不再读） */
    public static final float DODGE_CHANCE_STAGE_4 = 0.3F;
    /** 0 阶靴子减掉的摔落伤害比例（原作 {@code amount - amount × 0.9F}） */
    public static final float FALL_REDUCTION = 0.9F;
    public static final int FALL_IMMUNE_STAGE = 2;
    public static final int DRAG_STAGE = 1;
    public static final int DRAG_TICKS = 20;
    public static final int DRAG_AMPLIFIER = 1;
    public static final int RIPOSTE_WINDOW = 60;
    public static final double RIPOSTE_BONUS = 0.5D;
    public static final int RIPOSTE_STAGE = 2;
    public static final double RIPOSTE_BONUS_ATTUNED = 0.75D;
    public static final int PHASE_STAGE = 4;
    public static final int PHASE_TICKS = 10;
    public static final double WARD_BASE = 0.5D;
    public static final int WARD_STAGE_2 = 2;
    public static final double WARD_STAGE_2_LEVEL = 0.75D;
    public static final int WARD_STAGE_4 = 4;
    public static final double WARD_STAGE_4_LEVEL = 1D;

    // 有预警的大招要靠躲，不靠掷骰；数据包可以往 undodgeable 标签里再加
    public static final TagKey<DamageType> UNDODGEABLE = ECDamageTypes.UNDODGEABLE;

    /** 闪避粒子：红色尘埃（原作 redstone 粒子） */

    // 弱引用，实体没了自动去掉；各维度的生物刻都会查，所以带同步
    private static final Set<LivingEntity> PENDING_CLAMP = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    // 按玩家对象弱引用；闪避在世界 tick 里记，所以带同步
    private static final Map<Player, Riposte> RIPOSTE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Player, Long> PHASE_UNTIL = Collections.synchronizedMap(new WeakHashMap<>());

    @Nullable
    private static volatile Float testDodgeRoll;

    // 伤害源用弱引用：它的攻击者就是表里的键，强引用会让表放不掉玩家对象
    private static final class Riposte {
        final long until;
        final double bonus;
        @Nullable
        WeakReference<DamageSource> source;
        long tick = Long.MIN_VALUE;

        Riposte(long until, double bonus) {
            this.until = until;
            this.bonus = bonus;
        }
    }

    private VoidArmorEvents() {
    }

    public static float dodgeChance(int chestStage) {
        return (float) Math.min(ArmorGrowth.voidDodge(chestStage), GearCaps.dodgeCap(null));
    }

    public static float dodgeChance(Player player, DamageSource source, int chestStage) {
        if (source.getEntity() instanceof LivingEntity attacker && attacker != player) {
            return (float) Math.min(ArmorGrowth.voidDodge(chestStage), GearCaps.dodgeCap(attacker));
        }
        return dodgeChance(0);
    }

    public static float fallReduction(int bootsStage) {
        return bootsStage >= FALL_IMMUNE_STAGE ? 1F : FALL_REDUCTION;
    }

    public static double riposteBonus(int fullSetStage) {
        if (fullSetStage < 0) {
            return 0D;
        }
        return fullSetStage >= RIPOSTE_STAGE ? RIPOSTE_BONUS_ATTUNED : RIPOSTE_BONUS;
    }

    public static double ward(int fullSetStage) {
        if (fullSetStage < 0) {
            return 0D;
        }
        if (fullSetStage >= WARD_STAGE_4) {
            return WARD_STAGE_4_LEVEL;
        }
        return fullSetStage >= WARD_STAGE_2 ? WARD_STAGE_2_LEVEL : WARD_BASE;
    }

    public static int fullSetStage(LivingEntity entity) {
        return Attunement.fullSetStage(entity, ECAttunement.VOID_ARMOR);
    }

    public static double hoannaWard(Player player, ResourceLocation hazard) {
        if (!HoannaWard.SUN_ARRAY.equals(hazard) && !HoannaWard.QUAKE.equals(hazard) && !HoannaWard.FUME.equals(hazard)) {
            return 0D;
        }
        return ward(fullSetStage(player));
    }

    public static boolean dodgeable(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !source.is(UNDODGEABLE);
    }

    /** 计时用服务器刻（各世界的 gameTime 不一样，换维度会错） */
    private static long now(LivingEntity entity) {
        MinecraftServer server = entity.level().getServer();
        return server != null ? server.getTickCount() : entity.level().getGameTime();
    }

    @Nullable
    private static Player hurtPlayer(ECLivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) {
            return null;
        }
        float amount = event.getAmount();
        return amount > 0F && Float.isFinite(amount) ? player : null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onVoidPhaseAttack(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide && blocksByPhase(player, event.getSource())) {
            event.setCanceled(true);
        }
    }

    /** 不经过攻击事件、直接走到 LivingHurtEvent 的伤害（别的模组直接调 actuallyHurt 这类）也挡 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onVoidPhaseHurt(ECLivingHurtEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide && blocksByPhase(player, event.getSource())) {
            event.setCanceled(true);
        }
    }

    private static boolean blocksByPhase(Player player, DamageSource source) {
        return !PHASE_UNTIL.isEmpty() && dodgeable(source) && phaseActive(player);
    }

    public static boolean phaseActive(Player player) {
        if (PHASE_UNTIL.isEmpty()) {
            return false;
        }
        Long until = PHASE_UNTIL.get(player);
        if (until == null) {
            return false;
        }
        if (now(player) >= until || fullSetStage(player) < PHASE_STAGE) {
            PHASE_UNTIL.remove(player);
            return false;
        }
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onVoidArmorDodgeAndFall(ECLivingHurtEvent event) {
        Player player = hurtPlayer(event);
        if (player == null) {
            return;
        }
        float amount = event.getAmount();
        DamageSource source = event.getSource();
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.is(ECVoidArmor.VOID_CHESTPLATE.get()) && dodgeable(source) && dodgeRoll(player) <= dodgeChance(player, source, Attunement.stage(chest))) {
            event.setCanceled(true);
            dodgeParticles(player);
            afterDodge(player, source, Attunement.stage(chest), amount);
            return;
        }
        ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
        if (source.is(DamageTypeTags.IS_FALL) && boots.is(ECVoidArmor.VOID_BOOTS.get())) {
            float reduction = fallReduction(Attunement.stage(boots));
            if (reduction >= 1F) {
                // 正常落地已经在 onVoidBootsFall 里免掉，走到这里的是末影珍珠这类直接用摔落伤害打的
                event.setCanceled(true);
            } else {
                event.setAmount(amount - amount * reduction);
            }
        }
    }

    // 倍率设 0 原版就不放摔落音效、不进 hurt，没有受伤动画和受伤冷却。
    // 不取消事件、不改距离：别的模组看落地高度做的事照常。
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onVoidBootsFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) {
            return;
        }
        ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
        if (boots.is(ECVoidArmor.VOID_BOOTS.get()) && fallReduction(Attunement.stage(boots)) >= 1F) {
            event.setDamageMultiplier(0F);
        }
    }

    // 阶在闪避那一刻定下；混合端上挂到这一下放行时才做
    private static void afterDodge(Player player, DamageSource source, int chestStage, float amount) {
        if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == player) {
            return;
        }
        int setStage = fullSetStage(player);
        // 残像（满阶觉醒）和滞涩、回击一样等这一下放行再做：混合端上被领地 / PvP 插件拦下的攻击不留残像、不计冷却
        Runnable effects = () -> {
            dodgeEffects(player, source, attacker, chestStage, setStage);
            ArmorAwakenings.afterimage(player, source, amount);
        };
        if (RayHitGate.isBukkitHybrid()) {
            MRUShield.defer(player, source, List.of(), effects);
        } else {
            effects.run();
        }
    }

    private static void dodgeEffects(Player player, DamageSource source, LivingEntity attacker, int chestStage, int setStage) {
        double scale = MatrixResonance.pvpScale(attacker);
        if (chestStage >= DRAG_STAGE && attacker.isAlive()) {
            int ticks = (int) Math.round(DRAG_TICKS * scale);
            if (ticks > 0) {
                attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, DRAG_AMPLIFIER), player);
            }
        }
        long now = now(player);
        if (setStage >= 0) {
            RIPOSTE.put(player, new Riposte(now + RIPOSTE_WINDOW, riposteBonus(setStage)));
        }
        if (setStage >= PHASE_STAGE) {
            int ticks = (int) Math.round(PHASE_TICKS * scale);
            if (ticks > 0) {
                PHASE_UNTIL.put(player, now + ticks);
            }
        }
        AttunementGains.armorHitAbsorbed(player, source);
    }

    public static List<MRUShield.Charge> pendingCharges(Player player, DamageSource source) {
        return MRUShield.pendingCharges(player, source);
    }

    private static float dodgeRoll(Player player) {
        Float override = testDodgeRoll;
        return override != null ? override : player.getRandom().nextFloat();
    }

    private static void dodgeParticles(Player player) {
        if (player.level() instanceof ServerLevel level) {
            GearFxLimiter.send(level, GearFx.VOID_DODGE, player, player.position(), 0F, 4);
        }
    }

    // 穿着胸甲又不想被闪避打乱的测试设 1
    public static void setTestDodgeRoll(@Nullable Float roll) {
        testDodgeRoll = roll;
    }

    public static void registerGearSources() {
        GearPool.registerOffense("riposte", context -> riposteBonus(context.target(), context.source()));
    }

    public static double riposteBonus(LivingEntity target, DamageSource source) {
        if (RIPOSTE.isEmpty()) {
            return 0D;
        }
        if (target.level().isClientSide || !(source.getEntity() instanceof Player player) || source.getDirectEntity() != player || target == player
                || !ECDamageKinds.isPhysical(source) || AttunementGains.notOwnHit(source)) {
            return 0D;
        }
        Riposte riposte = activeRiposte(player);
        if (riposte == null) {
            return 0D;
        }
        double bonus = riposte.bonus * MatrixResonance.pvpScale(target);
        if (!(bonus > 0D)) {
            // pvp_effect_scale 配成 0 时打玩家不加，回击也不算用掉，留给下一个目标
            return 0D;
        }
        riposte.source = new WeakReference<>(source);
        riposte.tick = now(player);
        return bonus;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onVoidRiposteLanded(LivingDamageEvent.Post event) {
        if (RIPOSTE.isEmpty() || !(event.getSource().getEntity() instanceof Player player) || player.level().isClientSide) {
            return;
        }
        Riposte riposte = RIPOSTE.get(player);
        if (riposte == null || riposte.source == null || riposte.source.get() != event.getSource() || riposte.tick != now(player)) {
            return;
        }
        if (ECLandedHit.landed(event)) {
            RIPOSTE.remove(player);
        }
    }

    @Nullable
    private static Riposte activeRiposte(Player player) {
        Riposte riposte = RIPOSTE.get(player);
        if (riposte == null) {
            return null;
        }
        if (now(player) >= riposte.until || fullSetStage(player) < 0) {
            RIPOSTE.remove(player);
            return null;
        }
        return riposte;
    }

    public static double pendingRiposte(Player player) {
        Riposte riposte = activeRiposte(player);
        return riposte == null ? 0D : riposte.bonus;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onKillFeedsHelmet(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim instanceof Player || victim.level().isClientSide) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer) || !ECProtection.isRealPlayer(killer)) {
            return;
        }
        if (!killer.getItemBySlot(EquipmentSlot.HEAD).is(ECVoidArmor.VOID_HELMET.get())) {
            return;
        }
        int food = (int) (victim.getMaxHealth() / 10F);
        if (food > 0) {
            killer.getFoodData().eat(food, 1F);
        }
    }

    // 扣电、同调度写盘、阶戳、升阶都只改 NBT，原版照样发换装事件，这些不算脱下；ArmorTakeoffClamp 用同一个判定
    public static boolean samePiece(ItemStack from, ItemStack to) {
        return com.flameforge.essentialcraft5.item.armor.ArmorTakeoffClamp.samePiece(from, to);
    }

    @SubscribeEvent
    public static void onArmorChanged(LivingEquipmentChangeEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || event.getSlot().getType() != EquipmentSlot.Type.HUMANOID_ARMOR) {
            return;
        }
        ItemStack from = event.getFrom();
        if (from.getItem() instanceof VoidArmorItem && !samePiece(from, event.getTo())) {
            PENDING_CLAMP.add(entity);
        }
    }

    @SubscribeEvent
    public static void onLivingTickClampHealth(EntityTickEvent.Pre event) {
        // 先判断客户端：单人时客户端线程也发这个事件，WeakHashMap 的 isEmpty 会清过期的键（改内部表），客户端线程一下都不能碰
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide || PENDING_CLAMP.isEmpty() || !PENDING_CLAMP.remove(entity)) {
            return;
        }
        if (entity.getHealth() > entity.getMaxHealth()) {
            entity.setHealth(entity.getMaxHealth());
        }
    }

    @SubscribeEvent
    public static void onVoidArmorLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        forget(event.getEntity());
    }

    /** 死亡重生、从末地回来会换一个新的玩家对象：旧对象的记录删掉，回击和相位不跟到新对象上 */
    @SubscribeEvent
    public static void onVoidArmorClone(PlayerEvent.Clone event) {
        forget(event.getOriginal());
    }

    private static void forget(Player player) {
        if (player.level().isClientSide) {
            return;
        }
        RIPOSTE.remove(player);
        PHASE_UNTIL.remove(player);
    }

    @SubscribeEvent
    public static void onVoidArmorServerStopped(ServerStoppedEvent event) {
        RIPOSTE.clear();
        PHASE_UNTIL.clear();
        PENDING_CLAMP.clear();
    }

    public static boolean pendingClampForTest(LivingEntity entity) {
        return PENDING_CLAMP.contains(entity);
    }

    public static void setRiposteLeftForTest(Player player, int ticksLeft) {
        Riposte riposte = RIPOSTE.get(player);
        if (riposte != null) {
            RIPOSTE.put(player, new Riposte(now(player) + ticksLeft, riposte.bonus));
        }
    }

    public static long phaseLeftForTest(Player player) {
        Long until = PHASE_UNTIL.get(player);
        return until == null ? 0L : Math.max(0L, until - now(player));
    }

    public static void forgetForTest(Player player) {
        RIPOSTE.remove(player);
        PHASE_UNTIL.remove(player);
        PENDING_CLAMP.remove(player);
    }
}
