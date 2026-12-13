package com.flameforge.essentialcraft5.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.data.ECModifierIds;
import net.minecraft.resources.ResourceLocation;
import com.flameforge.essentialcraft5.gun.RayHitGate;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import com.flameforge.essentialcraft5.util.ECShieldBlocks;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import com.flameforge.essentialcraft5.event.damage.DamageStages;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import com.flameforge.essentialcraft5.event.damage.ECLivingHurtEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// 打玩家每点伤害 5000 剂量（原作的数），自己挨打每点 1000；每下封顶 xi_dose_per_hit，总量只推到 xi_dose_ceiling：不封的话挨十来下就十万剂量、死亡也不清，等于毁号。
// 打怪用固定 id 的一个临时修饰符压最大生命，按本 tick 末真正少掉的生命算（首领常在 LivingDamageEvent 里再夹一次），最低留 1，宠物、坐骑不压；原作每下一个随机 UUID、永久累积。
// 剂量要等 LivingDamageEvent 才生效：混合端把插件的伤害事件发在受伤事件和它之间，被领地、PvP 插件拦下的攻击走不到那里；最后被取消、改成 0、被盾整下挡掉的也不算。
// /kill、掉出世界这类 bypasses_invulnerability 伤害不算；其余按 min(伤害, 生命 + 吸收) 算，超大伤害不会一下给出几十万剂量。只读伤害、不改伤害值，同原作。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class RadiationBaubleEvents {

    public static final int PER_DAMAGE_TARGET = 5000;
    public static final int MAX_TARGET_DOSE_PER_HIT = Radiation.PER_LEVEL;
    public static final int PER_DAMAGE_SELF = 1000;
    // 固定 id：同一只怪只挂这一个，每次取旧值再减
    public static final ResourceLocation XI_MODIFIER = ECModifierIds.XI_RADIATION;
    private static final int MAX_PENDING = 32;

    private record Pending(LivingEntity target, DamageSource source, float amount, long tick, boolean attackerWears, boolean targetWears,
                           ECLivingHurtEvent hurtEvent) {
    }

    /** 一下伤害的两个事件总在同一条线程上先后发，各线程记各自的 */
    private static final ThreadLocal<List<Pending>> PENDING = ThreadLocal.withInitial(ArrayList::new);

    private record Lowering(LivingEntity target, float healthBefore, float dealt) {
    }

    /** 几个世界可能同时往里记；遍历、整批取走时自己持锁 */
    private static final List<Lowering> LOWERINGS = Collections.synchronizedList(new ArrayList<>());
    private static final int MAX_LOWERINGS = 256;

    private RadiationBaubleEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onXiHurt(ECLivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || event.getAmount() <= 0F) {
            return;
        }
        DamageSource source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;   // /kill、掉出世界不给辐射
        }
        Entity attacker = source.getEntity();
        boolean attackerWears = attacker instanceof Player player && attacker != target && wears(player);
        boolean targetWears = target instanceof Player player && wears(player);
        if (!attackerWears && !targetWears) {
            return;
        }
        long now = target.level().getGameTime();
        List<Pending> waiting = PENDING.get();
        if (!waiting.isEmpty()) {
            waiting.removeIf(p -> p.tick() != now);
            if (waiting.size() >= MAX_PENDING) {
                waiting.remove(0);
            }
        }
        waiting.add(new Pending(target, source, countedDamage(event.getAmount(), target.getHealth(), target.getAbsorptionAmount()),
                now, attackerWears, targetWears, event));
    }

    public static float countedDamage(float amount, float health, float absorption) {
        return Math.max(0F, Math.min(amount, Math.max(0F, health) + Math.max(0F, absorption)));
    }

    public static boolean hasPending(LivingEntity target, DamageSource source) {
        for (Pending pending : PENDING.get()) {
            if (pending.target() == target && pending.source() == source) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onXiDamage(LivingDamageEvent.Pre event) {
        List<Pending> waiting = PENDING.get();
        if (waiting.isEmpty()) {
            return;
        }
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        long now = target.level().getGameTime();
        Pending found = null;
        for (int i = waiting.size() - 1; i >= 0; i--) {
            Pending pending = waiting.get(i);
            if (pending.target() == target && pending.source() == source) {
                waiting.remove(i);
                if (pending.tick() == now) {
                    found = pending;
                }
                break;
            }
        }
        // 扣血前的生命要在这里取（queueLowering 记 healthBefore），所以挂 Pre 不挂 Post
        float dealt = DamageStages.afterAbsorption(event);
        if (found == null || RayHitGate.hurtZeroed(found.hurtEvent()) || ECShieldBlocks.fullyShielded(target, source, dealt)) {
            return;
        }
        apply(target, found.amount(), found.attackerWears(), found.targetWears(), dealt);
    }

    public static long targetDose(float counted) {
        return Math.max(0L, Math.min(ECBaubles.Limits.xiDosePerHit(), (long) (counted * (double) PER_DAMAGE_TARGET)));
    }

    public static long ceilingAdd(int current, long add, int ceiling) {
        if (add <= 0L || current >= ceiling) {
            return 0L;
        }
        return Math.min(add, (long) ceiling - Math.max(0, current));
    }

    static long addCapped(Player player, long add) {
        long capped = ceilingAdd(Radiation.get(player), add, ECBaubles.Limits.xiDoseCeiling());
        if (capped > 0L) {
            Radiation.add(player, capped);
        }
        return capped;
    }

    // 不动这一下的伤害；dealt 是要从生命里扣的数，0 表示全被吸收
    static void apply(LivingEntity target, float hurtAmount, boolean attackerWears, boolean targetWears, float dealt) {
        boolean radiation = HoannaHazardsConfig.radiationEnabled();
        if (attackerWears) {
            if (target instanceof Player player) {
                if (radiation) {
                    addCapped(player, targetDose(hurtAmount));
                }
            } else {
                queueLowering(target, dealt);
            }
        }
        if (targetWears && target instanceof Player player && radiation) {
            addCapped(player, (long) (hurtAmount * (double) PER_DAMAGE_SELF));
        }
    }

    static void queueLowering(LivingEntity target, float dealt) {
        if (dealt > 0F && canLowerMaxHealth(target) && LOWERINGS.size() < MAX_LOWERINGS) {
            LOWERINGS.add(new Lowering(target, target.getHealth(), dealt));
        }
    }

    public static boolean hasLowering(LivingEntity target) {
        synchronized (LOWERINGS) {
            for (Lowering lowering : LOWERINGS) {
                if (lowering.target() == target) {
                    return true;
                }
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onXiServerTick(ServerTickEvent.Post event) {
        if (!LOWERINGS.isEmpty()) {
            flushMaxHealth();
        }
    }

    // 上限和生命少同样多，所以生命不会超过新上限
    public static int flushMaxHealth() {
        List<Lowering> batch;
        synchronized (LOWERINGS) {
            batch = new ArrayList<>(LOWERINGS);
            LOWERINGS.clear();
        }
        int lowered = 0;
        for (Lowering lowering : batch) {
            LivingEntity target = lowering.target();
            if (!target.isAlive() || target.isRemoved()) {
                continue;
            }
            float lost = Math.min(lowering.dealt(), lowering.healthBefore() - target.getHealth());
            if (lost > 0F) {
                lowerMaxHealth(target, lost);
                lowered++;
            }
        }
        return lowered;
    }

    // 不用 ECEntityRules.isSpared：它把起了名字的也排除，模组首领常用自定义名字，那样 ξ 就压不动首领了。
    // 装了鞍的单独判：骆驼 isTamed() 恒为真却从不记主人，猪、炽足兽根本不是可驯服的生物。
    public static boolean canLowerMaxHealth(LivingEntity target) {
        return !(target instanceof Player) && !ECEntityRules.isTamed(target) && !(target instanceof Saddleable saddleable && saddleable.isSaddled())
                && !target.hasPassenger(passenger -> passenger instanceof Player);
    }

    // 要在扣血之后调：上限和生命少同样多，生命才不会超过新上限
    // 修饰符不存盘，区块卸载、重进世界后恢复
    public static double lowerMaxHealth(LivingEntity target, float lost) {
        AttributeInstance attribute = target.getAttribute(Attributes.MAX_HEALTH);
        if (attribute == null || !canLowerMaxHealth(target)) {
            return 0D;
        }
        AttributeModifier old = attribute.getModifier(XI_MODIFIER);
        double oldAmount = old == null ? 0D : old.amount();
        if (!(lost > 0F)) {
            return oldAmount;
        }
        if (old != null) {
            attribute.removeModifier(XI_MODIFIER);
        }
        double without = attribute.getValue();
        double amount = xiModifierAmount(oldAmount, lost, without);
        if (amount < 0D) {
            attribute.addTransientModifier(new AttributeModifier(XI_MODIFIER, amount,AttributeModifier.Operation.ADD_VALUE));
        }
        return amount;
    }

    public static double xiModifierAmount(double oldAmount, float damage, double maxHealthWithout) {
        double floor = Math.min(0D, 1D - maxHealthWithout);
        return Math.min(0D, Math.max(floor, oldAmount - damage));
    }

    private static boolean wears(Player player) {
        return !(player instanceof FakePlayer) && CuriosCompat.has(player, ECBaubles.IRRADIATES_ON_HIT);
    }

    @SubscribeEvent
    public static void onXiServerStopped(ServerStoppedEvent event) {
        PENDING.get().clear();
        LOWERINGS.clear();
    }
}
