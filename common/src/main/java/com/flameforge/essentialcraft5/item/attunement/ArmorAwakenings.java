package com.flameforge.essentialcraft5.item.attunement;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.InquisitoriumArmorEvents;
import com.flameforge.essentialcraft5.item.PerThreadList;
import com.flameforge.essentialcraft5.item.VerdictBladeItem;
import com.flameforge.essentialcraft5.item.armor.MRUShieldAbsorbedEvent;
import com.flameforge.essentialcraft5.network.GearFx;
import com.flameforge.essentialcraft5.network.S2CGearFxPacket;
import com.flameforge.essentialcraft5.registry.ECAttunement;
import com.flameforge.essentialcraft5.registry.ECGearSounds;
import com.flameforge.essentialcraft5.util.ECHurtWindow;
import com.flameforge.essentialcraft5.util.ECLandedHit;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

// 风暴步只挂效果、不走 hurt，绕得过 PvP 和领地，所以开了 aoe_hits_players 也跳过玩家。
// 打人的都排到本刻末再打，不在别的生物挨打的事件里套着打；范围伤害走 GearAoe，伤害源带攻击者，PvP、队伍、领地照管。
public final class ArmorAwakenings {

    /** 一刻最多排这么多件待办（正常一刻只有几件） */
    public static final int MAX_TASKS = 256;

    private record Task(long due, Runnable run) {
    }

    private static final class Count {
        UUID player;
        int hits;
        long readyAt = Long.MIN_VALUE;
    }

    private static final PerThreadList<Task> TASKS = new PerThreadList<>();
    private static final Map<Player, Double> SURGE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Player, Long> STORM_UNTIL = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Player, Long> AFTERIMAGE_READY = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<LivingEntity, Count> SENTENCE = Collections.synchronizedMap(new WeakHashMap<>());

    private ArmorAwakenings() {
    }

    public static void registerGearSources() {
        GearPool.registerOffense("storm_step", context -> {
            if (!(context.attacker() instanceof ServerPlayer player) || !ArmorGrowth.ownMelee(context.source(), player, context.target())) {
                return 0D;
            }
            Long until = STORM_UNTIL.get(player);
            if (until == null || now(player) > until || Attunement.fullSetStage(player, ECAttunement.WIND_ARMOR) < ArmorGrowth.stormStage()) {
                return 0D;
            }
            STORM_UNTIL.remove(player);
            return ArmorGrowth.stormBonus() * context.pvpScale();
        });
        GearPool.registerOffense("sentence", context -> {
            if (context.targetClass() != GearCaps.TargetClass.BOSS || !(context.attacker() instanceof ServerPlayer player)) {
                return 0D;
            }
            return sentenceDue(player, context.target(), context.source()) ? ArmorGrowth.sentenceBossPool() : 0D;
        });
    }

    public static double surge(Player player) {
        Double value = SURGE.get(player);
        return value == null ? 0D : value;
    }

    // 只认别的活物打来的：自伤、环境伤害也存的话，站在火里就能攒满
    public static void storeSurge(Player player, DamageSource source, float absorbed) {
        if (player.level().isClientSide() || !(absorbed > 0F) || !Float.isFinite(absorbed) || !livingAttacker(player, source)
                || Attunement.fullSetStage(player, ECAttunement.MHS_ARMOR) < ArmorGrowth.surgeStage()) {
            return;
        }
        double value = Math.min(ArmorGrowth.surgeMax(), surge(player) + absorbed * Math.max(0D, ArmorGrowth.surgeRatio()));
        if (value > 0D) {
            SURGE.put(player, value);
        }
    }

    static void releaseSurge(ServerPlayer player, LivingEntity target, DamageSource source) {
        double value = surge(player);
        if (!(value > 0D) || value < ArmorGrowth.surgeThreshold() || !ArmorGrowth.ownMelee(source, player, target)
                || Attunement.fullSetStage(player, ECAttunement.MHS_ARMOR) < ArmorGrowth.surgeStage()) {
            return;
        }
        SURGE.remove(player);
        float damage = (float) value;
        schedule(player, 0, () -> {
            if (!player.isAlive() || player.isRemoved()) {
                return;
            }
            double radius = ArmorGrowth.surgeRadius();
            for (LivingEntity victim : GearAoe.targets(player, player.position(), radius, ArmorGrowth.surgeMaxTargets())) {
                GearAoe.hit(player, victim, damage);
            }
            fx(player, GearFx.SURGE, player, player.position().add(0D, 0.1D, 0D), (float) radius, ECGearSounds.SURGE);
        });
    }

