package com.flameforge.essentialcraft5.matrix;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.api.MatrixRanks;
import com.flameforge.essentialcraft5.item.attunement.AttunementConfig;
import com.flameforge.essentialcraft5.item.attunement.GearPool;
import com.flameforge.essentialcraft5.item.bauble.BaubleEffects;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECTags;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

// 相性级只看阶、按当前矩阵属性给，换属性不丢级；暗影投影七阶以下也能用，但暗影相性八阶起才有、直接从 II 开始。
// 增伤、减伤都在 LivingHurtEvent NORMAL：护盾盔甲在 LOW，按减过的数结算；乘法叠加，和矩阵特性、神圣重锤的加成谁先谁后结果一样。
// 对玩家时躁动的增伤乘 pvp_effect_scale；减伤是挨打那人自己的被动，不乘。只认真玩家，只在服务端。
// 玩家看到的叫「相性」，代码、配置沿用 resonance；暗影减伤不减没有攻击者的自伤和 unshieldable 标签里的。
public final class MatrixResonance {

    public static final int NEUTRAL = 0;
    public static final int CHAOS = 1;
    public static final int FROZEN = 2;
    public static final int MAGIC = 3;
    public static final int SHADE = 4;

    public static final int RANK_I = 3;
    public static final int RANK_II = 6;
    public static final int RANK_III = 9;
    public static final int SHADE_RANK = 8;
    public static final int MAX_LEVEL = 3;

    private static final List<String> KEYS = List.of("neutral", "chaos", "frozen", "magic", "shade");

    private MatrixResonance() {
    }

    public static int level(int rank, int type) {
        if (type <= NEUTRAL || type > SHADE) {
            return 0;
        }
        if (type == SHADE) {
            return rank >= RANK_III ? 3 : rank >= SHADE_RANK ? 2 : 0;
        }
        return rank >= RANK_III ? 3 : rank >= RANK_II ? 2 : rank >= RANK_I ? 1 : 0;
    }

    public static int type(@Nullable Player player) {
        IPlayerData data = player == null ? null : PlayerDataEvents.get(player);
        return data == null ? NEUTRAL : data.getMatrixType();
    }

    // 两端都能用：阶和属性随普通同步包发给本人
    public static int level(@Nullable Player player) {
        IPlayerData data = player == null ? null : PlayerDataEvents.get(player);
        return data == null ? 0 : level(data.getMatrixRank(), data.getMatrixType());
    }

    public static int level(@Nullable Player player, int type) {
        IPlayerData data = player == null ? null : PlayerDataEvents.get(player);
        return data == null || data.getMatrixType() != type ? 0 : level(data.getMatrixRank(), type);
    }

    public static String key(int type) {
        return type > NEUTRAL && type < KEYS.size() ? KEYS.get(type) : KEYS.get(NEUTRAL);
    }

    // MRUDrain.playerUseMRU、canAfford 先乘它再扣，护盾扣费（playerUseMRUExact）不乘。每次花 MRU 都调，只读玩家数据和一项配置。
    public static double costMultiplier(Player player) {
        int level = level(player, MAGIC);
        return level <= 0 ? 1D : 1D - MatrixResonanceConfig.magicCostDiscount(level);
    }

    public static double siphonMultiplier(Player player) {
        int level = level(player, MAGIC);
        return 1D + MatrixResonanceConfig.magicSiphonBonus(level);
    }

    public static double traitMultiplier(int level) {
        return MatrixResonanceConfig.traitLevelMultiplier(level);
    }

    // 目标是玩家时多出来的那部分乘 pvpScale
    public static double lensMultiplier(@Nullable LivingEntity shooter, @Nullable LivingEntity target, int lens) {
        if (!(shooter instanceof Player player) || lens <= NEUTRAL || level(player, lens) <= 0) {
            return 1D;
        }
        double extra = MatrixResonanceConfig.sameTypeLensMultiplier() - 1D;
        if (!(extra > 0D)) {
            return 1D;
        }
        return 1D + extra * pvpScale(target);
    }

    public static double pvpScale(@Nullable Entity target) {
        return target instanceof Player ? AttunementConfig.pvpEffectScale() : 1D;
    }

    public static MutableComponent alignmentName(int type) {
        return Component.translatable("matrix_alignment." + EssentialCraft5.MODID + "." + key(type));
    }

    public static MutableComponent alignmentName(int type, int level) {
        return Component.translatable("matrix_alignment." + EssentialCraft5.MODID + ".named", alignmentName(type),
                Component.translatable("enchantment.level." + Math.max(1, Math.min(MAX_LEVEL, level))));
    }

