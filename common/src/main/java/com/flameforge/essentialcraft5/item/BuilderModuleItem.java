package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.registry.ECBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.math.BigDecimal;
import java.util.List;

// 提示里的倍率、混铺种数读 general.builder.modules.*，客户端读的是登录时同步过来的服务端配置
public class BuilderModuleItem extends Item {

    private final BuilderModules.Kind kind;

    public BuilderModuleItem(Properties properties, BuilderModules.Kind kind) {
        super(properties);
        this.kind = kind;
    }

    public BuilderModules.Kind kind() {
        return kind;
    }

    @Nullable
    public static BuilderModules.Kind kindOf(ItemStack stack) {
        return stack.getItem() instanceof BuilderModuleItem module ? module.kind : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        ECBuilder.Config.ModuleValues values = ECBuilder.Config.moduleValues();
        String key = "tooltip.essentialcraft5.builder_module." + kind.id();
        Component effect = switch (kind) {
            case RANGE -> Component.translatable(key, number(values.rangeVolume()), number(values.rangeSide()));
            case HASTE -> Component.translatable(key, number(values.hasteCells()));
            case EFFICIENCY -> Component.translatable(key, number(values.efficiencyCost()));
            case REACH -> Component.translatable(key, values.reachBonus());
            case MIX -> Component.translatable(key, ECBuilder.Config.mixMaxKinds());
            default -> Component.translatable(key);
        };
        tooltip.add(effect.copy().withStyle(ChatFormatting.DARK_PURPLE));
        if (kind == BuilderModules.Kind.SALVAGE) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.builder_module.not_paver").withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("tooltip.essentialcraft5.builder_module.install").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    static String number(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
