package com.flameforge.essentialcraft5.item.attunement;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntSupplier;

// 服务端结算和客户端提示框共用这一份算法，客户端读的是服务端同步来的配置，两边的数对得上。
// 战痕的加成另算、不混进表里，提示框分开写。
public final class GearStatSheet {

    @FunctionalInterface
    public interface Filler {
        void fill(ItemStack stack, int stage, EnumMap<GearStat, Double> out);
    }

    // key 是名字的语言键，key.desc 是说明
    public record Awakening(IntSupplier stage, String key, Function<ItemStack, Object[]> args) {

        public int unlockStage() {
            return stage.getAsInt();
        }
    }

    private static final Map<ResourceLocation, Filler> FILLERS = Collections.synchronizedMap(new LinkedHashMap<>());
    private static final Map<ResourceLocation, List<Awakening>> AWAKENINGS = Collections.synchronizedMap(new LinkedHashMap<>());

    public static final ResourceLocation EMBER_SWORD = EssentialCraft5.id("ember_sword");
    public static final ResourceLocation VERDICT_BLADE = EssentialCraft5.id("verdict_blade");
    public static final ResourceLocation MRU_GUN = EssentialCraft5.id("mru_gun");

    static {
        register(EMBER_SWORD, (stack, stage, out) -> put(out, GearStat.LIFESTEAL, GearGrowthConfig.emberLifesteal(stage)));
        register(VERDICT_BLADE, (stack, stage, out) -> {
            put(out, GearStat.LIFESTEAL, GearGrowthConfig.verdictLifesteal(stage));
            put(out, GearStat.ARMOR_PEN, GearGrowthConfig.verdictArmorPen(stage));
            put(out, GearStat.COOLDOWN, GearGrowthConfig.verdictJudgmentCdr(stage));
            if (stage >= GearGrowthConfig.executeStage()) {
                put(out, GearStat.EXECUTE, GearGrowthConfig.executeBonus());
            }
        });
        register(MRU_GUN, (stack, stage, out) -> {
            put(out, GearStat.MRU_DISCOUNT, GearGrowthConfig.gunMruDiscount(stage));
            put(out, GearStat.ARMOR_PEN, GearGrowthConfig.gunArmorPen(stage));
            put(out, GearStat.COOLDOWN, GearGrowthConfig.gunReloadCdr(stage));
        });
        String prefix = "tooltip." + EssentialCraft5.MODID + ".gear_awakening.";
        registerAwakening(VERDICT_BLADE, new Awakening(GearGrowthConfig::finalVerdictStage, prefix + "final_verdict",
                stack -> new Object[]{AttunementStageLines.seconds(GearGrowthConfig.finalVerdictMarkTicks()),
                        AttunementStageLines.number(GearGrowthConfig.finalVerdictPercent()),
                        AttunementStageLines.number(GearGrowthConfig.finalVerdictCap()),
                        AttunementStageLines.percent(GearGrowthConfig.finalVerdictBossPool())}));
        registerAwakening(EMBER_SWORD, new Awakening(GearGrowthConfig::burstStage, prefix + "element_burst",
                stack -> new Object[]{AttunementStageLines.percent(GearGrowthConfig.burstChance()),
                        AttunementStageLines.number(GearGrowthConfig.burstRadius()),
                        AttunementStageLines.seconds(GearGrowthConfig.burstCooldown())}));
        registerAwakening(MRU_GUN, new Awakening(GearGrowthConfig::overloadStage, prefix + "overload",
                stack -> new Object[]{GearGrowthConfig.overloadShots(), GearGrowthConfig.overloadShotsSingle(),
                        AttunementStageLines.percent(GearGrowthConfig.overloadRatio()),
                        AttunementStageLines.number(GearGrowthConfig.overloadRadius())}));
    }

    private GearStatSheet() {
    }

    public static void register(ResourceLocation family, Filler filler) {
        FILLERS.put(family, filler);
    }

    public static void registerAwakening(ResourceLocation family, Awakening awakening) {
        AWAKENINGS.computeIfAbsent(family, id -> Collections.synchronizedList(new ArrayList<>())).add(awakening);
    }

    public static List<Awakening> awakenings(AttunementFamily family) {
        List<Awakening> list = AWAKENINGS.get(family.id());
        if (list == null) {
            return List.of();
        }
        synchronized (list) {
            return List.copyOf(list);
        }
    }

    private static void put(EnumMap<GearStat, Double> out, GearStat stat, double value) {
        if (value > 0D && Double.isFinite(value)) {
            out.merge(stat, value, Double::sum);
        }
    }

    public static EnumMap<GearStat, Double> of(ItemStack stack) {
        AttunementFamily family = AttunementFamily.of(stack);
        return family == null ? new EnumMap<>(GearStat.class) : at(stack, family, Attunement.stage(stack));
    }

    @Nullable
    public static EnumMap<GearStat, Double> next(ItemStack stack) {
        AttunementFamily family = AttunementFamily.of(stack);
        if (family == null) {
            return null;
        }
        int stage = Attunement.stage(stack);
        return stage >= family.maxStage() ? null : at(stack, family, stage + 1);
    }

    public static EnumMap<GearStat, Double> at(ItemStack stack, AttunementFamily family, int stage) {
        EnumMap<GearStat, Double> out = new EnumMap<>(GearStat.class);
        if (family.kind() == AttunementFamily.Kind.WEAPON && family.line() == AttunementFamily.Line.GUN) {
            put(out, GearStat.DAMAGE, GearGrowthConfig.weaponDamagePerStage() * stage);
        }
        Filler filler = FILLERS.get(family.id());
        if (filler != null) {
            filler.fill(stack, stage, out);
        }
        return out;
    }

    public static double get(ItemStack stack, GearStat stat) {
        Double value = of(stack).get(stat);
        return value == null ? 0D : value;
    }

    public static double scarDamage(ItemStack stack) {
        AttunementFamily family = AttunementFamily.of(stack);
        if (family == null || family.kind() != AttunementFamily.Kind.WEAPON) {
            return 0D;
        }
        return BattleScars.level(stack) * Math.max(0D, GearGrowthConfig.scarWeaponPerLevel());
    }
}
