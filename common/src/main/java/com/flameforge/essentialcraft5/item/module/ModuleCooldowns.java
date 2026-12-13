package com.flameforge.essentialcraft5.item.module;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

// 存在 PlayerPersisted 下：放在内存里的话下线再上就能刷新冷却；要死了就清的模块自己在重生时调 clear。
// 只在服务端改，客户端看不到 PlayerPersisted，终端里的冷却由服务端算好随终端包发。
public final class ModuleCooldowns {

    public static final String TAG = "essentialcraft5:module_cooldowns";

    private ModuleCooldowns() {
    }

    public static void start(Player player, ModuleType type, int ticks) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag cooldowns = persisted.getCompound(TAG);
        if (ticks <= 0) {
            cooldowns.remove(type.id().toString());
        } else {
            cooldowns.putLong(type.id().toString(), player.level().getGameTime() + ticks);
        }
        if (cooldowns.isEmpty()) {
            persisted.remove(TAG);
        } else {
            persisted.put(TAG, cooldowns);
        }
        root.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    public static int remaining(Player player, ModuleType type) {
        CompoundTag cooldowns = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(TAG);
        String key = type.id().toString();
        if (!cooldowns.contains(key)) {
            return 0;
        }
        long left = cooldowns.getLong(key) - player.level().getGameTime();
        return left <= 0L ? 0 : (int) Math.min(Integer.MAX_VALUE, left);
    }

    public static boolean ready(Player player, ModuleType type) {
        return remaining(player, type) <= 0;
    }

    public static void clear(Player player, ModuleType type) {
        start(player, type, 0);
    }
}
