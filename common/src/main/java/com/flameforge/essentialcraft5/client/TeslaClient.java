package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.MRUCoilHardenerBlock;
import com.flameforge.essentialcraft5.blockentity.MRUCoilBlockEntity;
import com.flameforge.essentialcraft5.client.render.MRUCoilRenderer;
import com.flameforge.essentialcraft5.client.screen.MRUCoilScreen;
import com.flameforge.essentialcraft5.client.vfx.machine.CoilVfx;
import com.flameforge.essentialcraft5.registry.ECSounds;
import com.flameforge.essentialcraft5.registry.ECTesla;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

// 只在客户端加载，方块、方块实体经 DistExecutor 调进来。
// 放电声同原作音量 2、音高 2；基座火花冷却 40 刻取原作电弧的存活时间，期间不再冒
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class TeslaClient {

    public static final int SPARK_COOLDOWN = 40;
    public static final int SPARK_TABLE_LIMIT = 512;
    public static final int SPARK_SEARCH = 64;

    private static final Long2LongOpenHashMap SPARK_READY_AT = new Long2LongOpenHashMap();
    private static WeakReference<Level> sparkLevel = new WeakReference<>(null);

    private TeslaClient() {
    }

    @SubscribeEvent
    public static void teslaClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(ECTesla.MRU_COIL_MENU.get(), MRUCoilScreen::new));
    }

    @SubscribeEvent
    public static void teslaRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECTesla.MRU_COIL_BE.get(), MRUCoilRenderer::new);
    }

    public static void coilStrike(MRUCoilBlockEntity coil, int[] targetIds) {
        Level level = coil.getLevel();
        if (level == null || targetIds.length == 0) {
            return;
        }
        List<Entity> targets = new ArrayList<>(targetIds.length);
        for (int id : targetIds) {
            Entity target = level.getEntity(id);
            if (target != null) {
                targets.add(target);
            }
        }
        if (!targets.isEmpty()) {
            CoilVfx.strike(coil.emitPoint(), targets);
            BlockPos pos = coil.getBlockPos();
            level.playLocalSound(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, ECSounds.LIGHTNING_HIT.get(),
                    SoundSource.BLOCKS, 2F, 2F, false);
        }
    }

    public static void hardenerSpark(Level level, BlockPos pos, RandomSource random) {
        if (sparkLevel.get() != level) {
            SPARK_READY_AT.clear();
            sparkLevel = new WeakReference<>(level);
        }
        long now = level.getGameTime();
        long key = pos.asLong();
        if (SPARK_READY_AT.containsKey(key) && SPARK_READY_AT.get(key) > now) {
            return;
        }
        if (!coilAboveIsActive(level, pos)) {
            return;
        }
        if (SPARK_READY_AT.size() >= SPARK_TABLE_LIMIT) {
            SPARK_READY_AT.long2LongEntrySet().removeIf(entry -> entry.getLongValue() <= now);
        }
        SPARK_READY_AT.put(key, now + SPARK_COOLDOWN);
        // 离中心 1/2.3 格照原作 TileMRUCoilHardener
        Direction side = Direction.from2DDataValue(random.nextInt(4));
        double x = pos.getX() + 0.5D + side.getStepX() / 2.3D;
        double z = pos.getZ() + 0.5D + side.getStepZ() / 2.3D;
        CoilVfx.spark(new Vec3(x, pos.getY(), z), new Vec3(x, pos.getY() + 1D, z));
        level.playLocalSound(x, pos.getY() + 0.5D, z, ECSounds.GEN_ELECTRICITY.get(), SoundSource.BLOCKS, 0.1F, 1F, false);
    }

    private static boolean coilAboveIsActive(Level level, BlockPos pos) {
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int i = 0; i < SPARK_SEARCH; i++) {
            cursor.move(Direction.UP);
            BlockState state = level.getBlockState(cursor);
            if (state.getBlock() instanceof MRUCoilHardenerBlock) {
                continue;
            }
            return level.getBlockEntity(cursor) instanceof MRUCoilBlockEntity coil && coil.isClientActive();
        }
        return false;
    }
}
