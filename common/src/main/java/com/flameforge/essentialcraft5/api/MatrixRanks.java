package com.flameforge.essentialcraft5.api;

import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * 读玩家矩阵阶，两端都能用（客户端只知道自己的）。
 * 只读数，不管门和回报：服主关掉矩阵阶时门全开，判门、判回报用 {@code matrix/MatrixRank}。
 */
public final class MatrixRanks {

    public static final int MAX = IPlayerData.MAX_MATRIX_RANK;

    private MatrixRanks() {
    }

    /** 玩家的矩阵阶 0 ~ {@link #MAX}；没有玩家数据（假玩家、还没挂上）时是 0 */
    public static int get(@Nullable Player player) {
        if (player == null) {
            return 0;
        }
        IPlayerData data = player.getCapability(ECCapabilities.PLAYER_DATA).orElse(null);
        return data == null ? 0 : data.getMatrixRank();
    }
}
