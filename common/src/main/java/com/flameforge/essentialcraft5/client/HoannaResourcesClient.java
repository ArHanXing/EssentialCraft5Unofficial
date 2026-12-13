package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.ParticleCooldown;
import com.flameforge.essentialcraft5.client.hoanna.HoannaClientEvents;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

// 粒子只在客户端调的 animateTick 里放，服务端不会加载这个类。
// 客户端每刻在玩家周围抽 667 × 2 个位置调 animateTick，越远越稀；加上同格冷却，一处喷口每秒至多 2 颗。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HoannaResourcesClient {

    public static final int MAX_PER_CALL = 2;
    public static final double MAX_DISTANCE = 24D;

    private static final DustParticleOptions VENT_DUST = new DustParticleOptions(new Vector3f(0.72F, 0.52F, 0.95F), 0.7F);
    private static final DustParticleOptions TITANITE_GLINT = new DustParticleOptions(new Vector3f(1F, 0.93F, 0.66F), 0.45F);
    private static final DustParticleOptions UMBRAL_DUST = new DustParticleOptions(new Vector3f(0.36F, 0.16F, 0.52F), 0.9F);

    private static final ParticleCooldown VENT_COOLDOWN = new ParticleCooldown();
    private static final ParticleCooldown TITANITE_COOLDOWN = new ParticleCooldown();
    private static final ParticleCooldown UMBRAL_COOLDOWN = new ParticleCooldown();

    private HoannaResourcesClient() {
    }

    @SubscribeEvent
    public static void hoannaResourcesLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
    }

    @SubscribeEvent
    public static void hoannaResourcesRenderers(EntityRenderersEvent.RegisterRenderers event) {
    }

    // charge ≥ 2 由调用方判
    public static void ventDust(Level level, BlockPos pos, RandomSource random) {
        if (!near(pos) || !VENT_COOLDOWN.tryFire(pos.asLong(), level.getGameTime())) {
            return;
        }
        int count = 1 + random.nextInt(MAX_PER_CALL);
        for (int i = 0; i < count; i++) {
            level.addParticle(VENT_DUST, pos.getX() + 0.2D + random.nextDouble() * 0.6D, pos.getY() + 1.02D,
                    pos.getZ() + 0.2D + random.nextDouble() * 0.6D, 0D, 0.03D + random.nextDouble() * 0.02D, 0D);
        }
    }

    public static void titaniteGlint(Level level, BlockPos pos, RandomSource random) {
        float fade = HoannaClientEvents.fade(HoannaEvent.SUN_ARRAY, 0F);
        if (fade <= 0F || random.nextFloat() >= fade || !near(pos) || !level.canSeeSky(pos.above())) {
            return;
        }
        if (!TITANITE_COOLDOWN.tryFire(pos.asLong(), level.getGameTime())) {
            return;
        }
        level.addParticle(TITANITE_GLINT, pos.getX() + random.nextDouble(), pos.getY() + 1.02D, pos.getZ() + random.nextDouble(), 0D, 0D, 0D);
    }

    // ripe 由调用方判
    public static void umbralDust(Level level, BlockPos pos, RandomSource random) {
        float fade = HoannaClientEvents.fade(HoannaEvent.DARKNESS, 0F);
        if (fade <= 0F || random.nextFloat() >= fade || !near(pos) || !UMBRAL_COOLDOWN.tryFire(pos.asLong(), level.getGameTime())) {
            return;
        }
        int count = 1 + random.nextInt(MAX_PER_CALL);
        for (int i = 0; i < count; i++) {
            level.addParticle(UMBRAL_DUST, pos.getX() + 0.5D + (random.nextDouble() - 0.5D) * 1.2D, pos.getY() + 0.3D + random.nextDouble() * 0.6D,
                    pos.getZ() + 0.5D + (random.nextDouble() - 0.5D) * 1.2D, 0D, 0.015D, 0D);
        }
    }

    private static boolean near(BlockPos pos) {
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        return camera.getPosition().distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= MAX_DISTANCE * MAX_DISTANCE;
    }
}
