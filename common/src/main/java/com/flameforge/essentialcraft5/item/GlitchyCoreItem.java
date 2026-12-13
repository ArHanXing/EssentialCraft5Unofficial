package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.mru.MRUBalance;
import com.flameforge.essentialcraft5.registry.ECInquisitorium;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

// 没有目标平衡值的（创造栏拿的、指令给的）第一次在服务端物品栏里 tick 时补一个随机值
public class GlitchyCoreItem extends Item {

    public static final String TAG_TARGET = "TargetBalance";

    public GlitchyCoreItem(Properties properties) {
        super(properties);
    }

    @Nullable
    public static Float targetBalance(ItemStack stack) {
        if (!(stack.getItem() instanceof GlitchyCoreItem)) {
            return null;
        }
        CompoundTag tag = StackData.peekOrNull(stack);
        if (tag == null || !tag.contains(TAG_TARGET, Tag.TAG_ANY_NUMERIC)) {
            return null;
        }
        return MRUBalance.clamp(tag.getFloat(TAG_TARGET));
    }

    public static void setTargetBalance(ItemStack stack, float balance) {
        StackData.edit(stack, d -> d.putFloat(TAG_TARGET, roundBalance(balance)));
    }

    public static float rollTarget(RandomSource random) {
        ECInquisitorium.Rules.Values values = ECInquisitorium.Rules.values();
        double low = values.balanceMin();
        double high = values.balanceMax();
        return roundBalance((float) (low + random.nextDouble() * (high - low)));
    }

    public static float roundBalance(float balance) {
        return Math.round(MRUBalance.clamp(balance) * 100F) / 100F;
    }

    public static String format(float balance) {
        return String.format(Locale.ROOT, "%.2f", balance);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && targetBalance(stack) == null) {
            setTargetBalance(stack, rollTarget(level.random));
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Float target = targetBalance(stack);
        if (target == null) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.glitchy_core.unknown").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        // 界面上平衡值的字色（纯蓝 0000FF）在提示框的深底上看不清，提示行换成同色系的亮一档
        ChatFormatting color = switch (MRUBalance.kind(target)) {
            case FROZEN -> ChatFormatting.BLUE;
            case PURE -> ChatFormatting.AQUA;
            case CHAOS -> ChatFormatting.RED;
        };
        tooltip.add(Component.translatable("tooltip.essentialcraft5.glitchy_core.target",
                Component.literal(format(target)).withStyle(color)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.essentialcraft5.glitchy_core.usage").withStyle(ChatFormatting.DARK_GRAY));
    }
}
