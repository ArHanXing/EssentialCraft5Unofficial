package com.flameforge.essentialcraft5.dev;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

// 不能只按刻数等：传送到 640 格外时服务端 Can't keep up 落后 2.5 秒，区块还没发过来或没编译就到点拍了，整屏是天空。
// 视距边上的区块服务端不一定发，发了也缺邻居编译不了，不等；区块到了要等下一帧才排进编译，缺邻居时 500 ms 后才重建，所以要连续稳定几刻。
// 每张场景用自己的实例；target、skip 由服务端线程调，test 只在客户端主线程调。
final class ShowroomChunkWait implements Predicate<Minecraft> {

    static final int STABLE_TICKS = 20;
    static final double EYE_TOLERANCE = 3;
    static final int VIEW_MARGIN = 2;

    private final ResourceKey<Level> dimension;
    @Nullable
    private volatile BoundingBox region;
    @Nullable
    private volatile Vec3 eye;
    private volatile boolean skip;
    // 下面三个只在客户端主线程读写
    private int stable;
    private int lastRendered = -1;
    private String state = "镜头还没到位";

    ShowroomChunkWait(ResourceKey<Level> dimension) {
        this.dimension = dimension;
    }

    ShowroomChunkWait(ResourceKey<Level> dimension, Vec3 eye, BoundingBox region) {
        this(dimension);
        target(eye, region);
    }

    // 先写区域再写眼睛：客户端读到眼睛就一定读得到区域
    void target(Vec3 eye, BoundingBox region) {
        this.region = region;
        this.eye = eye;
    }

    void skip() {
        this.skip = true;
    }

    static BoundingBox around(Vec3 eye, Vec3 target, int margin) {
        return new BoundingBox(Mth.floor(Math.min(eye.x, target.x)) - margin, Mth.floor(Math.min(eye.y, target.y)) - margin,
                Mth.floor(Math.min(eye.z, target.z)) - margin, Mth.floor(Math.max(eye.x, target.x)) + margin,
                Mth.floor(Math.max(eye.y, target.y)) + margin, Mth.floor(Math.max(eye.z, target.z)) + margin);
    }

    @Override
    public boolean test(Minecraft mc) {
        if (skip) {
            return true;
        }
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        Vec3 wanted = eye;
        BoundingBox box = region;
        if (level == null || player == null || wanted == null || box == null) {
            return waiting("镜头还没到位");
        }
        if (!level.dimension().equals(dimension)) {
            return waiting("还不在 " + dimension.location());
        }
        if (player.getEyePosition().distanceToSqr(wanted) > EYE_TOLERANCE * EYE_TOLERANCE) {
            return waiting("镜头还没到位（在 " + player.getEyePosition() + "，要到 " + wanted + "）");
        }
        int reach = Math.max(1, mc.options.getEffectiveRenderDistance() - VIEW_MARGIN);
        int centerX = SectionPos.blockToSectionCoord(player.getBlockX());
        int centerZ = SectionPos.blockToSectionCoord(player.getBlockZ());
        int missing = 0;
        for (int cx = SectionPos.blockToSectionCoord(box.minX()) - 1; cx <= SectionPos.blockToSectionCoord(box.maxX()) + 1; cx++) {
            for (int cz = SectionPos.blockToSectionCoord(box.minZ()) - 1; cz <= SectionPos.blockToSectionCoord(box.maxZ()) + 1; cz++) {
                int dx = cx - centerX;
                int dz = cz - centerZ;
                if (dx * dx + dz * dz <= reach * reach && !level.getChunkSource().hasChunk(cx, cz)) {
                    missing++;
                }
            }
        }
        if (missing > 0) {
            return waiting("还差 " + missing + " 个区块没收到");
        }
        if (!mc.levelRenderer.hasRenderedAllSections()) {
            return waiting("网格还在编译");
        }
        int rendered = mc.levelRenderer.countRenderedSections();
        if (rendered == 0 || rendered != lastRendered) {
            lastRendered = rendered;
            stable = 0;
            state = "渲染出 " + rendered + " 个区块段，等它不再变";
            return false;
        }
        stable++;
        state = "稳定 " + stable + " 刻（" + rendered + " 个区块段）";
        return stable >= STABLE_TICKS;
    }

    private boolean waiting(String why) {
        stable = 0;
        lastRendered = -1;
        state = why;
        return false;
    }

    @Override
    public String toString() {
        return state;
    }
}
