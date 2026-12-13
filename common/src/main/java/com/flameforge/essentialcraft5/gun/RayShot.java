package com.flameforge.essentialcraft5.gun;

import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.network.S2CGunBeamPacket;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECGuns;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

// 不生成射线实体，服务端当场算完再发包让周围客户端画光束；原作每发生成一个会存盘的实体。
// 散布加在俯仰、偏航两个轴上：原作只改 yaw 且被 rotationYawHead 盖掉，水平散布不生效。
// 用 clip(COLLIDER) 截到第一格有碰撞箱的方块：原作用 isNormalCube，玻璃、栅栏挡不住，还能隔着薄墙打中墙后的东西。
// 随机源、光束出口作参数传进来：GameTest 要固定种子，测试玩家不在玩家列表、收不到 NEAR 包。
public final class RayShot {

    public static final double SEGMENT = 4D;
    /** 每段查询框外扩（格）：覆盖容差框，大体型生物的碰撞箱本来就会和查询框相交 */
    private static final double QUERY_INFLATE = 1D;
    /** 命中容差：碰撞箱外扩这么多（原作每 0.5 格取一个 1×1×1 的框查实体，相当于外扩 0.5） */
    public static final double HIT_TOLERANCE = 0.5D;

    /** 擦边命中的视线终点从碰撞箱表面往里收多少（格）：生物贴墙、踩在方块上时，终点正好落在方块表面，浮点误差会被当成挡住 */
    private static final double SIGHT_INSET = 0.01D;
    /** 找「直线上离碰撞箱最近的点」时二分的次数（范围约 66 格，40 次精度约 1e-10 格） */
    private static final int CLOSEST_ITERATIONS = 40;
    /**
     * 导数的绝对值小于这个就当 0：正对着轴开枪时方向里会有 1e-16 这样的残差（{@code Mth.sin} 查表，sin(π) ≠ 0），
     * 不当 0 的话「最近的一段」会被推到某一头，左右两边的生物判法不一样
     */
    private static final double SLOPE_EPSILON = 1.0E-9D;

    @FunctionalInterface
    public interface BeamSink {
        void beam(ServerLevel level, LivingEntity shooter, Vec3 from, Vec3 to, int balance);
    }

    // 带射手的实体 id：射手自己的客户端从枪口画
    public static final BeamSink PACKET = (level, shooter, from, to, balance) -> S2CGunBeamPacket.sendAround(level, shooter.getId(), from, to, balance);

    @FunctionalInterface
    public interface MatrixFxSink {
        void matrixHit(ServerPlayer target, int intensity);
    }

    public record Hit(boolean damaged, boolean matrix) {
    }

    public record Result(Vec3 from, Vec3 to, List<LivingEntity> targets, List<LivingEntity> damaged, List<ServerPlayer> matrixHit) {
    }

    private RayShot() {
    }

    public static Result fire(LivingEntity shooter, GunStats stats, RandomSource random) {
        return fire(shooter, stats, random, true, PACKET);
    }

