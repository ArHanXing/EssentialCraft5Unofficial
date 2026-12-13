package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.api.IMRUResistanceItem;
import com.flameforge.essentialcraft5.api.MRUResistance;
import com.flameforge.essentialcraft5.api.MRUVision;
import com.flameforge.essentialcraft5.item.armor.ArmorBonus;
import com.flameforge.essentialcraft5.item.armor.ArmorLook;
import com.flameforge.essentialcraft5.item.armor.DyeableECArmorItem;
import com.flameforge.essentialcraft5.item.armor.ECArmorMaterial;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementStageLines;
import com.flameforge.essentialcraft5.registry.ECTags;
import com.flameforge.essentialcraft5.registry.ECWindGear;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 原作 getAttributeModifiers 覆写后没调父类，材质里的护甲值从没生效（实际护甲 0）；这里照给护甲值，数值在 ECWindGear 的材料里。
public class WindArmorItem extends DyeableECArmorItem implements IMRUResistanceItem, AttunementStageLines {

    public static final float MRU_CORRUPTION_RESISTANCE = 0.5F;
    public static final float CORRUPTION_RADIATION_RESISTANCE = 0.75F;
    public static final float HOANNA_RADIATION_RESISTANCE = 0.5F;

    public WindArmorItem(ECArmorMaterial material, Type type, Properties properties, ArmorLook look, ArmorBonus bonus) {
        super(material, type, properties, look, bonus);
    }

    // 按类判断、不看家族标签：数据包往标签里加了别的物品，也不会让别的盔甲凑成全套。
    public static int fullSetStage(LivingEntity entity) {
        int min = Integer.MAX_VALUE;
        for (EquipmentSlot slot : Attunement.ARMOR_SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!(stack.getItem() instanceof WindArmorItem armor) || armor.getEquipmentSlot() != slot) {
                return -1;
            }
            min = Math.min(min, Attunement.stage(stack));
        }
        return min;
    }

    @Override
    public float getResistance(ItemStack stack, MRUResistance.Type type) {
        return switch (type) {
            case MRU_CORRUPTION -> MRU_CORRUPTION_RESISTANCE;
            case CORRUPTION_RADIATION -> CORRUPTION_RADIATION_RESISTANCE;
            case HOANNA_RADIATION -> HOANNA_RADIATION_RESISTANCE;
        };
    }

    // 工作台修理配方、砂轮合并两件会丢掉同调，所以不许修；铁砧两件合修、经验修补照常。
    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (MRUVision.grantsVision(stack)) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.mru_vision.worn").withStyle(ChatFormatting.DARK_AQUA));
        }
        if (getType() == Type.LEGGINGS) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.wind_armor.leggings").withStyle(ChatFormatting.DARK_AQUA));
        }
        setLines(tooltip, Attunement.stage(stack));
    }

    public static void setLines(List<Component> tooltip, int stage) {
        ECWindGear.Config.Values values = ECWindGear.Config.values();
        tooltip.add((stage > 0 ? Component.translatable("tooltip.essentialcraft5.wind_armor.set_stage", stage)
                : Component.translatable("tooltip.essentialcraft5.wind_armor.set")).withStyle(ChatFormatting.GRAY));
        if (values.deflect()) {
            int cooldown = values.deflectCooldown(stage);
            // 间隔填 0 = 每一颗都偏开，写成「每 0 秒有一颗」读不通，换一句
            tooltip.add((cooldown > 0 ? Component.translatable("tooltip.essentialcraft5.wind_armor.set.deflect", seconds(cooldown))
                    : Component.translatable("tooltip.essentialcraft5.wind_armor.set.deflect_all")).withStyle(ChatFormatting.DARK_AQUA));
        }
        int jumps = values.airJumps(stage);
        if (jumps > 0) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.wind_armor.set.air_jump", jumps).withStyle(ChatFormatting.DARK_AQUA));
        }
        if (values.fallDamageMultiplier() < 1D) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.wind_armor.set.fall", percent(values.fallDamageMultiplier()))
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    @Override
    @Nullable
    public Component attunementStageLine(ItemStack stack, int stage) {
        ECWindGear.Config.Values values = ECWindGear.Config.values();
        String prefix = "tooltip.essentialcraft5.attunement.wind_armor.stage_";
        return switch (stage) {
            case 1 -> {
                if (!values.deflect()) {
                    yield Component.translatable(prefix + "1.no_deflect");
                }
                // 间隔填 0 = 每一颗都偏开，同 setLines 换一句
                int cooldown = values.deflectCooldown(1);
                yield cooldown > 0 ? Component.translatable(prefix + "1", seconds(cooldown)) : Component.translatable(prefix + "1.deflect_all");
            }
            case 2 -> {
                int jumps = values.airJumps(2);
                boolean sprint = values.sprintSpeedBonus() > 0D;
                if (jumps > 0 && sprint) {
                    yield Component.translatable(prefix + "2", jumps, percent(values.sprintSpeedBonus()));
                }
                if (jumps > 0) {
                    yield Component.translatable(prefix + "2.jumps", jumps);
                }
                yield sprint ? Component.translatable(prefix + "2.sprint", percent(values.sprintSpeedBonus())) : null;
            }
            case 3 -> {
                if (!values.deflect()) {
                    // 顺风要偏开一颗才给，偏转关了这一阶什么都不加
                    yield null;
                }
                int cooldown = values.deflectCooldown(3);
                String deflect = seconds(cooldown);
                if (values.tailwindTicks() <= 0) {
                    yield cooldown > 0 ? Component.translatable(prefix + "3.no_tailwind", deflect)
                            : Component.translatable(prefix + "3.deflect_all_no_tailwind");
                }
                String tailwind = seconds(values.tailwindTicks());
                String speed = percent(values.tailwindSpeedBonus());
                String attackSpeed = percent(values.tailwindAttackSpeedBonus());
                yield cooldown > 0 ? Component.translatable(prefix + "3", deflect, tailwind, speed, attackSpeed)
                        : Component.translatable(prefix + "3.deflect_all", tailwind, speed, attackSpeed);
            }
            default -> null;
        };
    }

    public static String seconds(int ticks) {
        return ticks % 20 == 0 ? Integer.toString(ticks / 20) : Float.toString(ticks / 20F);
    }

    public static String percent(double multiplier) {
        double value = Math.round(multiplier * 1000D) / 10D;
        return value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
    }
}
