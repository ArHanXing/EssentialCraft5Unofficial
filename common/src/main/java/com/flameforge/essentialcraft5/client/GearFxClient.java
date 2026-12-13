package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.client.vfx.Vfx;
import com.flameforge.essentialcraft5.client.vfx.VfxDraw;
import com.flameforge.essentialcraft5.client.vfx.VfxEffect;
import com.flameforge.essentialcraft5.client.vfx.VfxEffects;
import com.flameforge.essentialcraft5.client.vfx.VfxMode;
import com.flameforge.essentialcraft5.client.vfx.VfxPalette;
import com.flameforge.essentialcraft5.client.vfx.VfxPlasma;
import com.flameforge.essentialcraft5.client.vfx.gear.GearVfx;
import com.flameforge.essentialcraft5.item.attunement.AttunementLook;
import com.flameforge.essentialcraft5.network.GearFx;
import com.flameforge.essentialcraft5.network.S2CGearFxPacket;
import com.flameforge.essentialcraft5.registry.ECAttunement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

// 要换正式画法就在自己的客户端类里对那种事件 register 一个 Renderer，替掉这里的占位，服务端不用动。
// 占位用 client/vfx 的等离子部件拼，不撒原版粒子；音效由服务端放。
public final class GearFxClient {

    // 客户端主线程调；entity 在客户端看不见时为 null
    @FunctionalInterface
    public interface Renderer {
        void play(ClientLevel level, @Nullable Entity entity, Vec3 pos, float param);
    }

    private static final Map<GearFx, Renderer> RENDERERS = new EnumMap<>(GearFx.class);

    /** 元素爆发的四种颜色（0 火 1 水 2 地 3 风）：都落在源质色系里，火往矩阵品红那边偏 */
    private static final int[] ELEMENT_RGB = {0xFF5A8C, VfxPalette.ORB_BLUE, VfxPalette.DEEP_VIOLET, VfxPalette.LAVENDER};

    static {
        register(GearFx.ASCEND, (level, entity, pos, param) -> {
            Vec3 at = pos.add(0D, 1D, 0D);
            VfxPlasma.embers(at, 0.8D, 18F, VfxPlasma.MRU);
            VfxEffects.add(new Pop(at, 1.4F, 0.9F, VfxPlasma.MRU, 14));
        });
        register(GearFx.SCAR_UP, (level, entity, pos, param) -> {
            Vec3 at = entity == null ? pos : entity.position().add(0D, entity.getBbHeight() * 0.6D, 0D);
            VfxPlasma.embers(at, 0.5D, 10F, VfxPlasma.MRU);
            VfxEffects.add(new Pop(at, 0.9F, 0.6F, VfxPlasma.MRU, 10));
        });
        register(GearFx.EXECUTE, (level, entity, pos, param) -> {
            VfxPlasma.Tint tint = familyTint(Family.VERDICT);
            VfxPlasma.sparks(pos, Vec3.ZERO, 1D, 10F, 0.15D, 0.35D, 5, 10, tint);
            VfxEffects.add(new Pop(pos, 0.8F, 0F, tint, 8));
        });
        register(GearFx.LIFESTEAL, (level, entity, pos, param) -> VfxPlasma.embers(pos, 0.3D, 4F, familyTint(Family.VERDICT)));
        register(GearFx.ARMOR_PEN, (level, entity, pos, param) -> VfxPlasma.sparks(pos, Vec3.ZERO, 1D, 5F, 0.1D, 0.25D, 4, 8, VfxPlasma.MRU));
        register(GearFx.VERDICT_SEAL, (level, entity, pos, param) -> {
            VfxPlasma.Tint tint = familyTint(Family.VERDICT);
            VfxPlasma.embers(pos, 0.3D, 6F, tint);
            VfxEffects.add(new Pop(pos, 0.6F, 0F, tint, 10));
        });
        register(GearFx.VERDICT_BURST, (level, entity, pos, param) -> {
            VfxPlasma.Tint tint = familyTint(Family.VERDICT);
            VfxPlasma.sparks(pos, Vec3.ZERO, 1D, 16F, 0.2D, 0.5D, 6, 14, tint);
            VfxEffects.add(new Pop(pos, 1.5F, 1.2F, tint, 12));
        });
        register(GearFx.ELEMENT_BURST, (level, entity, pos, param) -> {
            int element = Mth.clamp((int) param, 0, ELEMENT_RGB.length - 1);
            VfxPlasma.Tint tint = VfxPlasma.tint(ELEMENT_RGB[element]);
            VfxPlasma.embers(pos.add(0D, 0.4D, 0D), 1.2D, 12F, tint);
            VfxEffects.add(new Pop(pos.add(0D, 0.2D, 0D), 1.2F, 3F, tint, 14));
        });
        register(GearFx.OVERLOAD_READY, (level, entity, pos, param) -> {
            Vec3 at = entity == null ? pos : entity.position().add(0D, entity.getBbHeight() * 0.7D, 0D);
            VfxPlasma.sparks(at, Vec3.ZERO, 1D, 10F, 0.08D, 0.2D, 5, 10, familyTint(Family.GUN));
        });
        register(GearFx.OVERLOAD_FIRE, (level, entity, pos, param) -> {
            VfxPlasma.Tint tint = familyTint(Family.GUN);
            VfxPlasma.sparks(pos, Vec3.ZERO, 1D, 18F, 0.2D, 0.6D, 6, 14, tint);
            VfxEffects.add(new Pop(pos, 1.6F, Math.max(1F, param), tint, 14));
        });
        GearVfx.registerAll();
    }