    public static Result fire(LivingEntity shooter, GunStats stats, RandomSource random, boolean playSound, BeamSink sink) {
        Vec3 eye = shooter.getEyePosition();
        if (!(shooter.level() instanceof ServerLevel level)) {
            return new Result(eye, eye, List.of(), List.of(), List.of());
        }
        Vec3 direction = direction(shooter.getXRot(), shooter.getYRot(), stats.spread(), random);
        Vec3 far = eye.add(direction.scale(GunStats.RAY_RANGE));
        BlockHitResult blockHit = level.clip(new ClipContext(eye, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        Vec3 end = blockHit.getType() == HitResult.Type.MISS ? far : blockHit.getLocation();

        List<LivingEntity> targets = collectTargets(level, shooter, eye, end, GunConfig.maxTargetsPerShot());
        List<LivingEntity> damaged = new ArrayList<>();
        List<ServerPlayer> matrixHit = new ArrayList<>();
        for (LivingEntity target : targets) {
            Hit hit = strike(shooter, target, stats, GunMatrixFx.PACKET);
            if (hit.damaged()) {
                damaged.add(target);
            }
            if (hit.matrix() && target instanceof ServerPlayer player) {
                matrixHit.add(player);
            }
        }
        if (playSound) {
            float damage = stats.damage();
            level.playSound(null, shooter.getX(), shooter.getY(), shooter.getZ(), ECGuns.BEAM.get(), SoundSource.PLAYERS,
                    0.1F + damage / 100F, Mth.clamp(2F - damage / 50F, 0.5F, 2F));
        }
        sink.beam(level, shooter, eye, end, stats.balance());
        return new Result(eye, end, Collections.unmodifiableList(targets), Collections.unmodifiableList(damaged),
                Collections.unmodifiableList(matrixHit));
    }

    public static Vec3 direction(float xRot, float yRot, float spread, RandomSource random) {
        if (spread <= 0F) {
            return Vec3.directionFromRotation(xRot, yRot);
        }
        float half = spread / 2F;
        float pitch = xRot + (random.nextFloat() * 2F - 1F) * half;
        float yaw = yRot + (random.nextFloat() * 2F - 1F) * half;
        return Vec3.directionFromRotation(Mth.clamp(pitch, -90F, 90F), yaw);
    }

    public static List<LivingEntity> collectTargets(ServerLevel level, LivingEntity shooter, Vec3 eye, Vec3 end, int max) {
        double length = eye.distanceTo(end);
        if (length <= 1.0E-6D || max <= 0) {
            return new ArrayList<>();
        }
        Vec3 direction = end.subtract(eye).scale(1D / length);
        Set<LivingEntity> seen = new LinkedHashSet<>();
        List<Candidate> candidates = new ArrayList<>();
        for (double start = 0D; start < length; start += SEGMENT) {
            Vec3 a = eye.add(direction.scale(start));
            Vec3 b = eye.add(direction.scale(Math.min(length, start + SEGMENT)));
            AABB box = new AABB(a, b).inflate(QUERY_INFLATE);
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box, e -> isCandidate(shooter, e))) {
                if (seen.add(entity)) {
                    double distance = hitDistance(level, shooter, entity.getBoundingBox(), eye, end);
                    if (distance >= 0D) {
                        candidates.add(new Candidate(entity, distance));
                    }
                }
            }
        }
        candidates.sort(Comparator.comparingDouble(Candidate::distance));
        List<LivingEntity> out = new ArrayList<>(Math.min(max, candidates.size()));
        for (int i = 0; i < candidates.size() && i < max; i++) {
            out.add(candidates.get(i).entity());
        }
        return out;
    }

    private record Candidate(LivingEntity entity, double distance) {
    }

    public static boolean isCandidate(LivingEntity shooter, LivingEntity entity) {
        return entity != shooter
                && entity.isAlive()
                && !entity.isSpectator()
                && !entity.isPassengerOfSameVehicle(shooter)
                && !isAlly(shooter, entity);
    }

    // TamableAnimal.isAlliedTo 要在世界里找得到主人；找不到时（比如 GameTest 的测试玩家不在世界里）另按 getOwnerUUID 认
    public static boolean isAlly(Entity shooter, Entity entity) {
        if (shooter.isAlliedTo(entity) || entity.isAlliedTo(shooter)) {
            return true;
        }
        if (entity instanceof OwnableEntity ownable) {
            UUID owner = ownable.getOwnerUUID();
            return owner != null && owner.equals(shooter.getUUID());
        }
        return false;
    }

    // 擦边的两条都要满足。最近点落在射线范围内：身后的、挡住射线的方块后面的都不算，原作第 0 步以眼睛为中心取框，贴在身后的也打得到；
    // 从眼睛看得见碰撞箱：斜着打玻璃板、门、铁栏杆时，射线还没碰到方块就先穿过了背后那只生物的容差框，只靠第一条拦不住。
    public static double hitDistance(BlockGetter level, @Nullable Entity shooter, AABB box, Vec3 eye, Vec3 end) {
        if (box.contains(eye)) {
            return 0D;
        }
        Optional<Vec3> direct = box.clip(eye, end);
        if (direct.isPresent()) {
            return eye.distanceTo(direct.get());
        }
        AABB tolerant = box.inflate(HIT_TOLERANCE);
        Optional<Vec3> graze = tolerant.clip(eye, end);
        if (graze.isEmpty() && !tolerant.contains(eye)) {
            return -1D;
        }
        double length = eye.distanceTo(end);
        if (length <= 1.0E-6D) {
            return -1D;
        }
        Vec3 direction = end.subtract(eye).scale(1D / length);
        double t = closestApproach(box, eye, direction, -1D, length + 1D);
        if (t < -1.0E-6D || t > length) {
            return -1D;
        }
        Vec3 sight = insetPoint(box, eye.add(direction.scale(t)));
        if (level.clip(new ClipContext(eye, sight, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter)).getType() != HitResult.Type.MISS) {
            return -1D;
        }
        return graze.map(eye::distanceTo).orElse(Math.max(0D, t));
    }

