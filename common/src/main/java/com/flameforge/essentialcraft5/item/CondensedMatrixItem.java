package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.blockentity.EnrichmentControllerBlockEntity;
import com.flameforge.essentialcraft5.mru.MRUBalance;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 提示里的平衡值区间按服务端配置写，客户端读的是同步过来的值
public class CondensedMatrixItem extends Item {

    public static final String TOOLTIP_SOURCE = "tooltip.essentialcraft5.condensed_matrix.source";
    public static final String TOOLTIP_USE = "tooltip.essentialcraft5.condensed_matrix.use";

    public CondensedMatrixItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        EnrichmentControllerBlockEntity.CondenseValues values = EnrichmentControllerBlockEntity.Config.condense();
        tooltip.add(Component.translatable(TOOLTIP_SOURCE, MRUBalance.format((float) values.balanceMin()),
                MRUBalance.format((float) values.balanceMax())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(TOOLTIP_USE).withStyle(ChatFormatting.DARK_PURPLE));
    }
}
