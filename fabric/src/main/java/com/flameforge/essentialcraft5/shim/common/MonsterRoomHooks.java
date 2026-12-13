package com.flameforge.essentialcraft5.shim.common;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;

public final class MonsterRoomHooks {
    private MonsterRoomHooks() {
    }

    public static EntityType<?> getRandomMonsterRoomMob(RandomSource random) {
        return switch (random.nextInt(4)) {
            case 0 -> EntityType.SKELETON;
            case 3 -> EntityType.SPIDER;
            default -> EntityType.ZOMBIE;
        };
    }
}