    private GearFxClient() {
    }

    public static synchronized void register(GearFx type, Renderer renderer) {
        RENDERERS.put(type, renderer);
    }

    public static void handle(S2CGearFxPacket packet) {
        ClientLevel level = Minecraft.getInstance().level;
        GearFx type = packet.kind();
        if (level == null || type == null) {
            return;
        }
        Renderer renderer;
        synchronized (GearFxClient.class) {
            renderer = RENDERERS.get(type);
        }
        if (renderer == null) {
            return;
        }
        Entity entity = packet.entity() >= 0 ? level.getEntity(packet.entity()) : null;
        renderer.play(level, entity, packet.pos(), packet.param());
    }

    private enum Family {
        VERDICT,
        GUN
    }

    private static VfxPlasma.Tint familyTint(Family family) {
        int own = AttunementLook.palette(family == Family.GUN ? ECAttunement.MRU_GUN : ECAttunement.VERDICT_BLADE).own();
        return VfxPlasma.tint(own);
    }

    private static final class Pop implements VfxEffect {

        private final Vec3 at;
        private final float size;
        private final float ring;
        private final VfxPlasma.Tint tint;
        private final int life;
        private final int seed = RandomSource.create().nextInt(1024);
        private int age;

        Pop(Vec3 at, float size, float ring, VfxPlasma.Tint tint, int life) {
            this.at = at;
            this.size = size;
            this.ring = ring;
            this.tint = tint;
            this.life = life;
        }

        @Override
        public boolean tick() {
            return ++age < life;
        }

        @Override
        public void render(VfxDraw draw) {
            float t = age + draw.partialTick();
            Vec3 p = draw.towardCamera(at, 0.4D);
            if (t < 1F) {
                draw.billboard(p, size, 0F, VfxMode.FLARE, 1000, Vfx.argb(tint.core(), 0.8F));
            }
            VfxPlasma.burst(draw, p, size, t, life * 0.7F, seed, tint);
            float k = 1F - Mth.clamp(t / (life * 0.6F), 0F, 1F);
            if (k > 0F && Vfx.tier() >= 1) {
                VfxPlasma.corona(draw, RandomSource.create(seed + (age >> 1) * 31L), at, size * 0.6F, 3, 0.025F, k, tint);
            }
            if (ring > 0F) {
                // 没有亮边的柔波：只表现「震开了」，地上不留范围的边
                VfxPlasma.wave(draw, at.subtract(0D, at.y - Math.floor(at.y) - 0.05D, 0D), ring, t, life * 0.45F, life, 0.8F, tint);
            }
        }

        @Override
        public AABB bounds() {
            return new AABB(at, at).inflate(Math.max(size, ring) + 1D);
        }
    }
}
