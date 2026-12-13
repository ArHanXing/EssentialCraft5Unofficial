package com.flameforge.essentialcraft5.player;

import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.WindAffinity;
import com.flameforge.essentialcraft5.command.CorruptionCommands;
import com.flameforge.essentialcraft5.command.ECCommands;
import com.flameforge.essentialcraft5.config.ECConfig;

// 在 mod 构造期登记 SERVER 配置 general.corruption、general.wind_affinity 和 /ec5 player <targets> corruption。
// 由 ECRegistries.register() 调一次 init()，必须在 ECConfig.register 之前；没调时配置读默认值，指令不存在。
public final class PlayerSystems {

    private static boolean initialized;

    private PlayerSystems() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ECConfig.general(CorruptionEffects.Config::define);
        ECConfig.general(WindAffinity.Config::define);
        ECCommands.addPlayerSubcommand(CorruptionCommands::build);
    }
}