    public static void appendTooltip(Player viewer, IPlayerData data, List<Component> tooltip) {
        int rank = data.getMatrixRank();
        if (rank < RANK_I) {
            return;
        }
        int type = data.getMatrixType();
        int level = level(rank, type);
        if (level > 0) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.soul_stone.alignment",
                            alignmentName(type, level).withStyle(ChatFormatting.LIGHT_PURPLE),
                            Component.translatable("gui.essentialcraft5.matrix_type." + key(type)))
                    .withStyle(ChatFormatting.DARK_GRAY));
            tooltip.add(effectLine(type, level).withStyle(ChatFormatting.DARK_GRAY));
        } else if (type == SHADE) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.soul_stone.alignment_shade_locked", MatrixRank.rankName(SHADE_RANK))
                    .withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.soul_stone.alignment_neutral").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (rank >= MatrixSiphon.RANK) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.soul_stone.siphon",
                    MatrixTooltip.number(MatrixSiphon.cap(viewer)), (int) MatrixSiphon.REACH).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    public static MutableComponent effectLine(int type, int level) {
        String key = "tooltip.essentialcraft5.alignment." + key(type);
        return switch (type) {
            case CHAOS -> Component.translatable(key, percent(MatrixResonanceConfig.chaosDamageBonus(level)));
            case FROZEN -> Component.translatable(key, percent(MatrixResonanceConfig.frozenMeleeReduction(level)),
                    MatrixResonanceConfig.frozenRetaliationTicks(level));
            case MAGIC -> Component.translatable(key, percent(MatrixResonanceConfig.magicCostDiscount(level)),
                    percent(MatrixResonanceConfig.magicSiphonBonus(level)));
            case SHADE -> Component.translatable(key, percent(MatrixResonanceConfig.shadeMagicReduction(level)));
            default -> Component.empty();
        };
    }

    public static String percent(double fraction) {
        return decimal(fraction * 100D);
    }

    public static String decimal(double value) {
        double rounded = Math.round(value * 10D) / 10D;
        return rounded == Math.rint(rounded) ? Long.toString((long) rounded) : String.format(Locale.ROOT, "%.1f", rounded);
    }

    public static double chaosBonus(DamageSource source, LivingEntity target) {
        if (!(source.getEntity() instanceof Player player) || player == target || !ECProtection.isRealPlayer(player)
                || BaubleEffects.isBaubleDamage() || ECDamageKinds.isReflected(source) || !ownHit(source, player)) {
            return 0D;
        }
        int level = level(player, CHAOS);
        return level <= 0 ? 0D : MatrixResonanceConfig.chaosDamageBonus(level) * pvpScale(target);
    }

    private static boolean ownHit(DamageSource source, Player player) {
        if (source.getDirectEntity() == player) {
            return !ECDamageKinds.isMagic(source) && !source.is(DamageTypeTags.IS_PROJECTILE);
        }
        return ECDamageKinds.isProjectile(source);
    }

    // 监守者音爆、守卫者激光这类直接实体是怪本身的无视护甲、魔法伤害，不算近战。
    // 减伤和反冻（item/MatrixTraits）共用这一条，口径一致。
    public static boolean frozenMeleeHit(DamageSource source, LivingEntity victim) {
        Entity attacker = source.getEntity();
        return attacker != null && attacker != victim && ECDamageKinds.isMelee(source) && !ECDamageKinds.isMagic(source)
                && !source.is(DamageTypeTags.BYPASSES_ARMOR) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    public static double frozenReduction(DamageSource source, LivingEntity victim) {
        if (!(victim instanceof Player player) || !ECProtection.isRealPlayer(player) || !frozenMeleeHit(source, victim)) {
            return 0D;
        }
        int level = level(player, FROZEN);
        return level <= 0 ? 0D : MatrixResonanceConfig.frozenMeleeReduction(level);
    }

    public static double shadeReduction(DamageSource source, LivingEntity victim) {
        if (!(victim instanceof Player player) || !ECProtection.isRealPlayer(player) || source.getEntity() == null
                || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(ECTags.UNSHIELDABLE) || !ECDamageKinds.isMagic(source)) {
            return 0D;
        }
        int level = level(player, SHADE);
        return level <= 0 ? 0D : MatrixResonanceConfig.shadeMagicReduction(level);
    }

    // 相加后由 GearCombatEvents 一处乘、过封顶，不在各自的 LivingHurtEvent 里连乘
    public static void registerGearSources() {
        GearPool.registerOffense("chaos", context -> chaosBonus(context.source(), context.target()));
        GearPool.registerDefense("frozen", context -> frozenReduction(context.source(), context.target()));
        GearPool.registerDefense("shade", context -> shadeReduction(context.source(), context.target()));
    }
}
