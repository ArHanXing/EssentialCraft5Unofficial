package com.flameforge.essentialcraft5.client.vfx.warn;

import com.flameforge.essentialcraft5.client.vfx.VfxEffect;
import com.flameforge.essentialcraft5.client.vfx.VfxPlasma;
import com.flameforge.essentialcraft5.network.S2CBossWarningPacket;
import com.flameforge.essentialcraft5.client.vfx.Vfx;
import com.flameforge.essentialcraft5.client.vfx.VfxCracks;
import com.flameforge.essentialcraft5.client.vfx.VfxDraw;
import com.flameforge.essentialcraft5.client.vfx.VfxMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// 跟随实体时圈心只跟水平位置，高度留包里的值，实体不在客户端就停在原地。
// 结算本身的画面（爆炸、火柱）不归预警管。
public abstract class WarnFx implements VfxEffect {

    protected static final int FADE = 5;
    protected static final int FADE_IN = 3;

    protected final S2CBossWarningPacket packet;
    protected final Vec3 origin;
    protected final int duration;
    protected final VfxPlasma.Tint tint;
    protected final RandomSource random = RandomSource.create();
    private final int owner;
    private final int follow;
    private final boolean ownerSeen;
    @Nullable
    private Vec3 followNow;
    @Nullable
    private Vec3 followPrev;
    protected int age;
    private int cancelAt = -1;
    /** 本机玩家上一刻在哪一区（-1 不知道 / 不适用，0 安全，1 危险） */
    private int lastZone = -1;
    protected int seed;

    protected WarnFx(S2CBossWarningPacket packet, ClientLevel level) {
        this.packet = packet;
        this.origin = new Vec3(packet.x(), packet.y(), packet.z());
        this.duration = Math.max(1, packet.duration());
        this.tint = VfxPlasma.tint(packet.color());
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

    // 重复调没关系
    public void cancel() {
        if (cancelAt < 0) {
            cancelAt = age;
        }
    }

    public boolean cancelled() {
        return cancelAt >= 0;
    }

    protected int linger() {
        return 6;
    }

    public boolean finished() {
        return cancelAt >= 0 ? age >= cancelAt + FADE : age >= duration + linger();
    }

    @Override
    public final boolean tick() {
        age++;
        if ((age & 1) == 0) {
            seed = random.nextInt(1 << 20);
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            // 落石、失序之柱这类「落地就移除」的实体，在落下前一两刻就从客户端没了：这时算正常落下（linger 退场），不按撤销拖 FADE 刻
            if (ownerSeen && cancelAt < 0 && age < duration - 2) {
                Entity e = level.getEntity(owner);
                if (e == null || e.isRemoved() || e instanceof LivingEntity living && living.isDeadOrDying()) {
                    cancel();
                }
            }
            Entity f = follow >= 0 ? level.getEntity(follow) : null;
            if (f != null) {
                followPrev = followNow == null ? f.position() : followNow;
                followNow = f.position();
            }
        }
        if (cancelAt < 0 && age < duration) {
            tickWarning(age / (float) duration);
            localCue(level);
        } else if (cancelAt < 0 && age == duration) {
            onResolve();
        }
        return !finished();
    }

    // 哪里算危险由子类按包里的范围判，和服务端同一个判法（脚下中心的水平距离），往危险那边多算 0.3 格
    private void localCue(@Nullable ClientLevel level) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (level == null || player == null || player.level() != level || player.isSpectator()) {
            return;
        }
        int zone = localZone(player.position());
        if (zone == 1 && duration - age <= 20) {
            VfxPlasma.embers(player.position().add(0D, 0.05D, 0D), 0.4D, 1.5F, tint);
            if ((duration - age) % 5 == 0) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 0.9F, 0.7F));
            }
        } else if (zone == 0 && lastZone == 1) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F, 0.8F));
        }
        lastZone = zone;
    }

    // -1 不适用，0 安全，1 危险
    protected int localZone(Vec3 feet) {
        return -1;
    }

    @Nullable
    VfxCracks handOff(Vec3 at) {
        return null;
    }

    @Nullable
    protected Vec3 ownerPoint(float partialTick, float frac) {
        ClientLevel level = Minecraft.getInstance().level;
        Entity e = level == null ? null : level.getEntity(owner);
        if (e == null || e.isRemoved()) {
            return null;
        }
        return e.getPosition(partialTick).add(0D, e.getBbHeight() * frac, 0D);
    }

    protected void renderCharge(VfxDraw draw, @Nullable Vec3 at, float k, float left, float t, float a, VfxPlasma.Tint charge, boolean electric,
                                float scale) {
        if (at == null || a <= 0.01F) {
            return;
        }
        float peak = left < 3F ? 1.25F : 1F;
        draw.billboard(at, (0.3F + 0.8F * k) * scale * peak, t * 0.1F, VfxMode.FLARE, 900, Vfx.argb(charge.core(), Math.min(1F, 0.3F + 0.6F * k * peak) * a));
        draw.billboard(at, (0.6F + 1.0F * k) * scale, 0F, VfxMode.DOT, 0, Vfx.argb(charge.glow(), 0.4F * k * peak * a));
        if (electric) {
            VfxPlasma.corona(draw, RandomSource.create(seed + 29L), at, (0.7F + 0.7F * k) * scale, 1 + Math.round(3F * k), 0.035F,
                    (0.5F + 0.5F * k) * a, charge);
        } else if (left < 10F) {
            float pre = Math.min(1F, (10F - left) / 7F);
            draw.billboard(at.x, at.y, at.z, 3F * scale * pre, 3F * scale * pre, t * 0.05F, VfxMode.BURST, 23, Vfx.argb(charge.inner(), 0.6F * pre * a),
                    false);
        }
    }

    protected void tickWarning(float k) {
    }

    // 只调一次，撤销了就不调
    protected void onResolve() {
    }

    protected float time(float partialTick) {
        return age + partialTick;
    }

    protected float progress(float t) {
        return Mth.clamp(t / duration, 0F, 1F);
    }

    protected float left(float t) {
        return Math.max(0F, duration - t);
    }

    protected float alpha(float t) {
        float a = Mth.clamp(t / FADE_IN, 0F, 1F);
        if (cancelAt >= 0) {
            a *= 1F - Mth.clamp((t - cancelAt) / FADE, 0F, 1F);
        } else if (t > duration) {
            a *= 1F - Mth.clamp((t - duration) / linger(), 0F, 1F);
        }
        return a;
    }

    protected float snap(float t) {
        if (cancelAt >= 0 || t < duration) {
            return 0F;
        }
        return 1F - Mth.clamp((t - duration) / linger(), 0F, 1F);
    }

    protected Vec3 center(float partialTick) {
        if (followNow == null || followPrev == null) {
            return origin;
        }
        return new Vec3(Mth.lerp(partialTick, followPrev.x, followNow.x), origin.y, Mth.lerp(partialTick, followPrev.z, followNow.z));
    }

    // 烈日标记的柱子要跟着人上下，所以不用只跟水平位置的 center
    @Nullable
    protected Vec3 followFeet(float partialTick) {
        if (followNow == null || followPrev == null) {
            return null;
        }
        return followPrev.lerp(followNow, partialTick);
    }

    protected AABB box(double reach, double height) {
        Vec3 c = followNow == null ? origin : new Vec3(followNow.x, origin.y, followNow.z);
        return new AABB(c.x - reach, c.y - 4D, c.z - reach, c.x + reach, c.y + height, c.z + reach);
    }
}
