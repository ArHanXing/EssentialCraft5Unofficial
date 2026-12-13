package com.flameforge.essentialcraft5.client.render.mob;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.resources.ResourceLocation;

// 派生图 <id>_glow、<id>_elite、<id>_<名字> 由 tools/gen/mob_textures.py 从主贴图生成。
// 老的实体（恶魔、全息投影等）贴图平放在 textures/entity/ 下，不走这套约定，也不改。
public final class MobTextures {

    private MobTextures() {
    }

    public static ResourceLocation base(String id) {
        return path(id, id);
    }

    public static ResourceLocation glow(String id) {
        return path(id, id + "_glow");
    }

    public static ResourceLocation elite(String id) {
        return path(id, id + "_elite");
    }

    public static ResourceLocation variant(String id, String name) {
        return path(id, id + "_" + name);
    }

    private static ResourceLocation path(String id, String file) {
        return EssentialCraft5.id("textures/entity/" + id + "/" + file + ".png");
    }
}
