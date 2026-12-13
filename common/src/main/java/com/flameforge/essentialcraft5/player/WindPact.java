package com.flameforge.essentialcraft5.player;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.WindAffinity;
import com.flameforge.essentialcraft5.blockentity.PlayerPentacleBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.WindArmorItem;
import com.flameforge.essentialcraft5.item.WindGearEvents;
import com.flameforge.essentialcraft5.item.WindTabletItem;
import com.flameforge.essentialcraft5.registry.ECWindGear;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

// 不扣好感：扣了会影响风之石板门槛的判定。
// 按「这一颗」记账：只有箭把 SKIP_ENTITY 当成加进忽略名单，火球、雪球、药水这些下一刻还贴着人会再发一次事件，
// 所以偏过的那颗一直放行，冷却只在新的一颗来时看、来时扣，不然非箭类第二刻就会在冷却里打中。
// 两端各记一份：箭在客户端也走一遍命中，免得先弹开再被服务端拉回去；客户端没有别人的好感，别的玩家只在服务端算。
public final class WindPact {

    public static final ResourceLocation STEP_STEADFAST = EssentialCraft5.id("guide/wind_mage/steadfast");
    public static final ResourceLocation STEP_DEFLECT = EssentialCraft5.id("guide/wind_mage/deflect");
    public static final String CRITERION = "awarded_by_code";
    public static final int CHECK_INTERVAL = 20;

    private static final DeflectLedger SERVER = new DeflectLedger();
    private static final DeflectLedger CLIENT = new DeflectLedger();

    private WindPact() {
    }

    public static boolean trueNameShown(Player player) {
        return WindTabletItem.attuned(player);
    }

    public static boolean hasSteadfast(Player player) {
        return reached(player, Config.values().steadfastPoints());
    }

    public static boolean hasDeflect(Player player) {
        return reached(player, Config.values().deflectPoints());
    }

    private static boolean reached(Player player, int threshold) {
        return threshold > 0 && !(player instanceof FakePlayer) && WindAffinity.points(player) >= threshold && trueNameShown(player);
    }

    public static boolean resistsKnockback(LivingEntity entity) {
        return entity instanceof Player player && player.isShiftKeyDown() && (hasSteadfast(player) || windSetSteadfast(player));
    }

    public static boolean windSetSteadfast(Player player) {
        return !(player instanceof FakePlayer) && WindArmorItem.fullSetStage(player) >= WindGearEvents.STEADFAST_STAGE;
    }

    // 先看穿没穿齐再读配置：弹射物打中任何玩家都要问一次，绝大多数人没穿这套
    public static int windSetDeflectStage(Player player) {
        if (player instanceof FakePlayer) {
            return -1;
        }
        int stage = WindArmorItem.fullSetStage(player);
        if (stage < 0 || !ECWindGear.Config.values().deflect()) {
            return -1;
        }
        return stage;
    }

    public static int deflectCooldown(Player player) {
        return deflectCooldown(player, windSetDeflectStage(player));
    }

    private static int deflectCooldown(Player player, int stage) {
        int pact = hasDeflect(player) ? Config.values().deflectCooldownTicks() : -1;
        int set = stage >= 0 ? ECWindGear.Config.values().deflectCooldown(stage) : -1;
        return combinedCooldown(pact, set);
    }

    public static int combinedCooldown(int pact, int set) {
        if (pact >= 0 && set >= 0) {
            return Math.min(pact, set) / 2;
        }
        return Math.max(pact, set);
    }

