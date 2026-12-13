package com.flameforge.essentialcraft5.gun;

import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.item.GunItem;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementFamily;
import com.flameforge.essentialcraft5.item.attunement.GearAoe;
import com.flameforge.essentialcraft5.item.attunement.GearCaps;
import com.flameforge.essentialcraft5.item.attunement.GearGrowthConfig;
import com.flameforge.essentialcraft5.item.attunement.GearStat;
import com.flameforge.essentialcraft5.item.attunement.GearStatSheet;
import com.flameforge.essentialcraft5.network.GearFx;
import com.flameforge.essentialcraft5.network.S2CGearFxPacket;
import com.flameforge.essentialcraft5.registry.ECGearSounds;
import com.flameforge.essentialcraft5.registry.ECGuns;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;

// 增伤和 3 阶护甲穿透走总闸 GearCombatEvents，攒点在 AttunementGains，这里只放枪自己的阶效果。
// 折扣、冷却、过载按开火的这把枪自己的阶算，副手开火也算；攒点、增伤池、弹道累积只认主手，和剑一样。
public final class GunAttunement {

    public static final String KEY_CHARGE = "charge";

    private GunAttunement() {
    }

    public static boolean isAttunedGun(ItemStack stack) {
        AttunementFamily family = AttunementFamily.of(stack);
        return family != null && family.line() == AttunementFamily.Line.GUN;
    }

    public static int stage(ItemStack stack) {
        return isAttunedGun(stack) ? Attunement.stage(stack) : 0;
    }

    // 开火、客户端预判、提示框、MRU 不够的提示都走这里，四处数字才一致
    public static int mruPerShot(ItemStack stack, GunType type, GunStats stats) {
        int base = type.mruPerShot(stats);
        double discount = isAttunedGun(stack) ? GearStatSheet.get(stack, GearStat.MRU_DISCOUNT) : 0D;
        if (base <= 0 || !(discount > 0D)) {
            return base;
        }
        return Math.max(0, (int) Math.round(base * (1D - Math.min(1D, discount))));
    }

    public static int reloadCooldown(ItemStack stack) {
        double cdr = isAttunedGun(stack) ? GearStatSheet.get(stack, GearStat.COOLDOWN) : 0D;
        return GearCaps.reducedCooldown(GunItem.RELOAD_COOLDOWN, cdr);
    }

    public static boolean accumulates(ServerPlayer attacker, DamageSource source) {
        if (!source.is(ECGuns.MRU_RAY) || source.getEntity() != attacker) {
            return false;
        }
        ItemStack main = attacker.getMainHandItem();
        return isAttunedGun(main) && Attunement.stage(main) >= GearGrowthConfig.gunAccumulateStage();
    }

    public static int charge(ItemStack stack) {
        CompoundTag root = StackData.peekOrNull(stack);
        if (root == null || !root.contains(Attunement.TAG, Tag.TAG_COMPOUND)) {
            return 0;
        }
        return Math.max(0, root.getCompound(Attunement.TAG).getInt(KEY_CHARGE));
    }

    public static int chargeMax(ItemStack stack) {
        if (!(stack.getItem() instanceof GunItem gun) || !isAttunedGun(stack) || Attunement.stage(stack) < GearGrowthConfig.overloadStage()) {
            return 0;
        }
        boolean single = gun.type() == GunType.PISTOL || gun.type() == GunType.SNIPER;
        return Math.max(1, single ? GearGrowthConfig.overloadShotsSingle() : GearGrowthConfig.overloadShots());
    }

    public static boolean ready(ItemStack stack) {
        int max = chargeMax(stack);
        return max > 0 && charge(stack) >= max;
    }

    public static void setCharge(ItemStack stack, int charge) {
        int max = chargeMax(stack);
        int value = Math.max(0, max > 0 ? Math.min(max, charge) : charge);
        if (value == 0) {
            if (StackData.peekOrNull(stack, Attunement.TAG) != null) {
                StackData.edit(stack, Attunement.TAG, d -> d.remove(KEY_CHARGE));
            }
            return;
        }
        StackData.edit(stack, Attunement.TAG, d -> d.putInt(KEY_CHARGE, value));
    }

    // ready 要在开火前取，免得这一发刚充满就当场放掉。
    // 不到过载阶的枪以前攒的充能不动，升回来接着用
    public static void afterShot(Player player, ItemStack stack, GunStats stats, boolean ready, RayShot.Result result) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        int max = chargeMax(stack);
        if (max <= 0) {
            return;
        }
        if (ready) {
            burst(level, player, stats, result);
            setCharge(stack, 0);
            return;
        }
        if (result.damaged().isEmpty()) {
            return;
        }
        int charge = Math.min(max, charge(stack) + 1);
        setCharge(stack, charge);
        if (charge >= max) {
            S2CGearFxPacket.sendAround(level, GearFx.OVERLOAD_READY, player, player.position(), max);
            ECGearSounds.play(level, player.position(), ECGearSounds.OVERLOAD_READY, SoundSource.PLAYERS, 0.8F, 1.2F);
            player.displayClientMessage(Component.translatable("message.essentialcraft5.gun.overload_ready").withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
    }

    public static int burst(ServerLevel level, Player player, GunStats stats, RayShot.Result result) {
        List<LivingEntity> damaged = result.damaged();
        Vec3 center = damaged.isEmpty() ? result.to() : damaged.get(0).getBoundingBox().getCenter();
        double radius = GearGrowthConfig.overloadRadius();
        float damage = (float) (stats.damage() * Math.max(0D, GearGrowthConfig.overloadRatio()));
        int hit = 0;
        for (LivingEntity target : GearAoe.targets(player, center, radius, GearGrowthConfig.overloadMaxTargets())) {
            float amount = target instanceof Player ? (float) (damage * GunConfig.playerDamageMultiplier()) : damage;
            if (GearAoe.hit(player, target, amount)) {
                hit++;
            }
        }
        S2CGearFxPacket.sendAround(level, GearFx.OVERLOAD_FIRE, player, center, (float) radius);
        ECGearSounds.play(level, center, ECGearSounds.OVERLOAD_FIRE, SoundSource.PLAYERS, 1F, 1F);
        return hit;
    }
}
