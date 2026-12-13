package com.flameforge.essentialcraft5.client.vfx.resolve;

import com.flameforge.essentialcraft5.client.boss.CalamityHeartOverlay;
import com.flameforge.essentialcraft5.client.vfx.Vfx;
import com.flameforge.essentialcraft5.client.vfx.VfxDraw;
import com.flameforge.essentialcraft5.client.vfx.VfxEffect;
import com.flameforge.essentialcraft5.client.vfx.VfxPlasma;
import com.flameforge.essentialcraft5.client.vfx.VfxScreen;
import com.flameforge.essentialcraft5.network.S2CBossWarningPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// 顿帧不放慢动作，整段节奏照样快，只是打中那一下卡住。
// 持续画面的所属实体没了或收到撤销包就淡掉；一次性画面不受这两者影响，实体当场没了（碎掉的镜影）也照样放完。
public abstract class ResolveFx implements VfxEffect {

    protected static final int FADE = 6;
    protected static final double SHAKE_FALLOFF = 24D;
    /** 冲击帧、速度线在招式范围外再走多少格降到 0：比震屏远——站在场边看别人挨打也该看到「咔」的一下，只是弱一些 */
    protected static final double PUNCH_FALLOFF = 40D;

    protected final S2CBossWarningPacket packet;
    protected final Vec3 origin;
    protected final Vec3 dir;
    protected final VfxPlasma.Tint tint;
    protected final RandomSource random = RandomSource.create();
    protected final int life;
    protected final int hold;
    private final int delay;
    private final int owner;
    private final int follow;
    private final boolean persistent;
    private boolean ownerSeen;
    @Nullable
    private Vec3 followNow;
    @Nullable
    private Vec3 followPrev;
    private int age;
    private boolean started;
    private int cancelAt = -1;
    protected int seed;

    protected ResolveFx(S2CBossWarningPacket packet, ClientLevel level, int life, int hold) {
        this.packet = packet;
        this.origin = new Vec3(packet.x(), packet.y(), packet.z());
        this.dir = new Vec3(packet.dirX(), packet.dirY(), packet.dirZ());
        this.tint = VfxPlasma.tint(packet.color());
        this.persistent = packet.persistent();
        this.life = persistent ? Math.max(1, packet.duration()) : Math.max(1, life);
        this.hold = Math.max(0, hold);
        this.delay = packet.delay();
        this.owner = packet.owner();
        this.follow = packet.follow();
        this.ownerSeen = level.getEntity(owner) != null;
        Entity f = follow >= 0 ? level.getEntity(follow) : null;
        if (f != null) {
            followNow = followPrev = f.position();
        }
        this.seed = random.nextInt(1 << 20);
    }

    public int owner() {
        return owner;
    }

    public void cancel() {
        if (persistent && cancelAt < 0) {
            cancelAt = age;
        }
    }

    public boolean finished() {
        return cancelAt >= 0 ? age >= cancelAt + FADE : age >= delay + life;
    }

    // 建好以后、加进特效列表之前马上调：delay 为 0 时 start 只能在这里放，tick 先推进再算第几刻，等不到第 0 刻
    public final ResolveFx begin() {
        if (delay <= 0 && !started) {
            started = true;
            start();
        }
        return this;
    }

    @Override
    public final boolean tick() {
        age++;
        if ((age & 1) == 0) {
            seed = random.nextInt(1 << 20);
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            if (persistent && cancelAt < 0) {
                Entity e = level.getEntity(owner);
                if (e != null && !e.isRemoved() && !(e instanceof LivingEntity living && living.isDeadOrDying())) {
                    ownerSeen = true;
                } else if (ownerSeen || age > 20) {
                    // 看见过、后来没了；或者 1 秒了还没同步到（多半已经没了）
                    cancel();
                }
            }
            Entity f = follow >= 0 ? level.getEntity(follow) : null;
            if (f != null) {
                followPrev = followNow == null ? f.position() : followNow;
                followNow = f.position();
            }
        }
        int t = age - delay;
        if (t == 0 && !started) {
            started = true;
            start();
        }
        if (t == hold && hold > 0) {
            release();
        }
        if (t >= 0 && cancelAt < 0) {
            tickFx(t);
        }
        return !finished();
    }

    @Override
    public final void render(VfxDraw draw) {
        float t = age + draw.partialTick() - delay;
        if (t < 0F) {
            return;
        }
        float a = 1F;
        if (cancelAt >= 0) {
            a = 1F - Mth.clamp((age + draw.partialTick() - cancelAt) / FADE, 0F, 1F);
        }
        if (a > 0.01F) {
            renderFx(draw, t, a);
        }
    }

    protected void start() {
    }

    protected void release() {
    }

    protected void tickFx(int t) {
    }

    protected abstract void renderFx(VfxDraw draw, float t, float alpha);

    protected float after(float t) {
        return Math.max(0F, t - hold);
    }

    protected boolean holding(float t) {
        return t < hold;
    }

    protected Vec3 followPos(float partialTick) {
        if (followNow == null || followPrev == null) {
            return origin;
        }
        return followPrev.lerp(followNow, partialTick);
    }

    @Nullable
    protected Entity followEntity() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null || follow < 0 ? null : level.getEntity(follow);
    }

    @Nullable
    protected Entity ownerEntity() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? null : level.getEntity(owner);
    }

    protected static float partial(VfxDraw draw) {
        return draw.partialTick();
    }

    public static void shake(Vec3 at, double reach, float strength, int ticks) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double d = Math.sqrt((camera.x - at.x) * (camera.x - at.x) + (camera.z - at.z) * (camera.z - at.z));
        float k = d <= reach ? 1F : (float) Math.max(0D, 1D - (d - reach) / SHAKE_FALLOFF);
        if (k > 0.02F) {
            CalamityHeartOverlay.shake(strength * k, ticks);
        }
    }

    // 只给真正的大招落地（四灾归心、灾柱反噬、正午、烈日露天打中、坠身、镇压）；起手、打到自己的小电弧、普通攻击都不压
    public static void punch(Vec3 at, double reach, float strength) {
        punch(at, reach, strength, 0, 0F);
    }

    // 速度线最出戏，只留给四灾归心、灾柱反噬两招；颜色给辉光色，不给几乎是白的芯色
    public static void punch(Vec3 at, double reach, float strength, int rgb, float lines) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double d = Math.sqrt((camera.x - at.x) * (camera.x - at.x) + (camera.z - at.z) * (camera.z - at.z));
        // 先慢后快：场边二三十格外还剩一半多，快到 reach + PUNCH_FALLOFF 才掉光
        double x = d <= reach ? 0D : Math.min(1D, (d - reach) / PUNCH_FALLOFF);
        float k = (float) (1D - x * x);
        if (k > 0.05F) {
            VfxScreen.impact(strength * k);
            if (lines > 0F) {
                VfxScreen.speedLines(at, rgb, strength * lines * k);
            }
        }
    }

    public static void flashNear(Vec3 at, double reach, int rgb, float peak, int ticks) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (camera.distanceToSqr(at) <= reach * reach) {
            VfxScreen.flash(rgb, peak, ticks);
        }
    }

    protected static double cameraDistance(Vec3 at) {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(at);
    }

    protected static int tier() {
        return Vfx.tier();
    }
}
