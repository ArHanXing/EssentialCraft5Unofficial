package com.flameforge.essentialcraft5.client.guide;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

// 不碰任何客户端类：GameTest 在专用服上直接拿它测
// GuideMedia 建预览实体和 GameTest 核框下名字都走 merge，建出来的是同一只
public final class EntityPreviewSpec {

    public static final float MIN_SCALE = 0.25F;
    public static final float MAX_SCALE = 2F;
    // 位置、速度、朝向、UUID 会把预览实体挪走或撞上已有实体；乘客、坐骑预览里不建
    static final Set<String> BLOCKED_KEYS = Set.of("Pos", "Motion", "Rotation", "UUID", "Passengers", "Leash", "Dimension");

    private EntityPreviewSpec() {
    }

    public static float clampScale(double scale) {
        if (!Double.isFinite(scale)) {
            return 1F;
        }
        return (float) Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
    }

    public static @Nullable CompoundTag parseNbt(@Nullable String snbt) {
        if (snbt == null || snbt.isBlank()) {
            return null;
        }
        try {
            return TagParser.parseTag(snbt);
        } catch (CommandSyntaxException | RuntimeException e) {
            return null;
        }
    }

    public static CompoundTag sanitized(CompoundTag nbt) {
        CompoundTag copy = nbt.copy();
        for (String key : BLOCKED_KEYS) {
            copy.remove(key);
        }
        return copy;
    }

    // 先存一份完整数据再并进去读回：只写一部分键时别的字段保持原样
    public static void merge(Entity entity, CompoundTag nbt) {
        CompoundTag merged = entity.saveWithoutId(new CompoundTag());
        merged.merge(sanitized(nbt));
        entity.load(merged);
    }

    public static String cacheKey(String id, @Nullable String snbt) {
        return snbt == null || snbt.isBlank() ? id : id + "|" + snbt;
    }
}