    // 距离² 对 t 是凸函数，半导数单调不减，二分出导数 < 0 的最后一点和 > 0 的第一点取中间。
    // 最近点在 [lo, hi] 外时返回靠近它的那一端，调用方的范围比射线两头各宽 1 格，照样判成范围外。
    static double closestApproach(AABB box, Vec3 origin, Vec3 direction, double lo, double hi) {
        double a = lo;
        double b = hi;
        for (int i = 0; i < CLOSEST_ITERATIONS; i++) {
            double m = (a + b) / 2D;
            if (approachSlope(box, origin, direction, m) < -SLOPE_EPSILON) {
                a = m;
            } else {
                b = m;
            }
        }
        double first = (a + b) / 2D;
        a = lo;
        b = hi;
        for (int i = 0; i < CLOSEST_ITERATIONS; i++) {
            double m = (a + b) / 2D;
            if (approachSlope(box, origin, direction, m) <= SLOPE_EPSILON) {
                a = m;
            } else {
                b = m;
            }
        }
        return (first + (a + b) / 2D) / 2D;
    }

    private static double approachSlope(AABB box, Vec3 origin, Vec3 direction, double t) {
        return outside(origin.x + direction.x * t, box.minX, box.maxX) * direction.x
                + outside(origin.y + direction.y * t, box.minY, box.maxY) * direction.y
                + outside(origin.z + direction.z * t, box.minZ, box.maxZ) * direction.z;
    }

    private static double outside(double value, double min, double max) {
        return value < min ? value - min : (value > max ? value - max : 0D);
    }

    private static Vec3 insetPoint(AABB box, Vec3 point) {
        return new Vec3(inset(point.x, box.minX, box.maxX), inset(point.y, box.minY, box.maxY), inset(point.z, box.minZ, box.maxZ));
    }

    private static double inset(double value, double min, double max) {
        double margin = Math.min(SIGHT_INSET, (max - min) / 2D);
        return Mth.clamp(value, min + margin, max - margin);
    }

    public static boolean hit(LivingEntity shooter, LivingEntity target, GunStats stats) {
        return strike(shooter, target, stats, GunMatrixFx.PACKET).damaged();
    }

    // GameTest 的测试玩家不在世界里、射线找不到它，打玩家的测试直接调这里。
    // 矩阵损伤照原作口径按护甲前的枪伤害算，不乘打玩家倍率，不看 hurt 的返回值；倍率为 0 时照样调一次 hurt(源, 0)，只为让 RayHitGate 走一遍拦截判断。
    // 透镜效果要打实了才加，和矩阵损伤打中就算的口径不同：伤害被拦下、被取消、在无敌帧里没落下都不加。
    public static Hit strike(LivingEntity shooter, LivingEntity target, GunStats stats, MatrixFxSink fx) {
        DamageSource source = new DamageSource(ECDamageTypes.holder(shooter.level(), ECGuns.MRU_RAY), null, shooter);
        float amount = stats.damage();
        if (target instanceof Player) {
            amount = (float) (amount * GunConfig.playerDamageMultiplier());
        }
        if (!(target instanceof ServerPlayer player) || !matrixApplies(player, stats)) {
            if (!(amount > 0F)) {
                return new Hit(false, false);
            }
            if (!LensEffects.active(stats.balance()) || target.level().isClientSide()) {
                return new Hit(target.hurt(source, amount), false);
            }
            // 每个目标一个新的伤害源实例，RayHitGate 按实例认
            RayHitGate.Watch lensWatch = RayHitGate.observe(target, source, amount);
            LensEffects.afterHit(shooter, target, stats.balance(), lensWatch);
            return new Hit(lensWatch.hurtResult(), false);
        }
        RayHitGate.Watch watch = RayHitGate.begin(source, player);
        boolean damaged;
        try {
            damaged = amount > 0F ? player.hurt(source, amount) : RayHitGate.zeroDamageAttack(player, source);
        } finally {
            RayHitGate.end(watch);
        }
        // 透镜的口径是「打实了」，和下面矩阵损伤的「打中了」各判各的
        LensEffects.afterHit(shooter, player, stats.balance(), watch);
        if (!RayHitGate.allowed(watch, shooter, player.server.getTickCount())) {
            return new Hit(damaged, false);
        }
        addMatrixDamage(player, stats.damage());
        fx.matrixHit(player, GunMatrixFx.intensity(stats.damage()));
        return new Hit(damaged, true);
    }

    private static boolean matrixApplies(ServerPlayer player, GunStats stats) {
        return GunConfig.matrixDamagePerDamage() > 0
                && stats.damage() > 0F
                && player.gameMode.isSurvival()
                && !player.getAbilities().invulnerable
                && player.isAlive();
    }

    private static void addMatrixDamage(ServerPlayer player, float gunDamage) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            return;
        }
        long added = (long) Math.floor((double) gunDamage * GunConfig.matrixDamagePerDamage());
        CorruptionEffects.addMatrixDamage(data, added);
    }
}
