package com.flameforge.essentialcraft5.matrix;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.item.bauble.BaubleEffects;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;

// 只换保留线以上的 UBMRU：θ 的致死保护按伤害 × 5 000 扣 UBMRU，ζ / ο / τ / φ 也按次扣，容量不能把这些储备悄悄吸空。
// 换入时安静写，只在跨过整 SYNC_STEP、换满、碰到保留线时标记同步，不然开着换入的人每秒收一整包玩家数据。
// 扣费顺序：身上储存物品 → 容量 → 物品自己（mru/MRUDrain，护盾经 MRUDrain.payShield 也走它）。
// 死亡清零，换维度、下线不清；阶降下来时多出来的在下一次换入夹回上限。关掉矩阵阶时已有的阶照常换入，只对真玩家。
public final class MatrixPool {

    /** 多少 UBMRU 换 1 MRU（同矩阵换能器） */
    public static final int UBMRU_PER_MRU = 10;
    public static final int THETA_RESERVE_FACTOR = 5;
    public static final int ABSORB_INTERVAL = 20;
    public static final int SYNC_STEP = 100;

    private MatrixPool() {
    }

    public static int capacity(int rank) {
        if (rank < 2) {
            return 0;
        }
        long cap = (long) MatrixConfig.poolPerRank() * (Math.min(rank, MatrixRank.MAX) - 1);
        return (int) Math.min(Integer.MAX_VALUE, cap);
    }

    public static int capacity(IPlayerData data) {
        return capacity(data.getMatrixRank());
    }

    public static long reserveLine(Player player) {
        long reserve = MatrixConfig.poolAbsorbReserve();
        return BaubleEffects.has(player, ECBaubles.THETA_BELT.get()) ? reserve * THETA_RESERVE_FACTOR : reserve;
    }

    // 保留线直接传整数：这句在服务端拼，专用服的语言是英文，按语言分组会给中文玩家看「20,000」
    public static boolean toggleAbsorb(Player player) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            return false;
        }
        boolean on = !data.isMatrixPoolAbsorb();
        data.setMatrixPoolAbsorb(on);
        player.displayClientMessage(Component.translatable(on ? "message.essentialcraft5.matrix_pool.absorb_on" : "message.essentialcraft5.matrix_pool.absorb_off",
                reserveLine(player)).withStyle(on ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
        return on;
    }

    public static int available(Player player) {
        IPlayerData data = PlayerDataEvents.get(player);
        return data == null ? 0 : data.getMatrixPool();
    }

    public static int drain(Player player, int amount) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null || amount <= 0) {
            return 0;
        }
        int pool = data.getMatrixPool();
        int taken = Math.min(pool, amount);
        if (taken > 0) {
            data.setMatrixPool(pool - taken, true);
        }
        return taken;
    }

    public static int absorbOnce(Player player, IPlayerData data) {
        int cap = capacity(data);
        int pool = data.getMatrixPool();
        if (pool > cap) {
            data.setMatrixPool(cap, true);
            return 0;
        }
        if (cap <= 0 || pool >= cap || !data.isMatrixPoolAbsorb()) {
            return 0;
        }
        long spare = (long) data.getUBMRU() - reserveLine(player);
        if (spare < UBMRU_PER_MRU) {
            return 0;
        }
        long room = Math.min(MatrixConfig.poolAbsorbPerSecond(), cap - pool);
        long moved = Math.min(room, spare / UBMRU_PER_MRU);
        if (moved <= 0L) {
            return 0;
        }
        int after = pool + (int) moved;
        data.setUBMRU((int) (data.getUBMRU() - moved * UBMRU_PER_MRU), false);
        data.setMatrixPool(after, false);
        // 跨过整百、满了、碰到保留线停下来（下一秒起不再换）时才发一包
        if (after / SYNC_STEP != pool / SYNC_STEP || after >= cap || moved < room) {
            data.markDirty();
        }
        return (int) moved;
    }

    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class MatrixPoolEvents {

        private MatrixPoolEvents() {
        }

        @SubscribeEvent
        public static void matrixPoolTick(TickEvent.PlayerTickEvent event) {
            Player player = event.player;
            if (event.phase != TickEvent.Phase.END || event.side != LogicalSide.SERVER || player instanceof FakePlayer
                    || player.tickCount % ABSORB_INTERVAL != 0 || !player.isAlive()) {
                return;
            }
            IPlayerData data = PlayerDataEvents.get(player);
            if (data != null && (data.getMatrixRank() >= 2 || data.getMatrixPool() > 0)) {
                absorbOnce(player, data);
            }
        }
    }
}
