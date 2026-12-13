package com.flameforge.essentialcraft5.api;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 海纳尔环境抗性：玩家对某种海纳尔危害的抵挡，0~1，惩罚按 ×(1 − 抵挡) 结算。
 * 各模块登记 {@link Source}，几个来源取最大、不相加；辐射走 {@link MRUResistance}，不在这里。
 */
public final class HoannaWard {

    /** 日阵露天灼烧 */
    public static final ResourceLocation SUN_ARRAY = EssentialCraft5.id("sun_array");
    /** 地震推人 */
    public static final ResourceLocation QUAKE = EssentialCraft5.id("quake");
    /** 毒雾中毒 */
    public static final ResourceLocation FUME = EssentialCraft5.id("fume");

    /** 一个抵挡来源：这名玩家对这种危害的抵挡（0~1；不管这种危害就返回 0） */
    @FunctionalInterface
    public interface Source {
        double level(Player player, ResourceLocation hazard);
    }

    private static final List<Source> SOURCES = new CopyOnWriteArrayList<>();

    private HoannaWard() {
    }

    /** 登记一个来源（mod 构造期调；同一个对象登记两次只算一次） */
    public static void register(Source source) {
        if (source != null && !SOURCES.contains(source)) {
            SOURCES.add(source);
        }
    }

    /** 这名玩家对这种危害的抵挡：各来源取最大，夹到 0~1；NaN、负数按 0 */
    public static double level(Player player, ResourceLocation hazard) {
        double best = 0D;
        for (Source source : SOURCES) {
            double value = source.level(player, hazard);
            if (value > best) {
                best = value;
            }
        }
        return Math.min(1D, best);
    }

    public static double remaining(Player player, ResourceLocation hazard) {
        return 1D - level(player, hazard);
    }
}
