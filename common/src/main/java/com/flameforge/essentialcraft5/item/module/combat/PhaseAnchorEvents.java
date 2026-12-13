package com.flameforge.essentialcraft5.item.module.combat;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.module.ModuleCache;
import com.flameforge.essentialcraft5.registry.ECCombatModules;
import com.flameforge.essentialcraft5.registry.ECEffects;
import com.flameforge.essentialcraft5.util.ECCombatTags;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Set;

// 扫描和模块平台每秒记账的那一刻错开半秒，读到的是刚扣成的电费；只锚双方都在 combat_ticks 内动过手的玩家，只是一方动过手的不锚。
// 锚定只在没有或快到期时刷新；不困走路、不拽人，也不做瞬移了再拽回来（会打断首领的招式），模组怪自己调 teleportTo 不发事件的拦不住。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class PhaseAnchorEvents {

    public static final int INTERVAL = 20;
    // 模块平台在第 0 刻记账，这里晚半秒
    public static final int PHASE = 10;
    // 比扫描间隔多 2 刻余量
    public static final int REFRESH_BELOW = INTERVAL + 2;

    private static volatile Set<EntityType<?>> testImmune = Set.of();

    private PhaseAnchorEvents() {
    }

    public static final class Config {

        public record Values(int radius, int mruPerSecond, boolean affectPlayers, int combatTicks, int effectTicks) {
        }

        public static final Values DEFAULTS = new Values(16, 200, true, 200, 40);

        @Nullable
        private static ForgeConfigSpec.IntValue radius;
        @Nullable
        private static ForgeConfigSpec.IntValue mruPerSecond;
        @Nullable
        private static ForgeConfigSpec.BooleanValue affectPlayers;
        @Nullable
        private static ForgeConfigSpec.IntValue combatTicks;
        @Nullable
        private static ForgeConfigSpec.IntValue effectTicks;
        @Nullable
        private static volatile Values testOverride;

        private Config() {
        }

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.comment("Phase Anchor Module: hostile mobs around you, and players who recently traded blows with you, cannot teleport away.",
                    "相位锚模块：周围的敌对生物、最近和你互相交过手的玩家传不走").push("phase_anchor");
            radius = builder.comment("Half-size in blocks of the cube around the wearer that is checked once a second.",
                            "以穿戴者为中心、每秒查一次的立方半径（格）")
                    .defineInRange("radius", DEFAULTS.radius(), 1, 32);
            mruPerSecond = builder.comment("MRU per second while the module is on (paid by the module upkeep once a second).",
                            "开着时每秒耗的 MRU（模块每秒统一扣电时一起扣）")
                    .defineInRange("mru_per_second", DEFAULTS.mruPerSecond(), 0, 100_000);
            affectPlayers = builder.comment("Whether players who recently traded blows with the wearer are anchored too.",
                            "是否也锚住最近和穿戴者互相交过手的玩家")
                    .define("affect_players", DEFAULTS.affectPlayers());
            combatTicks = builder.comment("Both players must have had an attack on each other that wasn't stopped (a hit, or one fully blocked by a shield or armor) within this many ticks.",
                            "双方都要在这么多刻（tick）内对对方有过一下没被拦下的攻击（打中了，或者被盾牌、盔甲整下挡掉都算）")
                    .defineInRange("combat_ticks", DEFAULTS.combatTicks(), 20, 1200);
            effectTicks = builder.comment("Ticks of Anchored given each time; must outlast the one-second check.",
                            "每次挂的锚定时长（刻），要比每秒一次的检查长")
                    .defineInRange("effect_ticks", DEFAULTS.effectTicks(), REFRESH_BELOW, 600);
            builder.pop();
        }

        public static Values values() {
            Values override = testOverride;
            if (override != null) {
                return override;
            }
            if (radius == null) {
                return DEFAULTS;
            }
            return new Values(ECConfig.get(radius), ECConfig.get(mruPerSecond), ECConfig.get(affectPlayers), ECConfig.get(combatTicks),
                    ECConfig.get(effectTicks));
        }

        // 同一段同步代码里设、测、置回
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }

    @SubscribeEvent
    public static void onPhaseAnchorPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        if (Math.floorMod(player.tickCount + player.getId(), INTERVAL) != PHASE) {
            return;
        }
        tick(player);
    }

    public static int tick(ServerPlayer owner) {
        if (owner.isSpectator() || !ModuleCache.active(owner, ECCombatModules.PHASE_ANCHOR)) {
            return 0;
        }
        Config.Values cfg = Config.values();
        List<LivingEntity> candidates = owner.level().getEntitiesOfClass(LivingEntity.class, box(owner, cfg), entity -> entity != owner && entity.isAlive());
        return anchor(owner, candidates, owner.server.getTickCount());
    }

    public static int anchor(ServerPlayer owner, Collection<? extends LivingEntity> candidates, int now) {
        if (!ECEffects.ANCHORED.isPresent()) {
            return 0;
        }
        Config.Values cfg = Config.values();
        AABB box = box(owner, cfg);
        int anchored = 0;
        for (LivingEntity entity : candidates) {
            if (entity == owner || !entity.isAlive() || entity.level() != owner.level() || !entity.getBoundingBox().intersects(box)
                    || !shouldAnchor(owner, entity, cfg, now)) {
                continue;
            }
            MobEffectInstance current = entity.getEffect(ECEffects.ANCHORED.get());
            if (current != null && current.getDuration() >= REFRESH_BELOW) {
                continue;
            }
            if (entity.addEffect(new MobEffectInstance(ECEffects.ANCHORED.get(), cfg.effectTicks(), 0, true, true, true), owner)) {
                anchored++;
            }
        }
        return anchored;
    }

    public static boolean shouldAnchor(ServerPlayer owner, LivingEntity entity, Config.Values cfg, int now) {
        if (entity instanceof Player target) {
            return cfg.affectPlayers() && target instanceof ServerPlayer other && ECProtection.isRealPlayer(other)
                    && !other.isSpectator() && !other.isCreative() && owner.canHarmPlayer(other)
                    && ECCombatTags.inMutualCombat(owner, other, now, cfg.combatTicks());
        }
        return entity instanceof Enemy && !ECEntityRules.isSpared(entity) && !isImmune(entity.getType());
    }

    public static boolean isImmune(EntityType<?> type) {
        return type.is(ECCombatModules.ANCHOR_IMMUNE) || (!testImmune.isEmpty() && testImmune.contains(type));
    }

    // 运行中改不了标签，测试拿这个临时加；同一段同步代码里设、测、置回
    public static void setImmuneForTest(Set<EntityType<?>> types) {
        testImmune = Set.copyOf(types);
    }

    private static AABB box(ServerPlayer owner, Config.Values cfg) {
        double size = 2D * cfg.radius() + 1D;
        return AABB.ofSize(owner.position(), size, size, size);
    }
}
