package com.flameforge.essentialcraft5.matrix;

import com.flameforge.essentialcraft5.command.ECCommands;
import com.flameforge.essentialcraft5.command.MatrixCommands;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.player.GuideMigration;

// 由 ECRegistries.register() 调一次 init()，必须在 ECConfig.register 之前。
// 九阶表的读取器、图谱、容量的事件类自带 @EventBusSubscriber；淬炼台方块、回响实体这些注册内容在 registry/ECMatrix。
public final class MatrixSystems {

    private static boolean initialized;

    private MatrixSystems() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ECConfig.general(MatrixConfig::define);
        ECCommands.addPlayerSubcommand(MatrixCommands::build);
        // 手册迁移 v3 补阶下限：表里 guide/matrix/rank_<n> 的 then 写 essentialcraft5:matrix_rank_floor_<n>
        for (int rank = 1; rank <= MatrixRank.MAX; rank++) {
            int floor = rank;
            GuideMigration.registerAction(MatrixRank.floorAction(rank), player -> MatrixRank.raiseTo(player, floor));
        }
    }
}
