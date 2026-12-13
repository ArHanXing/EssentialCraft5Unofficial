package com.flameforge.essentialcraft5.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 提示框键是 tooltip.essentialcraft5.<注册名>.desc，写从哪来、拿去干什么
public class MobMaterialItem extends Item {

    private final String tooltipKey;

    public MobMaterialItem(Properties properties, String name) {
        super(properties);
        this.tooltipKey = tooltipKey(name);
    }

    public static String tooltipKey(String name) {
        return "tooltip.essentialcraft5." + name + ".desc";
    }

    // 说法要随配置变的材料覆盖它
    protected String descriptionKey() {
        return tooltipKey;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(descriptionKey()).withStyle(ChatFormatting.GRAY));
    }
}
