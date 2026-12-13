package com.flameforge.essentialcraft5.block;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.DirectionalPlaceContext;

public enum FacingRule {
    CLICKED_FACE,
    CLICKED_FACE_OPPOSITE,
    // 目前没有使用者，原本给已去掉的执行器
    FACING_PLACER;

    public Direction apply(BlockPlaceContext context) {
        return switch (this) {
            case CLICKED_FACE -> context.getClickedFace();
            case CLICKED_FACE_OPPOSITE -> context.getClickedFace().getOpposite();
            case FACING_PLACER -> context.getPlayer() != null || context instanceof DirectionalPlaceContext
                    ? context.getNearestLookingDirection().getOpposite()
                    : context.getClickedFace();
        };
    }
}
