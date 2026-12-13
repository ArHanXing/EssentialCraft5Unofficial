package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.LevitatorBlock;
import com.flameforge.essentialcraft5.block.ParticleCooldown;
import com.flameforge.essentialcraft5.block.SpreaderBlock;
import com.flameforge.essentialcraft5.item.bauble.MysticalAccessoryItem;
import com.flameforge.essentialcraft5.registry.ECVoid;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.joml.Vector3f;

import java.lang.ref.WeakReference;

// 模型属性是整数（形态 × 36 + 底 × 6 + 面），所以用不夹 0~1 的 ItemPropertyFunction。
// 不新注册粒子类型，用原版渐变粉尘；原作 mruFX 会沿路线移动，粉尘基本停在原地，所以把粒子直接沿路线摆好
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class VoidClient {

    private static final DustColorTransitionOptions LEVITATOR_DUST = new DustColorTransitionOptions(
            rgb(0x6A40FF), rgb(0xA050FF), LevitatorBlock.DUST_SCALE);
    private static final DustColorTransitionOptions SPREADER_DUST = new DustColorTransitionOptions(
            rgb(0xA050FF), rgb(0xF050F0), SpreaderBlock.DUST_SCALE);
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    private static final ParticleCooldown COOLDOWN = new ParticleCooldown();
    private static WeakReference<Level> cooldownLevel = new WeakReference<>(null);

    private VoidClient() {
    }

    @SubscribeEvent
    public static void voidClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(ECVoid.MYSTICAL_ACCESSORY.get(), MysticalAccessoryItem.MODEL_PREDICATE,
                (ItemPropertyFunction) (stack, level, entity, seed) -> MysticalAccessoryItem.modelIndex(stack)));
    }

    public static void levitatorParticles(Level level, BlockPos pos, RandomSource random) {
        if (!ready(level, pos)) {
            return;
        }
        int open = LevitatorBlock.openFaces(level, pos);
        int column = LevitatorBlock.columnParticles(open);
        int ring = LevitatorBlock.ringParticles(open);
        double cx = pos.getX() + 0.5D;
        double cz = pos.getZ() + 0.5D;
        double top = pos.getY() + 1D;
        for (int i = 0; i < column; i++) {
            level.addParticle(LEVITATOR_DUST, cx + (random.nextDouble() - 0.5D) * 0.2D, top + random.nextDouble(),
                    cz + (random.nextDouble() - 0.5D) * 0.2D, 0D, 1D, 0D);
        }
        if (ring == 0) {
            return;
        }
        Direction[] sides = new Direction[SIDES.length];
        int count = 0;
        for (Direction side : SIDES) {
            if ((open & LevitatorBlock.faceBit(side)) != 0) {
                sides[count++] = side;
            }
        }
        for (int i = 0; i < ring; i++) {
            Direction side = sides[random.nextInt(count)];
            double angle = Math.atan2(side.getStepZ(), side.getStepX()) + (random.nextDouble() - 0.5D) * (Math.PI / 2D);
            double radius = 0.5D + random.nextDouble() * 0.2D;
            double dx = Math.cos(angle);
            double dz = Math.sin(angle);
            level.addParticle(LEVITATOR_DUST, cx + dx * radius, pos.getY() + 0.25D, cz + dz * radius, dx, 0D, dz);
        }
    }

    public static void spreaderParticles(Level level, BlockPos pos, RandomSource random) {
        if (!ready(level, pos)) {
            return;
        }
        double cx = pos.getX() + 0.5D;
        double cy = pos.getY() + 0.9D;
        double cz = pos.getZ() + 0.5D;
        for (int i = 0; i < SpreaderBlock.MAX_PARTICLES; i++) {
            double yaw = random.nextDouble() * Math.PI * 2D;
            double pitch = Math.asin(random.nextDouble() * 2D - 1D);
            double radius = 0.3D + random.nextDouble() * 0.6D;
            double dx = Math.cos(pitch) * Math.cos(yaw);
            double dy = Math.sin(pitch);
            double dz = Math.cos(pitch) * Math.sin(yaw);
            level.addParticle(SPREADER_DUST, cx + dx * radius, cy + dy * radius, cz + dz * radius, dx, dy, dz);
        }
    }

    private static boolean ready(Level level, BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gameRenderer == null) {
            return false;
        }
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        double max = LevitatorBlock.MAX_CAMERA_DISTANCE;
        if (camera.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > max * max) {
            return false;
        }
        if (cooldownLevel.get() != level) {
            COOLDOWN.clear();
            cooldownLevel = new WeakReference<>(level);
        }
        return COOLDOWN.tryFire(pos.asLong(), level.getGameTime());
    }

    private static Vector3f rgb(int color) {
        return new Vector3f(((color >> 16) & 0xFF) / 255F, ((color >> 8) & 0xFF) / 255F, (color & 0xFF) / 255F);
    }
}
