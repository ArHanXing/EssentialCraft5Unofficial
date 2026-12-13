package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// 推迟到本 tick 的 ServerTickEvent END 再挖邻格：混合端的破坏事件是全局单槽，不许在另一次破坏过程里再发破坏事件。
// 玩家在不在用待办里记的 ServerPlayer 对象判断，不查玩家列表：GameTest 的 realPlayer 不在列表里。
// 粒子和音效只给挖的人，同原作；邻格的破碎粒子和声音原版会发给附近其他人。
// 只在服务端线程上用，待办表不加锁；类名带模块前缀：Forge 按包名 + 简单类名 + 方法名 + 事件类型认监听器。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class MagicalDiggerEvents {

    /** 紫色尘埃（原作 REDSTONE 粒子，颜色 1, 0, 1） */
    private static final DustParticleOptions DUST = new DustParticleOptions(new Vector3f(1F, 0F, 1F), 1F);
    /** 每格的粒子数（原作每格 10 个、只在客户端；这里走网络，减到 4） */
    private static final int PARTICLES_PER_BLOCK = 4;

    private static final ThreadLocal<Boolean> AREA_MINING = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final Map<UUID, Pending> PENDING = new LinkedHashMap<>();

    private record Pending(ServerPlayer player, ResourceKey<Level> dimension, BlockPos center, Block block, ItemStack tool) {
    }

    private MagicalDiggerEvents() {
    }

    // 邻格仍是玩家本人挖的，照常算掉落、经验和统计；别的「挖一格就连带做事」的监听器靠这个区分
    public static boolean isAreaMining() {
        return AREA_MINING.get();
    }

    static boolean schedule(ServerPlayer player, BlockPos center, Block block, ItemStack tool) {
        if (PENDING.containsKey(player.getUUID())) {
            return false;
        }
        PENDING.put(player.getUUID(), new Pending(player, player.level().dimension(), center.immutable(), block, tool));
        return true;
    }

    // 处理期间新登记的留到下一个 tick
    @SubscribeEvent
    public static void onDiggerServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PENDING.isEmpty()) {
            return;
        }
        List<Pending> batch = new ArrayList<>(PENDING.values());
        PENDING.clear();
        for (Pending pending : batch) {
            run(pending);
        }
    }

    @SubscribeEvent
    public static void onDiggerServerStopped(ServerStoppedEvent event) {
        PENDING.clear();
    }

    private static void run(Pending pending) {
        ServerPlayer player = pending.player();
        if (!stillHolding(player, pending) || !(player.level() instanceof ServerLevel level) || level.dimension() != pending.dimension()) {
            return;
        }
        BlockPos center = pending.center();
        // 中心那格还是原来的方块：被插件撤回了，不连带
        if (!level.isLoaded(center) || level.getBlockState(center).is(pending.block())) {
            return;
        }
        List<BlockPos> broken = new ArrayList<>();
        broken.add(center);
        int radius = MagicalDiggerItem.AREA_RADIUS;
        outer:
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    // 挖的过程中玩家死了、主手被别的模组换掉了：停
                    if (!stillHolding(player, pending)) {
                        break outer;
                    }
                    BlockPos cell = center.offset(dx, dy, dz);
                    if (!level.isLoaded(cell)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(cell);
                    if (state.isAir() || !state.is(pending.block()) || state.getDestroySpeed(level, cell) < 0F || !level.mayInteract(player, cell)) {
                        continue;
                    }
                    if (!MRUDrain.canAfford(player, pending.tool(), MagicalDiggerItem.COST)) {
                        break outer;
                    }
                    boolean destroyed;
                    AREA_MINING.set(Boolean.TRUE);
                    try {
                        destroyed = player.gameMode.destroyBlock(cell);
                    } finally {
                        AREA_MINING.set(Boolean.FALSE);
                    }
                    // destroyBlock 在方块没删掉时也可能返回 true（removeBlock 失败）：那格真的变了才扣
                    if (destroyed && !level.getBlockState(cell).is(pending.block())) {
                        MRUDrain.playerUseMRU(player, pending.tool(), MagicalDiggerItem.COST);
                        broken.add(cell);
                    }
                }
            }
        }
        for (BlockPos pos : broken) {
            level.sendParticles(player, DUST, false, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                    PARTICLES_PER_BLOCK, 0.3D, 0.3D, 0.3D, 0D);
        }
        // 原作 BLOCK_FIRE_EXTINGUISH，音量 0.2，音调 6（被夹到 2）
        player.playNotifySound(SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.2F, 2F);
    }

    private static boolean stillHolding(ServerPlayer player, Pending pending) {
        return !player.hasDisconnected() && !player.isRemoved() && player.isAlive() && !player.isSpectator()
                && player.getMainHandItem() == pending.tool();
    }
}
