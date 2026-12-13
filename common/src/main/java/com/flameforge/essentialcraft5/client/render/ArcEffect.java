package com.flameforge.essentialcraft5.client.render;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

// 不引用客户端类、不加 @OnlyIn：GameTest 在专用服上直接测它。
// 原作偏移一路累积，终点会偏出 8 × curve 格、打不到怪，这里两端钉住；原作的 renderTicksExisted 没人加，这里一出现就全画、按 tick 过期。
public final class ArcEffect {

    public static final int TRUNK_SEGMENTS = 8;
    public static final int FORK_SEGMENTS = 4;
    public static final int FORK_VERTEX = 3;
    public static final int BRANCHES = 12;
    // 原作线圈的两种电弧都是 20
    public static final int DEFAULT_LIFETIME = 20;
    public static final int MAX_SEGMENTS = TRUNK_SEGMENTS + FORK_SEGMENTS + BRANCHES * 2;

    public enum Kind {
        TRUNK, FORK, BRANCH
    }

    public record Segment(Vec3 from, Vec3 to, Kind kind) {
    }

    // 预设数值照原作各处 new Lightning(...) 的参数
    public record Style(float curve, float red, float green, float blue, int lifetime, float width) {

        public static final Style COIL_IDLE = new Style(0.1F, 1F, 0.2F, 1F, 20, 1F);
        public static final Style COIL_STRIKE = new Style(0.1F, 1F, 0F, 0.7F, 20, 1F);
        public static final Style COIL_HARDENER = new Style(0.03F, 1F, 0.1F, 0.8F, 40, 0.7F);
        public static final Style REACTOR = new Style(0.2F, 1F, 0.2F, 1F, 21, 1F);

        public Style {
            if (lifetime <= 0) {
                throw new IllegalArgumentException("电弧寿命要大于 0：" + lifetime);
            }
        }

        public Style withLifetime(int ticks) {
            return new Style(curve, red, green, blue, ticks, width);
        }

        public Style withColor(float r, float g, float b) {
            return new Style(curve, r, g, b, lifetime, width);
        }
    }

    private final Vec3 start;
    private final Vec3 end;
    private final Style style;
    private final List<Segment> segments;
    private final AABB bounds;
    private int age;

    public ArcEffect(RandomSource random, Vec3 start, Vec3 end, Style style) {
        this.start = start;
        this.end = end;
        this.style = style;
        this.segments = Collections.unmodifiableList(generate(random, start, end, style.curve()));
        this.bounds = boundsOf(segments, start);
    }

    public Vec3 start() {
        return start;
    }

    public Vec3 end() {
        return end;
    }

    public Style style() {
        return style;
    }

    public List<Segment> segments() {
        return segments;
    }

    public int count(Kind kind) {
        int n = 0;
        for (Segment segment : segments) {
            if (segment.kind() == kind) {
                n++;
            }
        }
        return n;
    }

    public AABB bounds() {
        return bounds;
    }

    public int age() {
        return age;
    }

    public int lifetime() {
        return style.lifetime();
    }

    public boolean isExpired() {
        return age >= style.lifetime();
    }

    public boolean tick() {
        if (age < style.lifetime()) {
            age++;
        }
        return isExpired();
    }

    public float alpha(float partialTick) {
        float lifetime = style.lifetime();
        float t = Math.min(lifetime, age + partialTick);
        float fadeStart = lifetime * 0.75F;
        if (t <= fadeStart) {
            return 1F;
        }
        return Math.max(0F, (lifetime - t) / (lifetime - fadeStart));
    }

    public static void tickAll(Collection<ArcEffect> arcs) {
        arcs.removeIf(ArcEffect::tick);
    }

    private static List<Segment> generate(RandomSource random, Vec3 start, Vec3 end, float curve) {
        List<Segment> result = new ArrayList<>(TRUNK_SEGMENTS + FORK_SEGMENTS + BRANCHES * 2);
        List<Vec3> branchRoots = new ArrayList<>(TRUNK_SEGMENTS + FORK_SEGMENTS);

        List<Vec3> trunk = polyline(random, start, end, TRUNK_SEGMENTS, curve);
        addSegments(result, branchRoots, trunk, Kind.TRUNK);

        List<Vec3> fork = polyline(random, trunk.get(FORK_VERTEX), end, FORK_SEGMENTS, curve * 3F);
        addSegments(result, branchRoots, fork, Kind.FORK);

        double reach = start.distanceTo(end) / 4D;
        for (int i = 0; i < BRANCHES; i++) {
            Vec3 root = branchRoots.get(i);
            int steps = 1 + random.nextInt(2);
            Vec3 tip = root.add(spread(random) * reach, spread(random) * reach, spread(random) * reach);
            addSegments(result, null, polyline(random, root, tip, steps, curve / 2F), Kind.BRANCH);
        }
        return result;
    }

