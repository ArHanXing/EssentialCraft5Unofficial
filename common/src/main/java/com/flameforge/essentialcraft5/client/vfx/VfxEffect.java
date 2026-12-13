package com.flameforge.essentialcraft5.client.vfx;

import net.minecraft.world.phys.AABB;

public interface VfxEffect {

    /** 推进一刻；返回 false 就移除 */
    boolean tick();

    void render(VfxDraw draw);

    AABB bounds();
}
