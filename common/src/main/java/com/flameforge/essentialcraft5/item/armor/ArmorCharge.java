package com.flameforge.essentialcraft5.item.armor;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

// 样本用没有射手的箭：各套都挡物理，没有攻击者也不碰 PvP 的限份额和加价。
// 挨打时先扣身上的储存物品和矩阵容量，实际挡得比算出来的多，所以提示框写「约」。
public final class ArmorCharge {

    public static final float SAMPLE_DAMAGE = 20F;
    public static final int NOT_SHIELDED = -1;
    public static final int FREE = Integer.MAX_VALUE;

    public record Total(long stored, long max, int pieces) {

        public static final Total NONE = new Total(0L, 0L, 0);

        public boolean any() {
            return pieces > 0 && max > 0L;
        }

        public float fraction() {
            return max <= 0L ? 0F : (float) Math.max(0D, Math.min(1D, (double) stored / max));
        }

        // 向下取整，差一点没满写 99、不写 100
        public int percent() {
            return max <= 0L ? 0 : (int) Math.max(0L, Math.min(100L, stored * 100L / max));
        }
    }

    private ArmorCharge() {
    }

    public static Total worn(LivingEntity entity) {
        long stored = 0L;
        long max = 0L;
        int pieces = 0;
        for (ArmorItem.Type type : ArmorItem.Type.values()) {
            ItemStack stack = MRUShield.wornPiece(entity, type);
            if (stack == null) {
                continue;
            }
            IMRUHandlerItem handler = stack.getCapability(ECCapabilities.MRU_ITEM).orElse(null);
            if (handler == null) {
                continue;
            }
            stored += Math.max(0, handler.getMRU());
            max += Math.max(0, handler.getMaxMRU());
            pieces++;
        }
        return pieces == 0 ? Total.NONE : new Total(stored, max, pieces);
    }

    @Nullable
    public static DamageSource samplePhysical(Level level) {
        Optional<Holder.Reference<DamageType>> arrow = level.registryAccess().registry(Registries.DAMAGE_TYPE)
                .flatMap(registry -> registry.getHolder(DamageTypes.ARROW));
        return arrow.map(DamageSource::new).orElse(null);
    }

    public static int fullChargeHits(ItemStack stack, DamageSource sample) {
        if (!(stack.getItem() instanceof IMRUShieldArmor armor) || MRUShield.excluded(sample)) {
            return NOT_SHIELDED;
        }
        IMRUShieldArmor.Coverage coverage = armor.coverage(stack, sample);
        if (coverage == null || coverage.extended() || !(coverage.share() > 0D)) {
            return NOT_SHIELDED;
        }
        int max = stack.getCapability(ECCapabilities.MRU_ITEM).map(IMRUHandlerItem::getMaxMRU).orElse(0);
        if (max <= 0) {
            return NOT_SHIELDED;
        }
        int cost = MRUShield.cost(SAMPLE_DAMAGE, coverage.share(), armor.mruPerDamage(stack), coverage.priceMultiplier());
        return cost <= 0 ? FREE : max / cost;
    }
}