    // 抖动照原作 MathUtils.randomFloat：两个 [0,1) 相减
    private static List<Vec3> polyline(RandomSource random, Vec3 from, Vec3 to, int steps, float curve) {
        List<Vec3> points = new ArrayList<>(steps + 1);
        points.add(from);
        for (int k = 1; k < steps; k++) {
            Vec3 base = from.lerp(to, (double) k / steps);
            points.add(base.add(spread(random) * curve, spread(random) * curve, spread(random) * curve));
        }
        points.add(to);
        return points;
    }

    private static void addSegments(List<Segment> out, List<Vec3> roots, List<Vec3> points, Kind kind) {
        for (int i = 0; i + 1 < points.size(); i++) {
            out.add(new Segment(points.get(i), points.get(i + 1), kind));
            if (roots != null) {
                roots.add(points.get(i));
            }
        }
    }

    private static double spread(RandomSource random) {
        return random.nextFloat() - random.nextFloat();
    }

    // 步骤和随机数取用顺序都和 generate 一一对应，两处要一起改。
    // 不分配，结果写进调用方复用的数组。
    public static int planar(RandomSource random, float x0, float y0, float x1, float y1, float curve, float reach,
                             float[] out, byte[] kinds, int first) {
        return planar(random, x0, y0, x1, y1, curve, reach, BRANCHES, out, kinds, first);
    }

    // 十几像素长的短火花塞满 12 条分叉会成一团毛刺，读不出电弧的样子。
    // branches = 12 时和上面那个完全一样，根和随机数取用顺序都相同。
    public static int planar(RandomSource random, float x0, float y0, float x1, float y1, float curve, float reach, int branches,
                             float[] out, byte[] kinds, int first) {
        int nb = Math.max(0, Math.min(BRANCHES, branches));
        int n = first;
        n = planarPolyline(random, x0, y0, x1, y1, TRUNK_SEGMENTS, curve, Kind.TRUNK, out, kinds, n);
        float fx = out[(first + FORK_VERTEX) * 4];
        float fy = out[(first + FORK_VERTEX) * 4 + 1];
        n = planarPolyline(random, fx, fy, x1, y1, FORK_SEGMENTS, curve * 3F, Kind.FORK, out, kinds, n);
        // 分叉的根：主干 8 段、支流 4 段的起点，按生成顺序正好是前 12 段的起点
        for (int i = 0; i < nb; i++) {
            int root = i * BRANCHES / nb;
            float rx = out[(first + root) * 4];
            float ry = out[(first + root) * 4 + 1];
            int steps = 1 + random.nextInt(2);
            float tx = rx + (random.nextFloat() - random.nextFloat()) * reach;
            float ty = ry + (random.nextFloat() - random.nextFloat()) * reach;
            n = planarPolyline(random, rx, ry, tx, ty, steps, curve / 2F, Kind.BRANCH, out, kinds, n);
        }
        return n - first;
    }

    private static int planarPolyline(RandomSource random, float ax, float ay, float bx, float by, int steps, float curve,
                                      Kind kind, float[] out, byte[] kinds, int n) {
        float px = ax;
        float py = ay;
        for (int k = 1; k <= steps; k++) {
            float qx;
            float qy;
            if (k == steps) {
                qx = bx;
                qy = by;
            } else {
                float t = (float) k / steps;
                qx = ax + (bx - ax) * t + (random.nextFloat() - random.nextFloat()) * curve;
                qy = ay + (by - ay) * t + (random.nextFloat() - random.nextFloat()) * curve;
            }
            int o = n * 4;
            out[o] = px;
            out[o + 1] = py;
            out[o + 2] = qx;
            out[o + 3] = qy;
            kinds[n] = (byte) kind.ordinal();
            n++;
            px = qx;
            py = qy;
        }
        return n;
    }

    private static AABB boundsOf(List<Segment> segments, Vec3 fallback) {
        double minX = fallback.x, minY = fallback.y, minZ = fallback.z;
        double maxX = minX, maxY = minY, maxZ = minZ;
        for (Segment segment : segments) {
            for (Vec3 p : new Vec3[]{segment.from(), segment.to()}) {
                minX = Math.min(minX, p.x);
                minY = Math.min(minY, p.y);
                minZ = Math.min(minZ, p.z);
                maxX = Math.max(maxX, p.x);
                maxY = Math.max(maxY, p.y);
                maxZ = Math.max(maxZ, p.z);
            }
        }
        // 留出条带本身的粗细
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ).inflate(0.1D);
    }
}
