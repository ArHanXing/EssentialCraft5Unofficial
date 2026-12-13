package com.flameforge.essentialcraft5.item.module.combat;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.PerThreadList;
import com.flameforge.essentialcraft5.item.module.ModuleCache;
import com.flameforge.essentialcraft5.registry.ECCombatModules;
import com.flameforge.essentialcraft5.registry.ECEffects;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

// 反伤不算：那是别人打你、自动打回去的一下，算的话穿宅男全套的人身上就成了谁打他谁吃破甲的光环；反伤的作用域只在那一下的 hurt 里有效，所以在事件当时判。
// 本刻末再看伤害 > 0 才叠：改成 0 的、混合端按 0 发 LivingDamageEvent 的都不叠。
// 伤害是 0 但吃掉了伤害吸收的也算打实：看 LivingDamageEvent.Post 里记的吸收量。
// 同一刻同一名玩家对同一个生物只叠一层，别的模组的武器攻击时附带的那一段和主击是一次攻击。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ShredEvents {

    public static final int MAX_PENDING = 256;
    private static final float ABSORPTION_EPS = 1.0E-4F;

    private record Pending(LivingDamageEvent.Post event, ServerPlayer attacker, LivingEntity target, boolean absorbed) {
    }

    private record HitKey(UUID attacker, LivingEntity target) {
    }

    private static final PerThreadList<Pending> PENDING = new PerThreadList<>();

    private ShredEvents() {
    }

    // 前两项也是破甲效果本身每级扣的量，谁加的破甲都一样
    public static final class Config {

        public record Values(double armorPerLevel, double toughnessPerLevel, int maxLevel, int durationTicks) {
        }

        public static final Values DEFAULTS = new Values(2D, 1D, 5, 100);

        @Nullable
        private static ModConfigSpec.DoubleValue armorPerLevel;
        @Nullable
        private static ModConfigSpec.DoubleValue toughnessPerLevel;
        @Nullable
        private static ModConfigSpec.IntValue maxLevel;
        @Nullable
        private static ModConfigSpec.IntValue durationTicks;
        @Nullable
        private static volatile Values testOverride;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.comment("Shred Module: every hit you land adds a level of Armor Shred to the target.",
                    "削减模块：打实的每一下给目标叠一层破甲").push("shred");
            armorPerLevel = builder.comment("Armor removed per level of Armor Shred (also used by Armor Shred from any other source).",
                            "每层破甲扣的护甲（别的来源加的破甲也按这个算）")
                    .defineInRange("armor_per_level", DEFAULTS.armorPerLevel(), 0D, 20D);
            toughnessPerLevel = builder.comment("Armor toughness removed per level of Armor Shred.", "每层破甲扣的盔甲韧性")
                    .defineInRange("toughness_per_level", DEFAULTS.toughnessPerLevel(), 0D, 20D);
            maxLevel = builder.comment("Highest level the Shred Module stacks Armor Shred to.", "削减模块最多叠到几层")
                    .defineInRange("max_level", DEFAULTS.maxLevel(), 1, 10);
            durationTicks = builder.comment("Ticks before all levels wear off if no new hit lands (refreshed on every hit).",
                            "多少刻（tick）没再叠就全部消失（每打实一下重新计时）")
                    .defineInRange("duration_ticks", DEFAULTS.durationTicks(), 1, 6000);
            builder.pop();
        }

        public static Values values() {
            Values override = testOverride;
            if (override != null) {
                return override;
            }
            if (armorPerLevel == null) {
                return DEFAULTS;
            }
            return new Values(ECConfig.get(armorPerLevel), ECConfig.get(toughnessPerLevel), ECConfig.get(maxLevel), ECConfig.get(durationTicks));
        }

        // 同一段同步代码里设、测、置回
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }

    @SubscribeEvent
    public static void onShredDamage(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) {
            return;
        }
        ServerPlayer attacker = shredder(event.getSource(), target);
        if (attacker == null) {
            return;
        }
        boolean absorbed = event.getReduction(DamageContainer.Reduction.ABSORPTION) > ABSORPTION_EPS;
        List<Pending> pendings = PENDING.mine();
        if ((event.getNewDamage() > 0F || absorbed) && pendings.size() < MAX_PENDING) {
            pendings.add(new Pending(event, attacker, target, absorbed));
        }
    }

    @SubscribeEvent
    public static void onShredServerTick(ServerTickEvent.Post event) {
        if (!PENDING.isEmpty()) {
            flush();
        }
    }

    @SubscribeEvent
    public static void onShredServerStopping(ServerStoppingEvent event) {
        PENDING.clear();
    }

    public static int flush() {
        if (PENDING.isEmpty()) {
            return 0;
        }
        List<Pending> batch = PENDING.drain();
        Set<HitKey> done = new HashSet<>();
        int applied = 0;
        for (Pending pending : batch) {
            HitKey key = new HitKey(pending.attacker().getUUID(), pending.target());
            if (done.contains(key)) {
                continue;
            }
            LivingDamageEvent.Post event = pending.event();
            if (!(event.getNewDamage() > 0F || pending.absorbed()) || !pending.target().isAlive()) {
                continue;
            }
            done.add(key);
            if (shred(pending.target(), pending.attacker())) {
                applied++;
            }
        }
        return applied;
    }

    public static boolean shred(LivingEntity target, @Nullable ServerPlayer attacker) {
        if (!ECEffects.ARMOR_SHRED.isBound()) {
            return false;
        }
        Config.Values cfg = Config.values();
        MobEffectInstance current = target.getEffect(ECEffects.ARMOR_SHRED);
        int top = Math.max(0, cfg.maxLevel() - 1);
        int amplifier = current == null ? 0 : Math.min(current.getAmplifier() + 1, top);
        return target.addEffect(new MobEffectInstance(ECEffects.ARMOR_SHRED, cfg.durationTicks(), amplifier, false, true, true), attacker);
    }

    @Nullable
    private static ServerPlayer shredder(DamageSource source, LivingEntity target) {
        if (source.getEntity() instanceof ServerPlayer player && player != target && ECProtection.isRealPlayer(player)
                && !ECDamageKinds.isReflected(source) && ModuleCache.active(player, ECCombatModules.SHRED)) {
            return player;
        }
        return null;
    }

    public static int pendingCount() {
        return PENDING.size();
    }
}
