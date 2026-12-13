package com.flameforge.essentialcraft5.item.attunement;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import com.flameforge.essentialcraft5.util.ECHurtWindow;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// 伤害源带攻击者、不带直接实体和位置，PvP、队伍、领地、混合端插件都照攻击者管；不进 bypasses_armor，护甲照算。
// 不连锁：不给同调点、不吃增伤池，不会再引出一下范围技；普通目标打之前记下无敌窗口、打完放回，刚挨了主手那一下也吃得到，首领不清无敌帧。
public final class GearAoe {

    public static final ResourceKey<DamageType> GEAR_BURST = ResourceKey.create(Registries.DAMAGE_TYPE, EssentialCraft5.id("gear_burst"));

    private GearAoe() {
    }

    public static DamageSource source(Player attacker) {
        return new DamageSource(ECDamageTypes.holder(attacker.level(), GEAR_BURST), null, attacker);
    }

    public static List<LivingEntity> targets(Player player, Vec3 center, double radius, int max) {
        double r2 = radius * radius;
        boolean players = GearGrowthConfig.aoeHitsPlayers();
        AABB box = new AABB(center, center).inflate(radius);
        List<LivingEntity> found = player.level().getEntitiesOfClass(LivingEntity.class, box, entity -> entity != player && entity.isAlive()
                && !entity.isSpectator() && !entity.isAlliedTo(player) && entity.distanceToSqr(center) <= r2 && eligible(entity, players));
        found.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(center)));
        return found.size() > max ? new ArrayList<>(found.subList(0, Math.max(0, max))) : found;
    }

    private static boolean eligible(LivingEntity entity, boolean players) {
        if (entity instanceof Player) {
            return players;
        }
        if (GearCaps.isBoss(entity)) {
            return !ECEntityRules.isTamed(entity) && !(entity instanceof Mob mob && mob.isLeashed());
        }
        return entity instanceof Enemy && !ECEntityRules.isSpared(entity);
    }

    public static boolean hit(Player player, LivingEntity target, float damage) {
        return hit(player, target, damage, 0F);
    }

    // 封顶登记给这一下新建的伤害源，到 LivingDamageEvent LOWEST 里夹，中间不管谁再乘多少都不超
    public static boolean hit(Player player, LivingEntity target, float damage, float cap) {
        float amount = (float) (damage * Math.max(0D, GearGrowthConfig.aoeScale()));
        if (!(amount > 0F) || !Float.isFinite(amount) || !target.isAlive()) {
            return false;
        }
        DamageSource source = source(player);
        if (cap > 0F) {
            GearCombatEvents.capNext(source, cap);
        }
        if (GearCaps.isBoss(target)) {
            return target.hurt(source, amount);
        }
        Vec3 motion = target.getDeltaMovement();
        boolean marked = target.hurtMarked;
        ECHurtWindow window = ECHurtWindow.of(target);
        target.invulnerableTime = 0;
        boolean hurt = target.hurt(source, amount);
        target.setDeltaMovement(motion);
        target.hurtMarked = marked;
        window.restore(target);
        return hurt;
    }
}
