package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECBossFramework;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import com.flameforge.essentialcraft5.event.damage.ECLivingHurtEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

// 有攻击者的「真伤」武器和普通伤害一样过关、封顶，不给玩家开后门；orbital_strike 一律拒，别人遥控器的谓词可能放行首领
// 生存 / 冒险要在 engageRange 以内才打得动：远处打一下就退开的人，技能落下时已不在名单里，等于白打不挨打
// 拒绝都在 LivingIncomingDamageEvent 里取消，这时混合端的伤害事件还没发，不留副作用
// 非近战在 ECLivingHurtEvent HIGHEST 打折，在护甲和别的模组的加成之前，和全息投影在 hurt 开头除 4 是同一个位置
public final class BossRules {

    private BossRules() {
    }

    public static boolean fighting(Player player) {
        return !player.isCreative() && !player.isSpectator();
    }

    // generic_kill 要这一刻真有人敲了 /kill，fell_out_of_world 要首领真掉到世界底下；
    // 别的代码调 kill() 或拿这两种伤害兜底处决的，照普通的一下夹封顶、扣桶
    public static boolean unblockable(LivingEntity entity, DamageSource source) {
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.getEntity() != null) {
            return false;
        }
        if (source.is(DamageTypes.GENERIC_KILL)) {
            return killCommand;
        }
        return source.is(DamageTypes.FELL_OUT_OF_WORLD) && entity.getY() < entity.level().getMinBuildHeight();
    }

    public static boolean killCommandActive() {
        return killCommand;
    }

    public static void setKillCommandForTest(boolean active) {
        killCommand = active;
    }

    private static boolean killCommand;

    public static boolean isKillCommand(String input) {
        String command = input.startsWith("/") ? input.substring(1) : input;
        command = command.trim();
        return command.equals("kill") || command.startsWith("kill ") || command.startsWith("minecraft:kill") || command.contains(" run kill")
                || command.contains(" run minecraft:kill");
    }

    public static boolean accepts(ECBoss boss, DamageSource source) {
        if (!boss.bossTier().fightersOnly() || unblockable(boss.bossEntity(), source)) {
            return true;
        }
        if (source.is(ECDamageTypes.ORBITAL_STRIKE) || ignoresEnvironment(boss, source)) {
            return false;
        }
        Entity attacker = source.getEntity();
        if (!(attacker instanceof ServerPlayer player) || !ECProtection.isRealPlayer(player) || player.isSpectator()) {
            return false;
        }
        if (player.isCreative()) {
            return true;
        }
        LivingEntity entity = boss.bossEntity();
        return player.level() == entity.level() && player.distanceTo(entity) <= boss.rosterSettings().engageRange();
    }

    public static boolean ignoresEnvironment(ECBoss boss, DamageSource source) {
        if (!boss.bossTier().environmentImmune()) {
            return false;
        }
        return source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING)
                || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.CRAMMING);
    }

    public static float nonMeleeMultiplier(ECBoss boss, DamageSource source) {
        if (!boss.bossTier().fightersOnly() || unblockable(boss.bossEntity(), source) || ECDamageKinds.isMelee(source)) {
            return 1F;
        }
        return (float) ECBossFramework.Config.values().nonMeleeMultiplier();
    }

    public static boolean effectAllowed(ECBoss boss, MobEffectInstance effect) {
        return !boss.bossTier().effectImmune() || effect.getEffect() == MobEffects.GLOWING;
    }

    public static boolean isSkillTarget(ECBoss boss, LivingEntity target) {
        if (!(target instanceof ServerPlayer player) || !player.isAlive() || player.level() != boss.bossEntity().level() || !fighting(player)) {
            return false;
        }
        return boss.bossRoster().contains(player.getUUID());
    }

    // 类名带模块前缀：同一个包里事件类撞名时只会调到其中一个
    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class BossRuleEvents {

        private BossRuleEvents() {
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void bossRuleKillCommand(CommandEvent event) {
            if (!event.isCanceled() && isKillCommand(event.getParseResults().getReader().getString())) {
                killCommand = true;
            }
        }

        // 玩家的指令在两刻之间执行、命令方块在刻中执行，所以刻的前后各清一次
        @SubscribeEvent
        public static void bossRuleKillCommandClearPre(ServerTickEvent.Pre event) {
            killCommand = false;
        }

        @SubscribeEvent
        public static void bossRuleKillCommandClearPost(ServerTickEvent.Post event) {
            killCommand = false;
        }

        // HIGH：在别的模组按伤害做事之前就拦下
        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void bossRuleAttack(LivingIncomingDamageEvent event) {
            if (event.getEntity() instanceof ECBoss boss && !event.getEntity().level().isClientSide && !accepts(boss, event.getSource())) {
                event.setCanceled(true);
            }
        }

        // HIGHEST：在护甲和别的模组的加成之前
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void bossRuleNonMelee(ECLivingHurtEvent event) {
            if (event.getEntity() instanceof ECBoss boss && !event.getEntity().level().isClientSide) {
                float multiplier = nonMeleeMultiplier(boss, event.getSource());
                if (multiplier != 1F) {
                    event.setAmount(event.getAmount() * multiplier);
                }
            }
        }

        @SubscribeEvent
        public static void bossRuleEffect(MobEffectEvent.Applicable event) {
            if (event.getEntity() instanceof ECBoss boss && !effectAllowed(boss, event.getEffectInstance())) {
                event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            }
        }

        @SubscribeEvent
        public static void bossRuleMount(EntityMountEvent event) {
            if (event.isMounting() && event.getEntityMounting() instanceof ECBoss) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void bossRuleFall(LivingFallEvent event) {
            if (event.getEntity() instanceof ECBoss boss && boss.bossTier().environmentImmune()) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void bossRuleKnockback(LivingKnockBackEvent event) {
            if (event.getEntity() instanceof ECBoss boss && boss.bossTier().immovable()) {
                event.setCanceled(true);
            }
        }

        // 不收已取消的：被救回来的不算死
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void bossRuleFighterDeath(LivingDeathEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                BossRoster.forgetFighter(player.getUUID());
            }
        }
    }
}
