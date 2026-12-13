package com.flameforge.essentialcraft5.client.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.hoanna.HoannaClientConfig;
import com.flameforge.essentialcraft5.hoanna.HoannaVisuals;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.Arrays;

// 雾色只改颜色、平时不改雾距离，和别的模组改雾距离不冲突；岩浆、细雪里、有失明或黑暗时不动：原版这时把雾色压黑，混进日阵、毒雾色会把黑雾提亮。
// 毒雾拉近地形雾只拉近、不推远，有失明或黑暗时整个不管；终点不是有限的小数（地形雾被关了）就不动。
// 地震晃动只加 roll、pitch 偏移，不改真实朝向和准星。
// 黑暗环境音都走 AMBIENT：原作怪物音是 HOSTILE，会让人以为真有怪。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class HoannaEventVisuals {

    /** 余烬、落尘的最长寿命（tick，按原版粒子的算法取上界）：DustParticleBase ≤ 40 × 1.2，FallingDustParticle ≤ 160 × 0.9、TerrainParticle ≤ 40 */
    private static final int EMBER_MAX_LIFE = 48;
    private static final int DUST_MAX_LIFE = 160;
    private static final float EMBER_RADIUS = 20F;
    private static final float DUST_RADIUS = 4F;
    private static final int DUST_CEILING = 6;
    private static final float EMBER_MIN_DAYLIGHT = 0.3F;
    // 原作那 9 种；原作音高 0.01，引擎会夹到 0.5
    private static final SoundEvent[] MONSTER_SOUNDS = {SoundEvents.ZOMBIE_DEATH, SoundEvents.ZOMBIE_AMBIENT, SoundEvents.BLAZE_DEATH,
            SoundEvents.SKELETON_STEP, SoundEvents.ENDERMAN_STARE, SoundEvents.SPIDER_STEP, SoundEvents.SPIDER_DEATH, SoundEvents.SPIDER_AMBIENT,
            SoundEvents.CREEPER_DEATH};

    private static final HoannaVisuals.ArcLimiter ARC_LIMITER = new HoannaVisuals.ArcLimiter();
    private static final HoannaVisuals.JoltTrack JOLTS = new HoannaVisuals.JoltTrack();
    private static final HoannaVisuals.JoltTrack SHOWROOM_JOLTS = new HoannaVisuals.JoltTrack();
    private static final float[] SHAKE = new float[2];
    private static final float[] TINT = new float[3];
    private static final DustColorTransitionOptions EMBER = new DustColorTransitionOptions(color(HoannaVisuals.EMBER_FROM),
            color(HoannaVisuals.EMBER_TO), HoannaVisuals.EMBER_SCALE);
    private static final int[] EMBER_SLOTS = new int[HoannaVisuals.MAX_EMBERS];
    private static final int[] DUST_SLOTS = new int[HoannaVisuals.MAX_DUST];
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();

    private static int ticks;
    private static boolean wasInHoanna;
    private static float showroomShake = Float.NaN;

    static {
        SHOWROOM_JOLTS.add(0D, 1F);
    }

    private HoannaEventVisuals() {
    }

    private static Vector3f color(int rgb) {
        return new Vector3f(HoannaVisuals.red(rgb), HoannaVisuals.green(rgb), HoannaVisuals.blue(rgb));
    }

    @SubscribeEvent
    public static void onHoannaVisualsClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        LocalPlayer player = minecraft.player;
        if (level == null || player == null || minecraft.isPaused()) {
            return;
        }
        ticks++;
        if (!HoannaClientEvents.inHoanna()) {
            if (wasInHoanna) {
                leaveHoanna();
            }
            return;
        }
        wasInHoanna = true;
        RandomSource random = level.random;
        for (HoannaClientEvents.Jolt jolt : HoannaClientEvents.consumeJolts()) {
            JOLTS.add(jolt.gameTime() / 20D, jolt.strength());
            level.playLocalSound(player.getX(), player.getEyeY(), player.getZ(), ECHoanna.DEEP_NOISE.get(), SoundSource.AMBIENT,
                    HoannaVisuals.joltVolume(jolt.strength()), 1F, false);
        }
        float darkness = HoannaClientEvents.fade(HoannaEvent.DARKNESS, 0F);
        float timeOfDay = level.getTimeOfDay(0F);
        if (HoannaClientConfig.skyExtras()) {
            boolean reduced = minecraft.options.hideLightningFlash().get();
            if (ARC_LIMITER.tryFire(level.getGameTime(), HoannaVisuals.night(timeOfDay), darkness, reduced, random)) {
                HoannaSkyRenderer.spawnArc(level.getGameTime());
            }
        }
        ParticleStatus particles = minecraft.options.particles().get();
        boolean particleTick = particles == ParticleStatus.ALL || (particles == ParticleStatus.DECREASED && ticks % 3 == 0);
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        float sunArray = HoannaClientEvents.fade(HoannaEvent.SUN_ARRAY, 0F);
        if (particleTick && sunArray > HoannaVisuals.EMBER_MIN_FADE && HoannaVisuals.daylight(timeOfDay) > EMBER_MIN_DAYLIGHT) {
            spawnEmber(level, camera, random);
        }
        float quake = HoannaClientEvents.fade(HoannaEvent.EARTHQUAKE, 0F);
        if (particleTick && quake > 0F && random.nextFloat() < quake) {
            spawnDust(level, camera, random);
        }
        if (darkness > 0F) {
            darknessSounds(level, player, random, darkness);
        }
    }

    private static void leaveHoanna() {
        wasInHoanna = false;
        ARC_LIMITER.reset();
        JOLTS.clear();
        HoannaSkyRenderer.resetArc();
    }

    private static void spawnEmber(ClientLevel level, Vec3 camera, RandomSource random) {
        int slot = freeSlot(EMBER_SLOTS);
        if (slot < 0) {
            return;
        }
        double x = camera.x + (random.nextDouble() * 2D - 1D) * EMBER_RADIUS;
        double z = camera.z + (random.nextDouble() * 2D - 1D) * EMBER_RADIUS;
        double y = camera.y + 6D + random.nextDouble() * 8D;
        if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)) > Mth.floor(y)) {
            return;
        }
        EMBER_SLOTS[slot] = ticks + EMBER_MAX_LIFE;
        level.addParticle(EMBER, x, y, z, (random.nextDouble() * 2D - 1D) * 0.02D, -0.05D, (random.nextDouble() * 2D - 1D) * 0.02D);
    }

    private static void spawnDust(ClientLevel level, Vec3 camera, RandomSource random) {
        int slot = freeSlot(DUST_SLOTS);
        if (slot < 0) {
            return;
        }
        double x = camera.x + (random.nextDouble() * 2D - 1D) * DUST_RADIUS;
        double z = camera.z + (random.nextDouble() * 2D - 1D) * DUST_RADIUS;
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int eye = Mth.floor(camera.y);
        for (int dy = 1; dy <= DUST_CEILING; dy++) {
            POS.set(bx, eye + dy, bz);
            BlockState state = level.getBlockState(POS);
            if (!state.isAir() && state.getRenderShape() != RenderShape.INVISIBLE && state.isFaceSturdy(level, POS, Direction.DOWN)) {
                DUST_SLOTS[slot] = ticks + DUST_MAX_LIFE;
                level.addParticle(new BlockParticleOption(ParticleTypes.FALLING_DUST, state), x, eye + dy - 0.05D, z, 0D, 0D, 0D);
                return;
            }
        }
        for (int dy = 0; dy >= -3; dy--) {
            POS.set(bx, eye - 1 + dy, bz);
            BlockState state = level.getBlockState(POS);
            if (!state.isAir() && state.getRenderShape() != RenderShape.INVISIBLE && state.isFaceSturdy(level, POS, Direction.UP)) {
                DUST_SLOTS[slot] = ticks + DUST_MAX_LIFE;
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), x, POS.getY() + 1.02D, z,
                        0D, 0.05D + random.nextDouble() * 0.1D, 0D);
                return;
            }
        }
    }

    private static int freeSlot(int[] slots) {
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] - ticks <= 0) {
                return i;
            }
        }
        return -1;
    }

    private static void darknessSounds(ClientLevel level, LocalPlayer player, RandomSource random, float darkness) {
        if (random.nextFloat() < HoannaVisuals.DARK_CAVE_CHANCE * darkness) {
            level.playLocalSound(player.getX(), player.getY(), player.getZ(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT,
                    1F, 0.5F + random.nextFloat(), false);
        }
        if (random.nextFloat() < HoannaVisuals.DARK_MONSTER_CHANCE * darkness) {
            SoundEvent sound = MONSTER_SOUNDS[random.nextInt(MONSTER_SOUNDS.length)];
            level.playLocalSound(player.getX() + (random.nextDouble() * 2D - 1D) * 16D, player.getY(), player.getZ() + (random.nextDouble() * 2D - 1D) * 16D,
                    sound, SoundSource.AMBIENT, 1F, 0.5F, false);
        }
    }

    @SubscribeEvent
    public static void onHoannaFogColor(ViewportEvent.ComputeFogColor event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !(level.effects() instanceof HoannaEffects)) {
            return;
        }
        FogType fluid = event.getCamera().getFluidInCamera();
        if (fluid == FogType.LAVA || fluid == FogType.POWDER_SNOW || HoannaSkyRenderer.effectBlocksSky(event.getCamera().getEntity())) {
            return;
        }
        float partialTick = (float) event.getPartialTick();
        float darkness = HoannaClientEvents.fade(HoannaEvent.DARKNESS, partialTick);
        float sunArray = 0F;
        float quake = 0F;
        float fume = 0F;
        float storm = 0F;
        if (fluid == FogType.NONE) {
            sunArray = HoannaClientEvents.fade(HoannaEvent.SUN_ARRAY, partialTick);
            quake = HoannaClientEvents.fade(HoannaEvent.EARTHQUAKE, partialTick);
            fume = FumeHazeRenderer.nearby(partialTick);
            storm = HoannaClientEvents.fade(HoannaEvent.LEY_STORM, partialTick);
        }
        if (darkness <= 0F && sunArray <= 0F && quake <= 0F && fume <= 0F && storm <= 0F) {
            return;
        }
        HoannaVisuals.tint(event.getRed(), event.getGreen(), event.getBlue(), darkness, sunArray,
                HoannaVisuals.daylight(level.getTimeOfDay(partialTick)), quake, fume, storm, TINT);
        event.setRed(TINT[0]);
        event.setGreen(TINT[1]);
        event.setBlue(TINT[2]);
    }

    @SubscribeEvent
    public static void onHoannaRenderFog(ViewportEvent.RenderFog event) {
        if (event.getMode() != FogRenderer.FogMode.FOG_TERRAIN || event.getType() != FogType.NONE) {
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !(level.effects() instanceof HoannaEffects) || HoannaSkyRenderer.effectBlocksSky(event.getCamera().getEntity())) {
            return;
        }
        float p = FumeHazeRenderer.nearby((float) event.getPartialTick());
        float far = event.getFarPlaneDistance();
        if (p <= HoannaVisuals.FUME_FOG_THRESHOLD || !Float.isFinite(far) || far > 4096F) {
            return;
        }
        float near = event.getNearPlaneDistance();
        // 只拉近：fumeFogEnd 本身已经 ≤ 原终点，这里再夹一次，起点同理（别的模组设的更近的雾保留）
        float end = Math.min(far, HoannaVisuals.fumeFogEnd(p, far));
        float start = Math.min(near, HoannaVisuals.fumeFogStart(p, near, end));
        if (end >= far && start >= near) {
            return;
        }
        event.setFarPlaneDistance(end);
        event.setNearPlaneDistance(start);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHoannaCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        float partialTick = (float) event.getPartialTick();
        boolean showroom = !Float.isNaN(showroomShake);
        float quake = showroom ? 1F : HoannaClientEvents.fade(HoannaEvent.EARTHQUAKE, partialTick);
        if (quake <= 0F) {
            return;
        }
        LocalPlayer player = minecraft.player;
        boolean exempt = !showroom && (player == null || player.isCreative() || player.isSpectator());
        double seconds = showroom ? showroomShake : (level.getGameTime() + (double) partialTick) / 20D;
        float screen = minecraft.options.screenEffectScale().get().floatValue();
        HoannaVisuals.shake(seconds, quake, showroom ? SHOWROOM_JOLTS : JOLTS, screen, HoannaClientConfig.cameraShake(), exempt, SHAKE);
        if (SHAKE[0] != 0F || SHAKE[1] != 0F) {
            event.setRoll(event.getRoll() + SHAKE[0]);
            event.setPitch(event.getPitch() + SHAKE[1]);
        }
    }

    public static void setShowroomShakeTime(float secondsIntoJolt) {
        showroomShake = secondsIntoJolt;
    }

    public static void clearShowroomShake() {
        showroomShake = Float.NaN;
    }

    @SubscribeEvent
    public static void onHoannaVisualsLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        leaveHoanna();
        clearShowroomShake();
        Arrays.fill(EMBER_SLOTS, 0);
        Arrays.fill(DUST_SLOTS, 0);
        HoannaSkyRenderer.release();
    }
}
