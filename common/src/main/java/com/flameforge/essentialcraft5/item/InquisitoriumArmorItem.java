package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.api.IMRUResistanceItem;
import com.flameforge.essentialcraft5.api.MRUResistance;
import com.flameforge.essentialcraft5.api.MRUVision;
import com.flameforge.essentialcraft5.item.armor.ArmorBonus;
import com.flameforge.essentialcraft5.item.armor.ArmorLook;
import com.flameforge.essentialcraft5.item.armor.ConfiguredArmorStats;
import com.flameforge.essentialcraft5.item.armor.ECArmorItem;
import com.flameforge.essentialcraft5.item.attunement.ArmorGrowth;
import com.flameforge.essentialcraft5.item.attunement.AttunementConfig;
import com.flameforge.essentialcraft5.item.attunement.AttunementStageLines;
import com.flameforge.essentialcraft5.matrix.MatrixResonance;
import com.flameforge.essentialcraft5.registry.ECInquisitorium;
import com.flameforge.essentialcraft5.registry.ECTags;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

// 原作 getAttributeModifiers 不调父类，护甲属性是 0，盔甲条画 40、实际靠 ISpecialArmor 每件吸收 0.4；这里护甲是真的原版属性。
// 四件都放生命、移速两条修饰符，没有的部位数额 0，热改后脱装不留残余。
public class InquisitoriumArmorItem extends ECArmorItem implements IMRUResistanceItem, AttunementStageLines {

    public static final ArmorLook LOOK = ArmorLook.modelArmorEC("special/armor/armorec3inquisitorium_0", "special/armor/armorec3inquisitorium_1");
    public static final String STATS_KEY = "inquisitorium_armor";

    private final ConfiguredArmorStats stats;

    public InquisitoriumArmorItem(Type type, Properties properties) {
        super(ECInquisitorium.MATERIAL, type, properties, LOOK, ArmorBonus.none());
        this.stats = new ConfiguredArmorStats(type, STATS_KEY, true, ArmorBonus.none());
    }

    public static ConfiguredArmorStats.Piece piece(Type type, ECInquisitorium.Config.Values values) {
        return new ConfiguredArmorStats.Piece(values.armor(), values.toughness(), values.knockbackResistance(),
                type == Type.CHESTPLATE ? values.chestHealth() : 0D,
                type == Type.BOOTS ? values.bootsSpeed() : 0D);
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        if (slot != getEquipmentSlot()) {
            return super.getDefaultAttributeModifiers(slot);
        }
        return stats.modifiers(piece(getType(), ECInquisitorium.Config.values()));
    }

    @Override
    public float getResistance(ItemStack stack, MRUResistance.Type type) {
        return 1F;
    }

    // 原作 setDescription
    public static String descriptionKey(Type type) {
        return switch (type) {
            case HELMET -> "tooltip.essentialcraft5.inquisitorium_helmet";
            case CHESTPLATE -> "tooltip.essentialcraft5.inquisitorium_chestplate";
            case LEGGINGS -> "tooltip.essentialcraft5.inquisitorium_leggings";
            case BOOTS -> "tooltip.essentialcraft5.inquisitorium_boots";
        };
    }

    // 这套的身份就是「不用养」；keep_durability 关掉时照原作掉
    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, T entity, Consumer<T> onBroken) {
        return entity instanceof Player && ECInquisitorium.Config.law().keepDurability() ? 0 : amount;
    }

    // 工作台修理配方、砂轮合并会丢掉同调阶和同调度（每阶要几万 MRU 加一批材料）；老存档里已经掉的耐久照样能进魔力修复器修
    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable(descriptionKey(getType())).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        lawTooltip(tooltip);
        if (MRUVision.grantsVision(stack)) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.mru_vision.worn").withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    // 填 0 关掉的那条不写；定罪那行只要还在定罪就写，1 阶赦罪、2 阶增伤都靠它
    public static void lawTooltip(List<Component> tooltip) {
        ECInquisitorium.Config.Law law = ECInquisitorium.Config.law();
        String prefix = "tooltip.essentialcraft5.inquisitorium_armor.";
        if (law.keepDurability()) {
            tooltip.add(Component.translatable(prefix + "keep_durability").withStyle(ChatFormatting.DARK_PURPLE));
        }
        tooltip.add(Component.translatable(prefix + "fullset").withStyle(ChatFormatting.GRAY));
        // 抗魔、首领减伤、律令的 0 阶数读 general.gear_growth.inquisitorium_armor.*（按阶的列表第 0 项）
        double magic = ArmorGrowth.inqMagicResistance(0);
        double boss = ArmorGrowth.inqBossResistance(0);
        double edict = ArmorGrowth.inqEdict(0);
        if (magic > 0D) {
            tooltip.add(Component.translatable(prefix + "fullset.magic", percent(magic)).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
        if (boss > 0D) {
            tooltip.add(Component.translatable(prefix + "fullset.boss", percent(boss)).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
        if (InquisitoriumArmorEvents.edictCut(edict) > 0) {
            tooltip.add(Component.translatable(prefix + "fullset.edict", percent(edict)).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
        if (law.convictionTicks() > 0 && law.convictionMaxTargets() > 0) {
            String seconds = MatrixResonance.decimal(law.convictionTicks() / 20D);
            if (!(law.convictionBonus() > 0D)) {
                tooltip.add(Component.translatable(prefix + "fullset.conviction.mark_only", seconds, law.convictionMaxTargets())
                        .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
                return;
            }
            tooltip.add(Component.translatable(prefix + "fullset.conviction", seconds, law.convictionMaxTargets(),
                    percent(law.convictionBonus())).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            double scale = Math.max(0D, AttunementConfig.pvpEffectScale());
            if (scale <= 0D) {
                tooltip.add(Component.translatable(prefix + "fullset.conviction.pvp_none").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            } else if (scale != 1D) {
                tooltip.add(Component.translatable(prefix + "fullset.conviction.pvp", percent(law.convictionBonus() * scale))
                        .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            }
        }
    }

    // 数现填，和结算用同一套（InquisitoriumArmorEvents）
    @Override
    public @Nullable Component attunementStageLine(ItemStack stack, int stage) {
        ECInquisitorium.Config.Attuned a = ECInquisitorium.Config.attuned();
        String key = "tooltip.essentialcraft5.attunement.inquisitorium_armor.stage_" + stage;
        String magic = AttunementStageLines.percent(ArmorGrowth.inqMagicResistance(stage));
        String boss = AttunementStageLines.percent(ArmorGrowth.inqBossResistance(stage));
        return switch (stage) {
            case 1 -> Component.translatable(key, magic, AttunementStageLines.percent(ArmorGrowth.inqEdict(stage)),
                    AttunementStageLines.seconds(a.absolutionCooldown()));
            case 2 -> Component.translatable(key, AttunementStageLines.percent(a.convictionBonus()),
                    AttunementStageLines.percent(a.convictionBonus() + a.convictionBossBonus()), magic, boss);
            case 3 -> Component.translatable(key, AttunementStageLines.percent(a.bulwarkThreshold()),
                    AttunementStageLines.percent(1D - a.bulwarkReduction()), magic, boss);
            case 4 -> Component.translatable(key, AttunementStageLines.percent(a.piercingResistance()),
                    AttunementStageLines.percent(a.bulwarkThresholdTop()), AttunementStageLines.percent(1D - a.bulwarkReductionTop()), magic, boss);
            default -> null;
        };
    }

    private static String percent(double fraction) {
        return Math.round(fraction * 100D) + "%";
    }
}
