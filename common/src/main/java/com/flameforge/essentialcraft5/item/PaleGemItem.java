package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.blockentity.LeyProjectorBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 顶替钻石、绿宝石靠 EC 内部物品标签 essentialcraft5:diamonds / emeralds，不进任何 forge 共享标签。
// 投影仪开关客户端读的是服务端同步来的值，没连上服务器时按默认值。
public class PaleGemItem extends Item {

    public PaleGemItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.essentialcraft5.pale_gem.substitute").withStyle(ChatFormatting.DARK_GRAY));
        if (ECConfig.get(LeyProjectorBlockEntity.Config.enabled)) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.pale_gem.lens").withStyle(ChatFormatting.GRAY));
        }
    }
}