    public static boolean deflects(Projectile projectile, Player target) {
        int stage = windSetDeflectStage(target);
        int cooldown = deflectCooldown(target, stage);
        if (cooldown < 0) {
            return false;
        }
        Entity shooter = projectile.getOwner();
        if (shooter != null && shooter.getUUID().equals(target.getUUID())) {
            return false;
        }
        DeflectLedger ledger = target.level().isClientSide ? CLIENT : SERVER;
        UUID id = target.getUUID();
        Set<UUID> passed = ledger.passed.get(projectile);
        if (passed != null && passed.contains(id)) {
            return true;
        }
        long now = target.level().getGameTime();
        Long last = ledger.lastDeflect.get(id);
        if (last != null && now >= last && now - last < cooldown) {
            return false;
        }
        ledger.lastDeflect.put(id, now);
        ledger.passed.computeIfAbsent(projectile, key -> ConcurrentHashMap.newKeySet()).add(id);
        if (target.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY() + target.getBbHeight() * 0.6D, target.getZ(),
                    6, 0.3D, 0.4D, 0.3D, 0.02D);
            if (stage >= 0) {
                WindGearEvents.onSetDeflected(target, projectile, stage);
            }
        }
        return true;
    }

    public static void checkSteps(ServerPlayer player) {
        if (hasSteadfast(player)) {
            awardOnce(player, STEP_STEADFAST, "message.essentialcraft5.wind_pact.steadfast");
        }
        if (hasDeflect(player)) {
            awardOnce(player, STEP_DEFLECT, "message.essentialcraft5.wind_pact.deflect");
        }
    }

    private static void awardOnce(ServerPlayer player, ResourceLocation id, String message) {
        Advancement advancement = player.server.getAdvancements().getAdvancement(id);
        if (advancement != null && !player.getAdvancements().getOrStartProgress(advancement).isDone()) {
            PlayerPentacleBlockEntity.award(player, id, CRITERION);
            player.sendSystemMessage(Component.translatable(message).withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
        }
    }

    public static long deflectCooldownLeft(Player player) {
        Long last = SERVER.lastDeflect.get(player.getUUID());
        if (last == null) {
            return 0L;
        }
        long left = deflectCooldown(player) - (player.level().getGameTime() - last);
        return Math.max(0L, left);
    }

    public static void forgetForTest(Player player) {
        SERVER.lastDeflect.remove(player.getUUID());
        CLIENT.lastDeflect.remove(player.getUUID());
    }

    private static final class DeflectLedger {
        final Map<Entity, Set<UUID>> passed = Collections.synchronizedMap(new WeakHashMap<>());
        final Map<UUID, Long> lastDeflect = new ConcurrentHashMap<>();
    }

    // 类名带模块前缀：同包里简单类名 + 方法名 + 事件类型撞了会静默失效
    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class WindPactEvents {

        private WindPactEvents() {
        }

        @SubscribeEvent
        public static void pactKnockBack(LivingKnockBackEvent event) {
            if (!event.isCanceled() && resistsKnockback(event.getEntity())) {
                event.setCanceled(true);
            }
        }

        // 排在 LOW，只改还是 DEFAULT 的结果，别的模组已经定了结果或取消了的不碰。
        // 客户端只算本地玩家，只有自己的好感同步过来
        @SubscribeEvent(priority = EventPriority.LOW)
        public static void pactProjectileImpact(ProjectileImpactEvent event) {
            if (event.isCanceled() || event.getImpactResult() != ProjectileImpactEvent.ImpactResult.DEFAULT
                    || !(event.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Player target)) {
                return;
            }
            if (target.level().isClientSide && !target.isLocalPlayer()) {
                return;
            }
            if (deflects(event.getProjectile(), target)) {
                event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
            }
        }

        @SubscribeEvent
        public static void pactPlayerTick(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || event.side != LogicalSide.SERVER
                    || (event.player.tickCount + event.player.getId()) % CHECK_INTERVAL != 0
                    || !(event.player instanceof ServerPlayer player) || player instanceof FakePlayer) {
                return;
            }
            checkSteps(player);
        }

        @SubscribeEvent
        public static void pactLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
            Player player = event.getEntity();
            (player.level().isClientSide ? CLIENT : SERVER).lastDeflect.remove(player.getUUID());
        }
    }

    // GameTest 用 setTestOverrides，不许用 ConfigValue.set
    public static final class Config {

        public record Values(int steadfastPoints, int deflectPoints, int deflectCooldownTicks) {
        }

        public static final Values DEFAULTS = new Values(7000, 12000, 60);

        private static ForgeConfigSpec.IntValue steadfastPoints;
        private static ForgeConfigSpec.IntValue deflectPoints;
        private static ForgeConfigSpec.IntValue deflectCooldownTicks;
        @Nullable
        private static volatile Values testOverride;

        private Config() {
        }

        public static void define(ForgeConfigSpec.Builder builder) {
            // 节名和注释由 ECWind.Config 给（同一节 push 两次，值并在一起）
            builder.push("wind");
            steadfastPoints = builder.comment("Wind relation needed (after the wind's true name is revealed) to stand firm: no knockback while sneaking. 0 = off.",
                            "风之真名显全以后，好感到多少获得「不动如山」（潜行时不被击退）；0 = 关掉")
                    .defineInRange("steadfast_points", DEFAULTS.steadfastPoints(), 0, Integer.MAX_VALUE);
            deflectPoints = builder.comment("Wind relation needed (after the true name) for Wind Deflection: other people's projectiles pass through you, "
                                    + "one every deflect_cooldown_ticks. 0 = off.",
                            "风之真名显全以后，好感到多少获得「风之偏转」（别人的弹射物从身上穿过去，每隔 deflect_cooldown_ticks 一颗）；0 = 关掉")
                    .defineInRange("deflect_points", DEFAULTS.deflectPoints(), 0, Integer.MAX_VALUE);
            deflectCooldownTicks = builder.comment("After deflecting one projectile, new ones hit you normally for this many ticks (20 = 1 second).",
                            "偏开一颗以后，多少刻内新来的弹射物照常命中（20 = 1 秒）")
                    .defineInRange("deflect_cooldown_ticks", DEFAULTS.deflectCooldownTicks(), 0, 1200);
            builder.pop();
        }

        public static Values values() {
            Values override = testOverride;
            if (override != null) {
                return override;
            }
            if (steadfastPoints == null) {
                return DEFAULTS;
            }
            return new Values(ECConfig.get(steadfastPoints), ECConfig.get(deflectPoints), ECConfig.get(deflectCooldownTicks));
        }

        // 同一段同步代码里设、测、置回
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }
}
