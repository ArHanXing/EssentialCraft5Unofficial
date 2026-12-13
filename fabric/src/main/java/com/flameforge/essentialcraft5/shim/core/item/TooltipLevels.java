package com.flameforge.essentialcraft5.shim.core.item;

import com.google.common.collect.MapMaker;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

import java.util.Map;

public final class TooltipLevels {
    private static final Map<Item.TooltipContext, Level> LEVELS =
            new MapMaker().weakKeys().weakValues().makeMap();

    private TooltipLevels() {
    }

    public static void register(Item.TooltipContext context, Level level) {
        if (level != null && context != Item.TooltipContext.EMPTY) {
            LEVELS.put(context, level);
        }
    }

    public static Level get(Item.TooltipContext context) {
        return LEVELS.get(context);
    }
}
