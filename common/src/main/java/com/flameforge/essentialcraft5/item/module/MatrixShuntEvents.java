package com.flameforge.essentialcraft5.item.module;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.gun.RayHitGate;
import com.flameforge.essentialcraft5.item.PerThreadList;
import com.flameforge.essentialcraft5.item.armor.MRUShield;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECSurvivalModules;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import com.flameforge.essentialcraft5.util.ECLandedHit;
import com.flameforge.essentialcraft5.util.ECShieldBlocks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import com.flameforge.essentialcraft5.event.damage.ECLivingHurtEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 记多少按分走的伤害占最大生命的比例换算，同腐化扣血的口径：整合包里生命几百上千，按点数换算几下就到上限。
// Hurt NORMAL 分流、记待记（比 MRUShield 的 LOW 早）；LOWEST 收已取消的，最后被取消或扣到 0 的丢掉：混合端上它们还会发 LivingDamageEvent(0)，丢了两边才一致。
// 剩下的被护盾整下吃掉的照记，不然分流那一半在护盾挡满时一点代价都没有；Post 认出同一下才记，在 Pre 里被压成 0 的、被领地拦下的、盾牌挡满的不记。
// 比例上限 0.9：全部分掉的话 actuallyHurt 直接返回，LivingDamageEvent 不发，矩阵损伤记不上。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class MatrixShuntEvents {

    private static final int MAX_PENDING = 32;

    private record Pending(Player player, DamageSource source, long tick, long matrix, boolean entered) {
    }

    private static final PerThreadList<Pending> PENDING = new PerThreadList<>();

    private MatrixShuntEvents() {
    }

    @SubscribeEvent
    public static void onMatrixShuntHurt(ECLivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        float amount = event.getAmount();
        if (!(amount > 0F) || !Float.isFinite(amount)) {
            return;
        }
        DamageSource source = event.getSource();
        if (!ECDamageKinds.isMagic(source) || !ModuleCache.active(player, ECSurvivalModules.MATRIX_SHUNT)) {
            return;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            return;
        }
        Split split = split(amount, player.getMaxHealth(), CorruptionEffects.matrixRoom(data), SurvivalModuleConfig.shunt());
        if (split.shunted() <= 0F) {
            return;
        }
        // 同一个人、同一个伤害源又来一下：上一条没走到 LivingDamageEvent（被拦下了），作废
        List<Pending> pendings = PENDING.mine();
        pendings.removeIf(pending -> pending.player() == player && pending.source() == source);
        if (pendings.size() >= MAX_PENDING) {
            pendings.remove(0);
        }
        event.setAmount(amount - split.shunted());
        pendings.add(new Pending(player, source, player.level().getGameTime(), split.matrix(), false));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onMatrixShuntHurtSettled(ECLivingHurtEvent event) {
        List<Pending> pendings = PENDING.mine();
        if (pendings.isEmpty() || !(event.isCanceled() || !(event.getAmount() > 0F))) {
            return;
        }
        Player player = event.getEntity() instanceof Player p ? p : null;
        if (player == null) {
            return;
        }
        DamageSource source = event.getSource();
        if (event.isCanceled() && MRUShield.tookWholeHit(player, source)) {
            if (RayHitGate.isBukkitHybrid()) {
                return;
            }
            Pending pending = take(player, source);
            IPlayerData data = PlayerDataEvents.get(player);
            if (pending != null && pending.tick() == player.level().getGameTime() && data != null) {
                CorruptionEffects.addMatrixDamage(data, pending.matrix());
            }
            return;
        }
        pendings.removeIf(pending -> pending.player() == player && pending.source() == source);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMatrixShuntDamageEnter(LivingDamageEvent.Pre event) {
        List<Pending> pendings = PENDING.mine();
        if (pendings.isEmpty() || !(event.getNewDamage() > 0F)) {
            return;
        }
        for (int i = 0; i < pendings.size(); i++) {
            Pending pending = pendings.get(i);
            if (pending.player() == event.getEntity() && pending.source() == event.getSource()) {
                pendings.set(i, new Pending(pending.player(), pending.source(), pending.tick(), pending.matrix(), true));
                return;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onMatrixShuntDamage(LivingDamageEvent.Post event) {
        if (PENDING.mine().isEmpty() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Pending pending = take(player, event.getSource());
        if (pending == null || pending.tick() != player.level().getGameTime()
                || (pending.entered() && !ECLandedHit.landed(event))
                || ECShieldBlocks.fullyShielded(player, event.getSource(), event.getNewDamage())) {
            return;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        if (data != null) {
            CorruptionEffects.addMatrixDamage(data, pending.matrix());
        }
    }

    @Nullable
    private static Pending take(Player player, DamageSource source) {
        List<Pending> pendings = PENDING.mine();
        for (int i = 0; i < pendings.size(); i++) {
            Pending pending = pendings.get(i);
            if (pending.player() == player && pending.source() == source) {
                pendings.remove(i);
                return pending;
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void onMatrixShuntServerTick(ServerTickEvent.Post event) {
        if (!PENDING.isEmpty()) {
            PENDING.clear();
        }
    }

    @SubscribeEvent
    public static void onMatrixShuntServerStopping(ServerStoppingEvent event) {
        PENDING.clear();
    }

    public record Split(float shunted, long matrix) {
    }

    /** 最大生命不是有限正数时（别的模组把属性弄坏了）按原版 20 点算 */
    public static final float FALLBACK_MAX_HEALTH = 20F;

    public static Split split(float amount, float maxHealth, int room, SurvivalModuleConfig.Shunt cfg) {
        double ratio = Math.max(0D, Math.min(SurvivalModuleConfig.MAX_SHUNT_RATIO, cfg.ratio()));
        double want = amount * ratio;
        if (!(want > 0D) || room <= 0) {
            return new Split(0F, 0L);
        }
        int perMax = Math.max(0, cfg.matrixPerMaxHealth());
        if (perMax == 0) {
            return new Split((float) want, 0L);
        }
        double max = maxHealth > 0F && Float.isFinite(maxHealth) ? maxHealth : FALLBACK_MAX_HEALTH;
        double perDamage = perMax / max;
        double shunted = Math.min(want, room / perDamage);
        long matrix = Math.min(room, (long) Math.ceil(shunted * perDamage - 1.0E-6D));
        return matrix <= 0L ? new Split(0F, 0L) : new Split((float) shunted, matrix);
    }

    public static boolean hasPendingForTest(Player player) {
        for (Pending pending : PENDING.mine()) {
            if (pending.player() == player) {
                return true;
            }
        }
        return false;
    }
}
