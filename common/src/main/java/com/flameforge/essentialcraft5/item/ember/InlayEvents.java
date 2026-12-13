package com.flameforge.essentialcraft5.item.ember;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.data.VanillaStackData;
import com.flameforge.essentialcraft5.item.EmberInlayItem;
import com.flameforge.essentialcraft5.item.ForgedElementalSwordItem;
import com.flameforge.essentialcraft5.item.PerThreadList;
import com.flameforge.essentialcraft5.item.bauble.BaubleEffects;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.registry.ECEmberForge;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import com.flameforge.essentialcraft5.util.ECLandedHit;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.util.StringUtil;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AnvilRepairEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

// 饰品伤害（ν 的连锁、σ 的反弹）和尖刺圆盾的范围伤害也是玩家本人的 playerAttack，但不是武器打的，不算，不然戴 ν 进刷怪塔每杀一只都让连锁打到的十几只各触发一次。
// 放到本刻末（ServerTickEvent.Post）再结算：最终伤害是 0 的不算，混合端里别的模组取消原伤害时照样按 0 发 LivingDamageEvent；引雷也不能套在这一下伤害事件里面打。
// 打实统一由 ECLandedHit 判：伤害 > 0 或打掉了伤害吸收，黄心整下吃掉的一下是 0 也算。
// 同一刻同一名玩家对同一个生物的几段伤害只结算一次（别的模组的武器先附带打一下、主击再落下，那是一次攻击），前一段没打实时后一段顶上。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class InlayEvents {

    public static final int MAX_PENDING = 256;

    private record Pending(LivingDamageEvent.Post event, ServerPlayer attacker, LivingEntity target, EmberInlayItem.Pair pair, ItemStack weapon,
                           boolean absorbed) {
    }

    private record HitKey(UUID attacker, LivingEntity target) {
    }

    private static final PerThreadList<Pending> PENDING = new PerThreadList<>();
    private static final ThreadLocal<int[]> NOT_WEAPON_HIT = ThreadLocal.withInitial(() -> new int[1]);

    private InlayEvents() {
    }

    @SubscribeEvent
    public static void onInlayAnvilUpdate(AnvilUpdateEvent event) {
        ItemStack result = inlayResult(event.getLeft(), event.getRight(), event.getName());
        if (result.isEmpty()) {
            return;
        }
        event.setOutput(result);
        event.setCost(EmberInlayItem.Config.anvilLevels());
        event.setMaterialCost(1);
    }

    public static ItemStack inlayResult(ItemStack left, ItemStack right, @Nullable String name) {
        if (!EmberInlayItem.Config.enabled() || !EmberInlayItem.isInlayable(left)) {
            return ItemStack.EMPTY;
        }
        Optional<EmberInlayItem.Pair> pair = EmberInlayItem.embers(right);
        if (pair.isEmpty() || pair.equals(EmberInlayItem.inlayOf(left))) {
            return ItemStack.EMPTY;
        }
        ItemStack result = left.copy();
        result.setCount(1);
        EmberInlayItem.setInlay(result, pair.get());
        if (name != null && !StringUtil.isBlank(name)) {
            if (!name.equals(left.getHoverName().getString())) {
                VanillaStackData.setCustomName(result, Component.literal(name));
            }
        } else if (VanillaStackData.hasCustomName(left)) {
            VanillaStackData.setCustomName(result, null);
        }
        return result;
    }

    @SubscribeEvent
    public static void onInlayAnvilRepair(AnvilRepairEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && EmberInlayItem.embers(event.getRight()).isPresent()
                && EmberInlayItem.inlayOf(event.getOutput()).isPresent()) {
            awardGuideStep(player);
        }
    }

    public static void awardGuideStep(ServerPlayer player) {
        AdvancementHolder advancement = player.server.getAdvancements().get(ECEmberForge.ADVANCEMENT_EMBER_INLAY);
        if (advancement == null) {
            return;
        }
        AdvancementProgress progress = player.getAdvancements().getOrStartProgress(advancement);
        if (progress.isDone()) {
            return;
        }
        for (String criterion : progress.getRemainingCriteria()) {
            player.getAdvancements().award(advancement, criterion);
        }
    }

    // 不直接借用 BaubleEffects.asBaubleDamage 的标记：ζ / η / ι 照旧要认尖刺圆盾的伤害
    public static boolean notWeaponHit(BooleanSupplier action) {
        int[] depth = NOT_WEAPON_HIT.get();
        depth[0]++;
        try {
            return action.getAsBoolean();
        } finally {
            depth[0]--;
        }
    }

    public static boolean isNotWeaponHit() {
        return NOT_WEAPON_HIT.get()[0] > 0;
    }

    private static boolean notFromWeapon() {
        return BaubleEffects.isBaubleDamage() || isNotWeaponHit();
    }

    @SubscribeEvent
    public static void onInlayDamage(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || !EmberInlayItem.Config.enabled() || notFromWeapon()) {
            return;
        }
        ServerPlayer attacker = attacker(event.getSource());
        if (attacker == null || attacker == target) {
            return;
        }
        Optional<EmberInlayItem.Pair> pair = inlayHit(event.getSource(), attacker);
        if (pair.isEmpty()) {
            return;
        }
        if (!ECLandedHit.landed(event)) {
            return;
        }
        boolean absorbed = ECLandedHit.absorbed(event) > 0F;
        List<Pending> pendings = PENDING.mine();
        if (pendings.size() < MAX_PENDING) {
            pendings.add(new Pending(event, attacker, target, pair.get(), attacker.getMainHandItem(), absorbed));
        }
    }

    private static Optional<EmberInlayItem.Pair> inlayHit(DamageSource source, ServerPlayer attacker) {
        ItemStack weapon = attacker.getMainHandItem();
        Optional<EmberInlayItem.Pair> pair = EmberInlayItem.inlayOf(weapon);
        if (pair.isEmpty() || pair.get().effects().isEmpty() || !weaponHit(source, attacker, weapon)) {
            return Optional.empty();
        }
        return pair;
    }

    @Nullable
    private static ServerPlayer attacker(DamageSource source) {
        Entity entity = source.getEntity();
        return entity instanceof ServerPlayer player && ECProtection.isRealPlayer(player) ? player : null;
    }

    public static boolean weaponHit(DamageSource source, ServerPlayer attacker, ItemStack weapon) {
        Entity direct = source.getDirectEntity();
        if (direct == attacker) {
            return !source.is(DamageTypes.THORNS) && !source.is(DamageTypeTags.IS_PROJECTILE) && !ECDamageKinds.isMagic(source);
        }
        return direct instanceof AbstractArrow arrow && arrow.getOwner() == attacker && weapon.getItem() instanceof ProjectileWeaponItem;
    }

    @SubscribeEvent
    public static void onInlayServerTick(ServerTickEvent.Post event) {
        if (!PENDING.isEmpty()) {
            flush();
        }
    }

    public static int flush() {
        if (PENDING.isEmpty()) {
            return 0;
        }
        List<Pending> batch = PENDING.drain();
        Set<HitKey> done = new HashSet<>();
        int fired = 0;
        for (Pending pending : batch) {
            HitKey key = new HitKey(pending.attacker().getUUID(), pending.target());
            if (done.contains(key)) {
                continue;
            }
            if (resolve(pending)) {
                done.add(key);
                fired++;
            }
        }
        return fired;
    }

    private static boolean resolve(Pending pending) {
        LivingDamageEvent.Post event = pending.event();
        ServerPlayer attacker = pending.attacker();
        if (!(event.getNewDamage() > 0F || pending.absorbed()) || attacker.isRemoved() || !EmberInlayItem.Config.enabled()) {
            return false;
        }
        Set<EmberEffect> effects = pending.pair().effects();
        if (effects.isEmpty() || !MRUDrain.playerUseMRU(attacker, pending.weapon(), EmberInlayItem.Config.mruPerHit())) {
            return false;
        }
        for (EmberEffect effect : effects) {
            ForgedElementalSwordItem.applyEmber(effect, pending.target(), attacker);
        }
        return true;
    }

    public static int pendingCount() {
        return PENDING.size();
    }

    @SubscribeEvent
    public static void onInlayServerStopping(ServerStoppingEvent event) {
        PENDING.clear();
    }
}
