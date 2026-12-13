package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.api.IWindAffinityItem;
import com.flameforge.essentialcraft5.api.MRUVision;
import com.flameforge.essentialcraft5.item.armor.ArmorLook;
import com.flameforge.essentialcraft5.item.armor.ECArmorItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 原作靠 1.12 的 ISpecialArmor 按皮革护甲值 / 25 减伤，和原版皮革一样，1.20 直接用原版护甲值。
// 不进 minecraft:trimmable_armor：纹饰按 64×32 的 UV 排，套在 128×64 的模型上会错位。
public class WindMageArmorItem extends ECArmorItem implements IWindAffinityItem {

    // 同原作 WindRelations.getPlayerWindRevModifier：每件 +0.23，基础 0.1，穿齐四件 1.02
    public static final float WIND_AFFINITY = 0.23F;
    public static final ArmorLook LOOK = ArmorLook.modelArmorEC("special/armor/armorec3wind_0", "special/armor/armorec3wind_1");

    public WindMageArmorItem(Type type, Properties properties) {
        super(ArmorMaterials.LEATHER, type, properties, LOOK);
    }

    @Override
    public float getWindAffinity(ItemStack stack, Player player) {
        return WIND_AFFINITY;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.essentialcraft5.wind_mage_armor.affinity", "+" + WIND_AFFINITY)
                .withStyle(ChatFormatting.AQUA));
        if (MRUVision.grantsVision(stack)) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.mru_vision.worn").withStyle(ChatFormatting.DARK_AQUA));
        }
    }
}
