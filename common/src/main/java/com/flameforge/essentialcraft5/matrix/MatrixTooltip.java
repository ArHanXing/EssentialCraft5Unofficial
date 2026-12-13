package com.flameforge.essentialcraft5.matrix;

import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.util.NumberText;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

// 只给绑定者本人看：客户端只有自己的玩家数据。别的部分要加行的在注册类的 init() 里 register，两端都会登记。
// 数字的千位分组跟着界面语言走，同研究手册：英文逗号、中文不分组。
public final class MatrixTooltip {

    private static final String GROUP_SEP_KEY = "guide.essentialcraft5.ui.fmt.group_sep";

    @FunctionalInterface
    public interface Line {
        void append(Player viewer, IPlayerData data, List<Component> tooltip);
    }

    private static final List<Line> LINES = new CopyOnWriteArrayList<>();

    private MatrixTooltip() {
    }

    public static void register(Line line) {
        LINES.add(Objects.requireNonNull(line));
    }

    public static void appendSoulStone(Player viewer, IPlayerData data, List<Component> tooltip) {
        int rank = data.getMatrixRank();
        tooltip.add(Component.translatable("tooltip.essentialcraft5.soul_stone.matrix",
                        MatrixRank.rankName(rank).withStyle(ChatFormatting.LIGHT_PURPLE),
                        Component.literal(number(data.getMatrixCodex().size())).withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.DARK_GRAY));
        int cap = MatrixPool.capacity(rank);
        if (cap > 0 || data.getMatrixPool() > 0) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.soul_stone.matrix_pool",
                            Component.literal(number(data.getMatrixPool())).withStyle(ChatFormatting.AQUA),
                            Component.literal(number(cap)).withStyle(ChatFormatting.AQUA))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        if (cap > 0) {
            boolean on = data.isMatrixPoolAbsorb();
            tooltip.add(Component.translatable(on ? "tooltip.essentialcraft5.soul_stone.matrix_absorb_on" : "tooltip.essentialcraft5.soul_stone.matrix_absorb_off",
                            Component.literal(number(MatrixPool.reserveLine(viewer))).withStyle(ChatFormatting.GREEN))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        for (Line line : LINES) {
            line.append(viewer, data, tooltip);
        }
    }

    public static String number(long value) {
        return NumberText.group(Long.toString(value), Language.getInstance().getOrDefault(GROUP_SEP_KEY, ""));
    }
}
