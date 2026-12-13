package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.api.IElementalCrystal;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 原作 16 个 meta（稀有度 × 4 + 元素）拆成 16 个物品，同一元素四个稀有度同名，照原作靠名字颜色和提示行区分。
// 最大堆叠 16 → 64：原作提取器一格塞到 64，玩家实际能拿到一格 64 个，照 64 才保住原作的产量。
public class EssenceItem extends Item {

    // 下标是原作 meta / 4；也是注册名前缀和翻译键后缀，不能改
    public static final List<String> RARITY_NAMES = List.of("common", "uncommon", "rare", "exceptional");
    /** 原作 getRarity：0 普通、1 罕见、2 稀有、3 卓越（EPIC） */
    private static final Rarity[] RARITIES = {Rarity.COMMON, Rarity.UNCOMMON, Rarity.RARE, Rarity.EPIC};
    /** 原作提示行的颜色码：§f / §e / §b / §d */
    private static final ChatFormatting[] RARITY_COLORS = {
            ChatFormatting.WHITE, ChatFormatting.YELLOW, ChatFormatting.AQUA, ChatFormatting.LIGHT_PURPLE};

    private final IElementalCrystal.Element element;
    private final int rarity;

    public EssenceItem(Properties properties, IElementalCrystal.Element element, int rarity) {
        super(properties.rarity(RARITIES[rarity]));
        this.element = element;
        this.rarity = rarity;
    }

    public IElementalCrystal.Element element() {
        return element;
    }

    public int rarity() {
        return rarity;
    }

    public int legacyMeta() {
        return rarity * 4 + element.ordinal();
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.essentialcraft5.rarity",
                        Component.translatable("tooltip.essentialcraft5.rarity." + RARITY_NAMES.get(rarity))
                                .withStyle(RARITY_COLORS[rarity]))
                .withStyle(ChatFormatting.GRAY));
    }
}