    public static boolean stormStep(Player player, int setStage) {
        if (!(player instanceof ServerPlayer server) || setStage < ArmorGrowth.stormStage()) {
            return false;
        }
        double radius = ArmorGrowth.stormRadius();
        double push = Math.max(0D, ArmorGrowth.stormKnockback());
        int slow = ArmorGrowth.stormSlowTicks();
        Vec3 feet = player.position();
        for (LivingEntity victim : GearAoe.targets(player, feet, radius, ArmorGrowth.stormMaxTargets())) {
            if (victim instanceof Player) {
                continue;
            }
            if (push > 0D) {
                victim.knockback(push, feet.x - victim.getX(), feet.z - victim.getZ());
                victim.hurtMarked = true;
            }
            if (slow > 0) {
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slow, 0), player);
            }
        }
        int window = ArmorGrowth.stormWindow();
        if (window > 0 && ArmorGrowth.stormBonus() > 0D) {
            STORM_UNTIL.put(player, now(player) + window);
        }
        fx(server, GearFx.STORM_STEP, player, feet.add(0D, 0.05D, 0D), (float) radius, ECGearSounds.STORM_STEP);
        return true;
    }

    public static boolean stormPrimed(Player player) {
        Long until = STORM_UNTIL.get(player);
        return until != null && now(player) <= until;
    }

    public static boolean afterimage(Player player, DamageSource source, float amount) {
        if (!(player instanceof ServerPlayer server) || !(amount > 0F) || !Float.isFinite(amount)
                || !(source.getEntity() instanceof LivingEntity attacker) || attacker == player
                || Attunement.fullSetStage(player, ECAttunement.VOID_ARMOR) < ArmorGrowth.afterimageStage()) {
            return false;
        }
        long now = now(player);
        Long ready = AFTERIMAGE_READY.get(player);
        if (ready != null && now < ready) {
            return false;
        }
        float damage = (float) Math.min(amount * Math.max(0D, ArmorGrowth.afterimageRatio()), ArmorGrowth.afterimageCap());
        if (!(damage > 0F)) {
            return false;
        }
        AFTERIMAGE_READY.put(player, now + ArmorGrowth.afterimageCooldown());
        Vec3 at = player.position();
        ServerLevel level = server.serverLevel();
        fx(server, GearFx.AFTERIMAGE, player, at, 0F, ECGearSounds.AFTERIMAGE);
        schedule(player, ArmorGrowth.afterimageDelay(), () -> {
            if (player.isRemoved() || player.level() != level) {
                return;
            }
            double radius = ArmorGrowth.afterimageRadius();
            int slow = ArmorGrowth.afterimageSlowTicks();
            for (LivingEntity victim : GearAoe.targets(player, at, radius, ArmorGrowth.afterimageMaxTargets())) {
                if (GearAoe.hit(player, victim, damage) && slow > 0 && victim.isAlive()) {
                    victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slow, 1), player);
                }
            }
            if (player.level() instanceof ServerLevel here) {
                S2CGearFxPacket.sendAround(here, GearFx.AFTERIMAGE, null, at.add(0D, 0.9D, 0D), (float) radius);
            }
        });
        return true;
    }

    private static boolean sentenceDue(ServerPlayer player, LivingEntity target, DamageSource source) {
        if (!sentenceEligible(player, target, source)) {
            return false;
        }
        Count count = SENTENCE.get(target);
        int hits = count != null && player.getUUID().equals(count.player) ? count.hits : 0;
        long readyAt = count != null ? count.readyAt : Long.MIN_VALUE;
        return hits + 1 >= ArmorGrowth.sentenceHits() && now(player) >= readyAt;
    }

    private static boolean sentenceEligible(ServerPlayer player, LivingEntity target, DamageSource source) {
        return !(target instanceof Player) && ArmorGrowth.ownHit(source, player, target)
                && Attunement.fullSetStage(player, ECAttunement.INQUISITORIUM_ARMOR) >= ArmorGrowth.sentenceStage()
                && InquisitoriumArmorEvents.isConvicted(player, target);
    }

    static void noteSentenceHit(ServerPlayer player, LivingEntity target, DamageSource source) {
        if (!sentenceEligible(player, target, source)) {
            return;
        }
        long now = now(player);
        Count count = SENTENCE.computeIfAbsent(target, t -> new Count());
        if (!player.getUUID().equals(count.player)) {
            count.player = player.getUUID();
            count.hits = 0;
        }
        if (now < count.readyAt) {
            return;
        }
        count.hits++;
        if (count.hits < ArmorGrowth.sentenceHits()) {
            return;
        }
        count.hits = 0;
        count.readyAt = now + ArmorGrowth.sentenceCooldown();
        Vec3 at = target.position().add(0D, target.getBbHeight() * 0.5D, 0D);
        if (GearCaps.isBoss(target)) {
            fx(player, GearFx.SENTENCE, target, at, 0F, ECGearSounds.SENTENCE);
            return;
        }
        schedule(player, 0, () -> {
            if (player.isRemoved() || !target.isAlive() || target.isRemoved() || target.level() != player.level()) {
                return;
            }
            float amount = (float) Math.min(target.getMaxHealth() * ArmorGrowth.sentencePercent() / 100D, ArmorGrowth.sentenceCap());
            if (!(amount > 0F)) {
                return;
            }
            DamageSource strike = VerdictBladeItem.verdictSource(player);
            GearCombatEvents.capNext(strike, (float) ArmorGrowth.sentenceCap());
            Vec3 motion = target.getDeltaMovement();
            boolean marked = target.hurtMarked;
            ECHurtWindow window = ECHurtWindow.of(target);
            target.invulnerableTime = 0;
            boolean hurt = target.hurt(strike, amount);
            target.setDeltaMovement(motion);
            target.hurtMarked = marked;
            window.restore(target);
            if (hurt) {
                fx(player, GearFx.SENTENCE, target, at, amount, ECGearSounds.SENTENCE);
            }
        });
    }

    public static int sentenceHits(LivingEntity target) {
        Count count = SENTENCE.get(target);
        return count == null ? 0 : count.hits;
    }

    private static boolean livingAttacker(Player player, DamageSource source) {
        return source != null && source.getEntity() instanceof LivingEntity attacker && attacker != player;
    }

    public static boolean overchargePulse(Player player, DamageSource source, float absorbed) {
        if (!(player instanceof ServerPlayer server) || !(absorbed > 0F) || !Float.isFinite(absorbed) || !livingAttacker(player, source)
                || Attunement.fullSetStage(player, ECAttunement.COMPUTER_ARMOR) < ArmorGrowth.pulseStage()) {
            return false;
        }
        float damage = (float) Math.min(absorbed * Math.max(0D, ArmorGrowth.pulseRatio()), ArmorGrowth.pulseCap());
        schedule(player, 0, () -> {
            if (!player.isAlive() || player.isRemoved()) {
                return;
            }
            double radius = ArmorGrowth.pulseRadius();
            int slow = ArmorGrowth.pulseSlowTicks();
            for (LivingEntity victim : GearAoe.targets(player, player.position(), radius, ArmorGrowth.pulseMaxTargets())) {
                if (damage > 0F && GearAoe.hit(player, victim, damage) && slow > 0 && victim.isAlive()) {
                    victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slow, 2), player);
                }
            }
            fx(server, GearFx.OVERCHARGE_PULSE, player, player.position().add(0D, 0.9D, 0D), (float) radius, ECGearSounds.OVERCHARGE_PULSE);
        });
        return true;
    }

    private static void schedule(Player player, int delay, Runnable run) {
        List<Task> tasks = TASKS.mine();
        if (tasks.size() < MAX_TASKS) {
            tasks.add(new Task(now(player) + Math.max(0, delay), run));
        }
    }

    public static int flush(@Nullable MinecraftServer server) {
        if (TASKS.isEmpty()) {
            return 0;
        }
        long now = server != null ? server.getTickCount() : Long.MAX_VALUE;
        List<Task> due = new ArrayList<>();
        for (List<Task> tasks : TASKS.all()) {
            tasks.removeIf(task -> {
                if (task.due() <= now) {
                    due.add(task);
                    return true;
                }
                return false;
            });
        }
        for (Task task : due) {
            task.run().run();
        }
        return due.size();
    }

    public static int flushAllForTest() {
        return flush(null);
    }

    // 只清点名的：GameTest 并行跑，别的测试的状态不能动
    public static void forgetForTest(LivingEntity... entities) {
        for (LivingEntity entity : entities) {
            if (entity instanceof Player player) {
                SURGE.remove(player);
                STORM_UNTIL.remove(player);
                AFTERIMAGE_READY.remove(player);
            }
            SENTENCE.remove(entity);
        }
    }

    private static void fx(ServerPlayer player, GearFx type, @Nullable Entity entity, Vec3 pos, float param, RegistryObject<SoundEvent> sound) {
        if (player.level() instanceof ServerLevel level) {
            S2CGearFxPacket.sendAround(level, type, entity, pos, param);
            ECGearSounds.play(level, pos, sound, SoundSource.PLAYERS, 0.8F, 1F);
        }
    }

    private static long now(Entity entity) {
        MinecraftServer server = entity.getServer();
        return server != null ? server.getTickCount() : entity.level().getGameTime();
    }

    // 类名带模块前缀：同一个包里事件类撞名时 Forge 只调其中一个
    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class ArmorAwakeningEvents {

        private ArmorAwakeningEvents() {
        }

        @SubscribeEvent
        public static void armorAwakeningAbsorbed(MRUShieldAbsorbedEvent event) {
            storeSurge(event.getPlayer(), event.getSource(), event.getAbsorbed());
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void armorAwakeningDamage(LivingDamageEvent event) {
            LivingEntity target = event.getEntity();
            if (target.level().isClientSide() || !ECLandedHit.landed(event) || !(event.getSource().getEntity() instanceof ServerPlayer player)) {
                return;
            }
            releaseSurge(player, target, event.getSource());
            noteSentenceHit(player, target, event.getSource());
        }

        @SubscribeEvent
        public static void armorAwakeningServerTick(TickEvent.ServerTickEvent event) {
            if (event.phase == TickEvent.Phase.END && !TASKS.isEmpty()) {
                flush(event.getServer());
            }
        }

        @SubscribeEvent
        public static void armorAwakeningServerStopping(ServerStoppingEvent event) {
            TASKS.clear();
            SURGE.clear();
            STORM_UNTIL.clear();
            AFTERIMAGE_READY.clear();
            SENTENCE.clear();
        }
    }
}
