package com.flameforge.essentialcraft5.api;

import com.flameforge.essentialcraft5.util.ECLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 元素水晶：大小和四元素都是 0~100，{@link #mutate} 越界时夹值，不像原作那样整次作废。
 * 别跨 tick 持有返回的对象，水晶被挖掉后就是个死方块实体；要缓存就存坐标，用时再 {@link #at}。
 */
public interface IElementalCrystal {

    /** 大小上限：原作 size &lt; 100 时生长 */
    float MAX_SIZE = 100F;
    float MIN_ELEMENT = 0F;
    float MAX_ELEMENT = 100F;

    /** 序号就是原作的元素编号（0 火、1 水、2 地、3 风），序列化名可以当 NBT 键和翻译键后缀。 */
    enum Element implements StringRepresentable {
        FIRE("fire"),
        WATER("water"),
        EARTH("earth"),
        AIR("air");

        private static final Element[] VALUES = values();

        private final String name;

        Element(String name) {
            this.name = name;
        }

        /** 原作编号 0~3 → 元素；越界返回 null（原作 getElementByNum 返回 -1） */
        @Nullable
        public static Element byIndex(int index) {
            return index >= 0 && index < VALUES.length ? VALUES[index] : null;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    float size();

    float element(Element element);

    default boolean isGrowing() {
        return size() < MAX_SIZE;
    }

    /**
     * 给某个元素加 delta（可以为负），结果夹到 [{@link #MIN_ELEMENT}, {@link #MAX_ELEMENT}]。<b>只在服务端调。</b>
     *
     * @return 实际变化量（夹过以后的，可能是 0）
     */
    float mutate(Element element, float delta);

    /**
     * 实现 {@link #mutate} 用：当前值 current 加 delta 后夹到 [0, 100]，返回实际变化量。
     * 例：current 99、delta 5 → 1；current 1、delta −3 → −1。NaN / 无穷的 delta 当 0。
     */
    static float clampedDelta(float current, float delta) {
        if (!Float.isFinite(delta)) {
            return 0F;
        }
        return Mth.clamp(current + delta, MIN_ELEMENT, MAX_ELEMENT) - current;
    }

    /** pos 处的水晶（只看已完全加载的区块，不触发加载）；不是水晶返回 null */
    @Nullable
    static IElementalCrystal at(Level level, BlockPos pos) {
        return ECLevels.loadedBlockEntity(level, pos) instanceof IElementalCrystal crystal ? crystal : null;
    }

    /** 紧挨着 pos 的水平四格里的水晶，四面都有时取北边（和原作结果相同）。 */
    @Nullable
    static IElementalCrystal adjacent(Level level, BlockPos pos) {
        for (Direction direction : ADJACENT_ORDER) {
            IElementalCrystal crystal = at(level, pos.relative(direction));
            if (crystal != null) {
                return crystal;
            }
        }
        return null;
    }

    List<Direction> ADJACENT_ORDER = List.of(Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST);
}
