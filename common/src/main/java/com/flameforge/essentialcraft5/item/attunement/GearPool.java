package com.flameforge.essentialcraft5.item.attunement;

import com.flameforge.essentialcraft5.item.ember.InlayEvents;
import com.flameforge.essentialcraft5.item.VerdictBladeItem;
import com.flameforge.essentialcraft5.registry.ECGuns;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

// 每下伤害只问一次：原来写在各自监听器里的副作用留在登记的函数里照做，测试要看分项用返回值。
// 增伤来源返回的数，目标是玩家时已经乘过 pvp_effect_scale，各来源自己乘。
public final class GearPool {

    // amount 是进 NORMAL 时的伤害；weapon 只在真玩家亲手用主手同调武器打实时才有
    public record Context(DamageSource source, @Nullable LivingEntity attacker, LivingEntity target, float amount,
                          @Nullable ItemStack weapon, GearCaps.TargetClass targetClass) {

        public boolean ownWeaponHit() {
            return weapon != null;
        }

        public double pvpScale() {
            return target instanceof Player ? Math.max(0D, AttunementConfig.pvpEffectScale()) : 1D;
        }
    }

    @FunctionalInterface
    public interface Offense {
        double bonus(Context context);
    }

    @FunctionalInterface
    public interface Defense {
        double reduction(Context context);
    }

    public record Breakdown(Map<String, Double> parts, double total) {

        public double part(String id) {
            Double value = parts.get(id);
            return value == null ? 0D : value;
        }
    }

    private static final Map<String, Offense> OFFENSE = Collections.synchronizedMap(new LinkedHashMap<>());
    private static final Map<String, Defense> DEFENSE = Collections.synchronizedMap(new LinkedHashMap<>());

    private GearPool() {
    }

    public static void registerOffense(String id, Offense offense) {
        OFFENSE.put(id, offense);
    }

    public static void registerDefense(String id, Defense defense) {
        DEFENSE.put(id, defense);
    }

    public static void removeOffense(String id) {
        OFFENSE.remove(id);
    }

    public static void removeDefense(String id) {
        DEFENSE.remove(id);
    }

    // 会做各来源的副作用，每下伤害只问一次
    public static Breakdown offense(Context context) {
        Map<String, Double> parts = new LinkedHashMap<>();
        double total = 0D;
        Map<String, Offense> copy;
        synchronized (OFFENSE) {
            copy = new LinkedHashMap<>(OFFENSE);
        }
        for (Map.Entry<String, Offense> entry : copy.entrySet()) {
            double value = entry.getValue().bonus(context);
            if (value > 0D && Double.isFinite(value)) {
                parts.put(entry.getKey(), value);
                total += value;
            }
        }
        return new Breakdown(parts, total);
    }

    public static Breakdown defense(Context context) {
        Map<String, Double> parts = new LinkedHashMap<>();
        double total = 0D;
        Map<String, Defense> copy;
        synchronized (DEFENSE) {
            copy = new LinkedHashMap<>(DEFENSE);
        }
        for (Map.Entry<String, Defense> entry : copy.entrySet()) {
            double value = entry.getValue().reduction(context);
            if (value > 0D && Double.isFinite(value)) {
                parts.put(entry.getKey(), value);
                total += value;
            }
        }
        return new Breakdown(parts, total);
    }

    public static Context context(DamageSource source, LivingEntity target, float amount) {
        LivingEntity attacker = source.getEntity() instanceof LivingEntity living ? living : null;
        return new Context(source, attacker, target, amount, ownWeapon(source, target), GearCaps.targetClass(target));
    }

    /** 这两种伤害的数在别处已经定好了，一律不吃增伤池、不吸血、不引爆罪印：裁断 / 终审的补伤、装备觉醒的范围伤害 */
    public static boolean skipsOffense(DamageSource source) {
        return source.is(VerdictBladeItem.VERDICT) || source.is(GearAoe.GEAR_BURST);
    }

    @Nullable
    public static ItemStack ownWeapon(DamageSource source, LivingEntity target) {
        if (skipsOffense(source) || !(source.getEntity() instanceof ServerPlayer player) || player == target || !ECProtection.isRealPlayer(player)
                || AttunementGains.notOwnHit(source)) {
            return null;
        }
        ItemStack weapon = player.getMainHandItem();
        AttunementFamily family = AttunementFamily.of(weapon);
        if (family == null || family.kind() != AttunementFamily.Kind.WEAPON) {
            return null;
        }
        if (family.line() == AttunementFamily.Line.GUN) {
            return source.is(ECGuns.MRU_RAY) ? weapon : null;
        }
        return source.getDirectEntity() == player && InlayEvents.weaponHit(source, player, weapon) ? weapon : null;
    }

    // 不看主手：同一刻先切快捷栏再出手时，攻击属性还是上一把的，总闸要按身上挂着的修饰符折算
    @Nullable
    public static ServerPlayer ownMelee(DamageSource source, LivingEntity target) {
        if (skipsOffense(source) || !(source.getEntity() instanceof ServerPlayer player) || player == target || !ECProtection.isRealPlayer(player)
                || AttunementGains.notOwnHit(source) || source.is(ECGuns.MRU_RAY) || source.getDirectEntity() != player) {
            return null;
        }
        return InlayEvents.weaponHit(source, player, ItemStack.EMPTY) ? player : null;
    }
}
