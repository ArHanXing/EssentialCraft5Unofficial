package com.flameforge.essentialcraft5.item.bauble;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.gun.RayHitGate;
import com.flameforge.essentialcraft5.item.PerThreadList;
import com.flameforge.essentialcraft5.item.attunement.GearPool;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import com.flameforge.essentialcraft5.util.ECHurtWindow;
import com.flameforge.essentialcraft5.util.ECShieldBlocks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import com.flameforge.essentialcraft5.event.damage.DamageStages;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import com.flameforge.essentialcraft5.event.damage.ECLivingHurtEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

// 和原作不同：ζ 去掉 resetCooldown（1.12 里是开始冷却，射箭时让下一刀变弱）；θ 在护甲、吸收之后按真扣的血算，虚空和 /kill 不抵；ι 原作从没触发过，照说明做出来、放到本 tick 末打。
// ψ 新目标只认敌对生物，同一只怪冷却内沿用上次换的；首领默认不换：会召小怪的首领掉头去打自己的小怪，整场就不用打了。
// 混合端插件事件夹在受伤事件和 LivingDamageEvent 之间，拦下时不发后者：ζ 扣费、ι 补伤都等它确认，被取消或改成 0 的不算；混合端无敌帧设得晚、ζ 本 tick 末再清一次。
// σ 等原伤害真的落下才反：纯 NeoForge 看最近一次伤害，混合端看 LivingDamageEvent(0)，两种都认；被盾牌整下挡掉的 ζ、ι、σ 都不算（混合端在受伤事件之后才算举盾）。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class BaubleCombatEvents {

    public static final float IOTA_FRACTION = 0.1F;
    public static final float SIGMA_CHANCE = 0.1F;
    public static final double UPSILON_RANGE = 16D;
    /** ι 一个 tick 最多排几下魔法伤害（超出的这一下不拆，照原样打） */
    public static final int MAX_PENDING = 256;

    private static final class PendingMagic {
        final LivingEntity target;
        final Player attacker;
        final float amount;
        final DamageSource source;
        final long tick;
        final ECLivingHurtEvent hurtEvent;
        boolean confirmed;

        PendingMagic(LivingEntity target, Player attacker, float amount, DamageSource source, long tick, ECLivingHurtEvent hurtEvent) {
            this.target = target;
            this.attacker = attacker;
            this.amount = amount;
            this.source = source;
            this.tick = tick;
            this.hurtEvent = hurtEvent;
        }
    }

    private record PendingZeta(LivingEntity target, DamageSource source, long tick, ECLivingHurtEvent hurtEvent) {
    }

    private record Redirect(long time, @Nullable WeakReference<LivingEntity> target) {
    }

    private static final class PendingSigma {
        final Player wearer;
        final Entity attacker;
        final DamageSource source;
        final float amount;
        final ECLivingHurtEvent hurtEvent;
        boolean landed;

        PendingSigma(Player wearer, Entity attacker, DamageSource source, float amount, ECLivingHurtEvent hurtEvent) {
            this.wearer = wearer;
            this.attacker = attacker;
            this.source = source;
            this.amount = amount;
            this.hurtEvent = hurtEvent;
        }
    }

    private static final PerThreadList<PendingMagic> PENDING = new PerThreadList<>();
    private static final Map<LivingEntity, Redirect> REDIRECTS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final PerThreadList<LivingEntity> ZETA_CLEAR = new PerThreadList<>();
    private static final PerThreadList<PendingZeta> ZETA_HITS = new PerThreadList<>();
    private static final PerThreadList<PendingSigma> SIGMA = new PerThreadList<>();
    @Nullable
    private static volatile Float testSigmaRoll;

    private BaubleCombatEvents() {
    }

    @SubscribeEvent
    public static void onBaubleLivingHurt(ECLivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || BaubleEffects.isBaubleDamage()) {
            return;
        }
        DamageSource source = event.getSource();
        // 打出去（原作先判断攻击者）：η 翻倍 → ι 拆 10%；ζ 只在这里记下这一下，扣费和清无敌帧在 LivingDamageEvent（见类注释）
        if (source.getEntity() instanceof Player attacker && attacker != target && SpecialBaubleItem.isWearer(attacker)) {
            if (BaubleEffects.has(attacker, ECBaubles.ETA_AMULET.get())) {
                event.setAmount(event.getAmount() * 2F);
            }
            if (BaubleEffects.has(attacker, ECBaubles.IOTA_RING.get())) {
                splitIota(event, attacker, target);
            }
            if (BaubleEffects.has(attacker, ECBaubles.ZETA_AMULET.get())) {
                noteZeta(event, target);
            }
        }
        // 受到（原作再判断受害者）：η 翻倍 → σ 反弹
        if (target instanceof Player player && SpecialBaubleItem.isWearer(player)) {
            if (BaubleEffects.has(player, ECBaubles.ETA_AMULET.get())) {
                event.setAmount(event.getAmount() * 2F);
            }
            if (BaubleEffects.has(player, ECBaubles.SIGMA_RING.get())) {
                reflectSigma(event, player);
            }
        }
    }

    private static void splitIota(ECLivingHurtEvent event, Player attacker, LivingEntity target) {
        // 裁断 / 终审 / 范围技是数定好、有封顶的补伤：拆出去的那份换了伤害源，封顶夹不到它，所以不拆
        if (GearPool.skipsOffense(event.getSource())) {
            return;
        }
        float amount = event.getAmount();
        float part = amount * IOTA_FRACTION;
        List<PendingMagic> pendings = PENDING.mine();
        if (part <= 0F || pendings.size() >= MAX_PENDING) {
            return;
        }
        event.setAmount(amount - part);
        pendings.add(new PendingMagic(target, attacker, part, event.getSource(), target.level().getGameTime(), event));
    }

    private static void noteZeta(ECLivingHurtEvent event, LivingEntity target) {
        long now = target.level().getGameTime();
        List<PendingZeta> hits = ZETA_HITS.mine();
        if (!hits.isEmpty()) {
            hits.removeIf(pending -> pending.tick() != now);
        }
        if (hits.size() < MAX_PENDING) {
            hits.add(new PendingZeta(target, event.getSource(), now, event));
        }
    }

    // 伤害最后被改成 0 的也不算打实（例如对方的 σ 免伤）：纯 Forge 到不了 LivingDamageEvent，混合端照发 LivingDamageEvent(0)
    private static boolean claimZeta(LivingEntity target, DamageSource source) {
        long now = target.level().getGameTime();
        List<PendingZeta> hits = ZETA_HITS.mine();
        for (int i = hits.size() - 1; i >= 0; i--) {
            PendingZeta pending = hits.get(i);
            if (pending.target() == target && pending.source() == source && pending.tick() == now) {
                hits.remove(i);
                return !RayHitGate.hurtZeroed(pending.hurtEvent());
            }
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBaubleDamageLanded(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || BaubleEffects.isBaubleDamage()) {
            return;
        }
        DamageSource source = event.getSource();
        if (ECShieldBlocks.fullyShielded(target, source, event.getNewDamage())) {
            return;
        }
        List<PendingMagic> pendings = PENDING.mine();
        if (!pendings.isEmpty()) {
            long now = target.level().getGameTime();
            for (PendingMagic pending : pendings) {
                if (pending.target == target && pending.source == source && pending.tick == now) {
                    pending.confirmed = true;
                }
            }
        }
        List<PendingSigma> sigmas = SIGMA.mine();
        if (!sigmas.isEmpty()) {
            for (PendingSigma pending : sigmas) {
                if (pending.wearer == target && pending.source == source) {
                    pending.landed = true;
                }
            }
        }
        if (source.getEntity() instanceof Player attacker && attacker != target && SpecialBaubleItem.isWearer(attacker)
                && BaubleEffects.has(attacker, ECBaubles.ZETA_AMULET.get()) && claimZeta(target, source)
                && BaubleEffects.spendUBMRU(attacker, BaubleEffects.ZETA_COST)) {
            // 原版 / Forge：无敌帧在 actuallyHurt 之前已经设成 20，这里清零就生效；混合端在之后才设，本 tick 末再清一次
            target.invulnerableTime = 0;
            List<LivingEntity> clears = ZETA_CLEAR.mine();
            if (clears.size() < MAX_PENDING) {
                clears.add(target);
            }
        }
    }

    // 伤害是 0 的不反：混合端上 0 伤害也会走完整条伤害流程
    private static void reflectSigma(ECLivingHurtEvent event, Player player) {
        Entity attacker = event.getSource().getEntity();
        float amount = event.getAmount();
        if (attacker == null || attacker == player || !attacker.isAlive() || !(amount > 0F)) {
            return;
        }
        Float forced = testSigmaRoll;
        if ((forced != null ? forced : player.getRandom().nextFloat()) >= SIGMA_CHANCE) {
            return;
        }
        event.setAmount(0F);
        List<PendingSigma> sigmas = SIGMA.mine();
        if (sigmas.size() < MAX_PENDING) {
            sigmas.add(new PendingSigma(player, attacker, event.getSource(), amount, event));
        }
    }

    // 原来那一下的 LivingHurtEvent 最后被取消了的先排除，两种信号这时都可能照样出现。
    // 纯 Forge 上同一 tick 里佩戴者又挨了别的伤害（最近一次伤害换了）时这一下不反，只会少反、不会多反。
    public static int flushSigma() {
        if (SIGMA.isEmpty()) {
            return 0;
        }
        List<PendingSigma> batch = SIGMA.drain();
        int dealt = 0;
        for (PendingSigma pending : batch) {
            if (pending.hurtEvent.isCanceled()) {
                continue;
            }
            Player wearer = pending.wearer;
            Entity attacker = pending.attacker;
            boolean landed = pending.landed || wearer.getLastDamageSource() == pending.source;
            if (wearer.isRemoved() || !attacker.isAlive() || attacker.isRemoved() || !landed) {
                continue;
            }
            boolean hurt = BaubleEffects.asReflectDamage(() -> attacker.hurt(wearer.damageSources().playerAttack(wearer), pending.amount));
            if (hurt) {
                dealt++;
            }
        }
        return dealt;
    }

    // 只在同一段同步代码里设、测、还原
    public static void setSigmaRollForTest(@Nullable Float roll) {
        testSigmaRoll = roll;
    }

    @SubscribeEvent
    public static void onBaubleServerTick(ServerTickEvent.Post event) {
        if (!ZETA_CLEAR.isEmpty()) {
            flushZeta();
        }
        if (!PENDING.isEmpty()) {
            flushIota();
        }
        if (!SIGMA.isEmpty()) {
            flushSigma();
        }
        if (!ZETA_HITS.isEmpty()) {
            ZETA_HITS.clear();   // 没等到 LivingDamageEvent 的（被拦下、被取消、无敌）
        }
    }

    @SubscribeEvent
    public static void onBaubleServerStopped(ServerStoppedEvent event) {
        PENDING.clear();
        REDIRECTS.clear();
        ZETA_CLEAR.clear();
        ZETA_HITS.clear();
        SIGMA.clear();
    }

    public static int flushZeta() {
        int cleared = 0;
        for (LivingEntity target : ZETA_CLEAR.drain()) {
            if (target.isAlive() && !target.isRemoved()) {
                target.invulnerableTime = 0;
                cleared++;
            }
        }
        return cleared;
    }

    // 打完把无敌窗口原样放回、不清 0：清 0 的话戴 ι 的人用任何武器连点，下一刻都能整下打实，约是满蓄力输出的 2.5 倍。
    // 对方 σ 免掉的那一下不补，免伤不会被打穿。
    public static int flushIota() {
        List<PendingMagic> batch = PENDING.drain();
        int dealt = 0;
        for (PendingMagic pending : batch) {
            LivingEntity target = pending.target;
            if (!pending.confirmed || RayHitGate.hurtZeroed(pending.hurtEvent) || !target.isAlive() || target.isRemoved()) {
                continue;
            }
            Vec3 motion = target.getDeltaMovement();
            ECHurtWindow window = ECHurtWindow.of(target);
            target.invulnerableTime = 0;
            boolean hurt = BaubleEffects.asBaubleDamage(() ->
                    target.hurt(target.damageSources().indirectMagic(pending.attacker, pending.attacker), pending.amount));
            target.setDeltaMovement(motion);
            window.restore(target);
            if (hurt) {
                dealt++;
            }
        }
        return dealt;
    }

    /** θ 冷却的到期刻（{@code gameTime}）记在玩家持久数据里的键：原版物品冷却不存盘，退出重进就清零 */
    public static final String THETA_READY_KEY = "essentialcraft5:theta_ready";

    // 原作没有冷却，UBMRU 攒得多的人等于不死；冷却用原版物品冷却，饰品栏里那条腰带能画遮罩。
    // 物品冷却不进存档，另把到期刻记进玩家持久数据（gameTime 各维度共用、/time 改不了），重进时补回物品冷却。
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBaubleLivingDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide
                || !BaubleEffects.has(player, ECBaubles.THETA_BELT.get())) {
            return;
        }
        float amount = DamageStages.afterAbsorption(event);
        if (amount <= 0F || player.getHealth() - amount > 0F || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        Item theta = ECBaubles.THETA_BELT.get();
        if (thetaCoolingDown(player)) {
            return;
        }
        IPlayerData data = BaubleEffects.data(player);
        double cost = (double) amount * BaubleEffects.THETA_COST_PER_DAMAGE;
        if (data != null && data.getUBMRU() >= cost) {
            data.setUBMRU((int) Math.max(0D, data.getUBMRU() - cost));
            DamageStages.setAfterAbsorption(event, 0F);
            int cooldown = ECBaubles.Limits.thetaCooldown();
            if (cooldown > 0) {
                player.getCooldowns().addCooldown(theta, cooldown);
                player.getPersistentData().putLong(THETA_READY_KEY, player.level().getGameTime() + cooldown);
            }
        }
    }

    public static boolean thetaCoolingDown(Player player) {
        return player.getCooldowns().isOnCooldown(ECBaubles.THETA_BELT.get()) || thetaRemainingTicks(player) > 0L;
    }

    public static long thetaRemainingTicks(Player player) {
        CompoundTag tag = player.getPersistentData();
        if (!tag.contains(THETA_READY_KEY)) {
            return 0L;
        }
        return Math.max(0L, tag.getLong(THETA_READY_KEY) - player.level().getGameTime());
    }

    @SubscribeEvent
    public static void onBaubleThetaLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || !player.getPersistentData().contains(THETA_READY_KEY)) {
            return;
        }
        long remaining = thetaRemainingTicks(player);
        if (remaining > 0L) {
            player.getCooldowns().addCooldown(ECBaubles.THETA_BELT.get(), (int) Math.min(Integer.MAX_VALUE, remaining));
        } else {
            player.getPersistentData().remove(THETA_READY_KEY);
        }
    }

    @SubscribeEvent
    public static void onBaubleChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity mob = event.getEntity();
        if (!(event.getNewAboutToBeSetTarget() instanceof Player player) || !(mob instanceof Mob) || mob.level().isClientSide
                || !BaubleEffects.has(player, ECBaubles.PSI_RING.get())) {
            return;
        }
        if (BaubleEffects.isBoss(mob) && !ECBaubles.Limits.psiAffectsBosses()) {
            return;
        }
        LivingEntity redirected = redirectPsi(mob, player);
        if (redirected != null) {
            event.setNewAboutToBeSetTarget(redirected);
        }
    }

    @Nullable
    public static LivingEntity redirectPsi(LivingEntity mob, Player player) {
        long now = mob.level().getGameTime();
        Redirect last = REDIRECTS.get(mob);
        if (last != null && now >= last.time() && now - last.time() < ECBaubles.Limits.psiCooldown()) {
            LivingEntity previous = last.target() == null ? null : last.target().get();
            return previous != null && validPsiTarget(mob, player, previous) ? previous : null;
        }
        // 原作：怪的位置 ±0.5 再 grow(6, 3, 6)，去掉自己和原目标，随机挑一只
        AABB box = new AABB(mob.getX() - 0.5D, mob.getY() - 0.5D, mob.getZ() - 0.5D, mob.getX() + 0.5D, mob.getY() + 0.5D, mob.getZ() + 0.5D)
                .inflate(6D, 3D, 6D);
        List<LivingEntity> candidates = mob.level().getEntitiesOfClass(LivingEntity.class, box, other -> validPsiTarget(mob, player, other));
        LivingEntity chosen = candidates.isEmpty() ? null : candidates.get(mob.getRandom().nextInt(candidates.size()));
        REDIRECTS.put(mob, new Redirect(now, chosen == null ? null : new WeakReference<>(chosen)));
        return chosen;
    }

    private static boolean validPsiTarget(LivingEntity mob, Player player, LivingEntity other) {
        return other != mob && other != player && !(other instanceof Player) && other instanceof Enemy && other.isAlive()
                && other.level() == mob.level() && mob.canAttack(other);
    }

    @SubscribeEvent
    public static void onBaubleEnderTeleport(EntityTeleportEvent.EnderEntity event) {
        if (event.getEntityLiving() instanceof EnderMan enderMan && !enderMan.level().isClientSide && blocksEnderTeleport(enderMan)) {
            event.setCanceled(true);
        }
    }

    public static boolean blocksEnderTeleport(EnderMan enderMan) {
        Player nearest = enderMan.level().getNearestPlayer(enderMan, UPSILON_RANGE);
        return nearest != null && BaubleEffects.has(nearest, ECBaubles.UPSILON_RING.get());
    }
}
