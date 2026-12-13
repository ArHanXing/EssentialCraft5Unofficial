package com.flameforge.essentialcraft5.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.HoannaWard;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.entity.PoisonFumeEntity;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvents;
import com.flameforge.essentialcraft5.hoanna.event.LeyStorm;
import com.flameforge.essentialcraft5.network.S2CHoannaJoltPacket;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// 日阵每 20 tick 烧一次（原作在 % 20 之后），伤害生效了才着火；不看时间，日阵天一黑就由 HoannaEvents.tick 结束。
// 地震速度走 push + hurtMarked，每 20 tick 至多一次，反作弊不会判移动过快；强震跳不过一格高、摔不伤。
// 日阵抗性不直接把 1 点改小：1 刻后着火那一跳会把差额补上，所以 SUN_WARD_TICKS 内的 on_fire 伤害都乘 1 − 抵挡。
// 毒雾每 10 刻判一次，只缩时长的话人在雾里一直中毒，所以有抵挡时隔开着给，离上次因毒雾中毒不到 200 刻就不给。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class HoannaHazards {

    public static final int CYCLE = Radiation.CYCLE;
    public static final float SUN_DAMAGE = 1F;
    public static final int SUN_FIRE_SECONDS = 10;
    public static final int SUN_HINT_TICKS = 600;
    public static final String SUN_HINT_KEY = "message.essentialcraft5.hoanna_event.sun_array.exposed";
    public static final int SUN_WARD_TICKS = SUN_FIRE_SECONDS * 20 + 20;
    public static final double SMALL_PUSH = 0.15D;
    public static final float STRONG_CHANCE = 0.15F;
    public static final double STRONG_MIN = 0.3D;
    public static final double STRONG_MAX = 0.6D;
    public static final double STRONG_UP_MIN = 0.25D;
    public static final double STRONG_UP_MAX = 0.35D;

    public record Quake(double x, double y, double z, boolean strong) {

        public double horizontal() {
            return Math.sqrt(x * x + z * z);
        }
    }

    private static final Map<UUID, Long> SUN_HINTS = new HashMap<>();
    private static final Map<UUID, SunBurn> SUN_BURNS = new HashMap<>();
    private static final Map<UUID, Long> FUME_POISONED = new ConcurrentHashMap<>();

    private record SunBurn(long time, double ward) {
    }

    private static volatile long testTime = -1L;

    private HoannaHazards() {
    }

    @SubscribeEvent
    public static void onHazardsPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.side == LogicalSide.SERVER
                && event.player instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            Radiation.pulse(player);
            if (player.tickCount % CYCLE == 0) {
                tickPlayer(player);
            }
        }
    }

    // 测试玩家不在世界里，事件不会自己跑，GameTest 直接调
    public static void tickPlayer(ServerPlayer player) {
        if (player instanceof FakePlayer || !player.isAlive()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        boolean inHoanna = ECHoanna.isHoanna(level);
        IPlayerData data = PlayerDataEvents.get(player);
        if (data != null) {
            Radiation.tick(player, data, inHoanna);
        }
        if (!inHoanna) {
            return;
        }
        HoannaEvent event = HoannaEvents.current(level);
        if (event == HoannaEvent.SUN_ARRAY) {
            sunArray(player, level);
        } else if (event == HoannaEvent.EARTHQUAKE) {
            earthquake(player, player.getRandom());
        } else if (event == HoannaEvent.LEY_STORM) {
            LeyStorm.exposure(player, level);
        }
    }

    public static boolean exposedToSky(Level level, Player player) {
        return level.canSeeSky(BlockPos.containing(player.getX(), player.getY() + 2D, player.getZ()));
    }

    public static boolean sunArray(ServerPlayer player, ServerLevel level) {
        if (player.isCreative() || player.isSpectator() || CuriosCompat.has(player, ECBaubles.HOANNA_ATTUNED) || !exposedToSky(level, player)
                || HoannaWard.remaining(player, HoannaWard.SUN_ARRAY) <= 0D) {
            return false;
        }
        long now = level.getGameTime();
        SUN_BURNS.put(player.getUUID(), new SunBurn(now, HoannaWard.level(player, HoannaWard.SUN_ARRAY)));
        Long last = SUN_HINTS.get(player.getUUID());
        if (last == null || now - last >= SUN_HINT_TICKS || now < last) {
            SUN_HINTS.put(player.getUUID(), now);
            player.displayClientMessage(Component.translatable(SUN_HINT_KEY).withStyle(ChatFormatting.GOLD), true);
        }
        if (player.hurt(level.damageSources().onFire(), SUN_DAMAGE)) {
            player.setSecondsOnFire(SUN_FIRE_SECONDS);
            return true;
        }
        return false;
    }

    // HIGH，在护盾之前减；抵挡取被烧那一刻和现在里小的那个，烧完换上更高阶的全套不会全免，脱掉了也不再减
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHazardsSunWard(LivingHurtEvent event) {
        if (SUN_BURNS.isEmpty() || !(event.getEntity() instanceof ServerPlayer player) || !event.getSource().is(DamageTypes.ON_FIRE)) {
            return;
        }
        SunBurn burned = SUN_BURNS.get(player.getUUID());
        if (burned == null || !ECHoanna.isHoanna(player.serverLevel())) {
            return;
        }
        long since = player.serverLevel().getGameTime() - burned.time();
        if (since < 0L || since > SUN_WARD_TICKS) {
            return;
        }
        double ward = Math.min(burned.ward(), HoannaWard.level(player, HoannaWard.SUN_ARRAY));
        if (ward > 0D) {
            event.setAmount((float) (event.getAmount() * Math.max(0D, 1D - ward)));
        }
    }

    public static boolean canBeShaken(Player player) {
        return player.onGround() && !player.isPassenger() && !player.isFallFlying() && !player.getAbilities().flying
                && !player.isCreative() && !player.isSpectator();
    }

    // 随机数用量固定：一次 nextFloat、三次 nextDouble，抵挡和开关不改变随机序列
    public static Quake quakeImpulse(RandomSource random, boolean strongAllowed) {
        boolean strong = random.nextFloat() < STRONG_CHANCE && strongAllowed;
        double a = random.nextDouble();
        double b = random.nextDouble();
        double c = random.nextDouble();
        if (strong) {
            double angle = a * Math.PI * 2D;
            double speed = STRONG_MIN + b * (STRONG_MAX - STRONG_MIN);
            double up = STRONG_UP_MIN + c * (STRONG_UP_MAX - STRONG_UP_MIN);
            return new Quake(Math.cos(angle) * speed, up, Math.sin(angle) * speed, true);
        }
        return new Quake((a * 2D - 1D) * SMALL_PUSH, 0D, (b * 2D - 1D) * SMALL_PUSH, false);
    }

    @Nullable
    public static Quake earthquake(ServerPlayer player, RandomSource random) {
        if (!canBeShaken(player)) {
            return null;
        }
        Quake raw = quakeImpulse(random, !CuriosCompat.has(player, ECBaubles.HOANNA_ATTUNED));
        double scale = Math.max(0D, HoannaWard.remaining(player, HoannaWard.QUAKE));
        Quake quake = new Quake(raw.x() * scale, raw.y() * scale, raw.z() * scale, raw.strong());
        if (scale <= 0D) {
            return quake;
        }
        if (quake.strong()) {
            S2CHoannaJoltPacket.send(player, S2CHoannaJoltPacket.FULL);
        }
        if (HoannaHazardsConfig.earthquakePush()) {
            player.push(quake.x(), quake.y(), quake.z());
            player.hurtMarked = true;
        }
        return quake;
    }

    // 上次因毒雾中毒的时刻按玩家记，几团毒雾叠着也只按这一个计时
    public static boolean fumePoison(Player player, @Nullable Entity fume) {
        double scale = Math.max(0D, HoannaWard.remaining(player, HoannaWard.FUME));
        int ticks = (int) Math.round(PoisonFumeEntity.POISON_TICKS * scale);
        if (ticks <= 0) {
            return false;
        }
        if (scale >= 1D) {
            MobEffectInstance poison = player.getEffect(MobEffects.POISON);
            if (poison == null || poison.getAmplifier() < PoisonFumeEntity.POISON_AMPLIFIER
                    || (!poison.isInfiniteDuration() && poison.getDuration() < PoisonFumeEntity.POISON_REFRESH_BELOW)) {
                return player.addEffect(new MobEffectInstance(MobEffects.POISON, ticks, PoisonFumeEntity.POISON_AMPLIFIER), fume);
            }
            return false;
        }
        long now = now(player);
        Long last = FUME_POISONED.get(player.getUUID());
        if (last != null && now >= last && now - last < PoisonFumeEntity.POISON_TICKS) {
            return false;
        }
        boolean given = player.addEffect(new MobEffectInstance(MobEffects.POISON, ticks, PoisonFumeEntity.POISON_AMPLIFIER), fume);
        if (given) {
            FUME_POISONED.put(player.getUUID(), now);
        }
        return given;
    }

    // 用服务器刻不用 gameTime：各世界的 gameTime 不一样，换维度会错
    private static long now(Player player) {
        long override = testTime;
        if (override >= 0L) {
            return override;
        }
        MinecraftServer server = player.level().getServer();
        return server != null ? server.getTickCount() : player.level().getGameTime();
    }

    // 覆盖值是全局的，同一段同步代码里设、测、置回
    public static void setTestTime(long tick) {
        testTime = tick;
    }

    public static void forgetFumeForTest(Player player) {
        FUME_POISONED.remove(player.getUUID());
    }

    @SubscribeEvent
    public static void onHazardsLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SUN_HINTS.remove(event.getEntity().getUUID());
        SUN_BURNS.remove(event.getEntity().getUUID());
        FUME_POISONED.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onHazardsServerStopped(ServerStoppedEvent event) {
        SUN_HINTS.clear();
        SUN_BURNS.clear();
        FUME_POISONED.clear();
    }
}
