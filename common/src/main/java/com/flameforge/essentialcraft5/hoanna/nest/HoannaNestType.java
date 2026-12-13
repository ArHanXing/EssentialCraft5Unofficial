package com.flameforge.essentialcraft5.hoanna.nest;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import java.util.List;

// 领头的一律当精英、别的一律普通；leashRadius 以内一直没人、满重置时间就收回这一波，只在方块实体走着时累计。
// 回充、重置时间写 −1 时用配置 general.hoanna_nests.*。
public record HoannaNestType(ResourceLocation id, List<Member> members, int spawnRadius, int activateRadius, int leashRadius,
                             ResourceLocation lootTable, int rechargeTicks, int resetTicks) {

    public static final int MAX_WAVE = 6;
    public static final int DEFAULT_SPAWN_RADIUS = 6;
    public static final int DEFAULT_ACTIVATE_RADIUS = 16;
    public static final int DEFAULT_LEASH_RADIUS = 48;
    // 找地方、看玩家都按这个量级写的
    public static final int MAX_RADIUS = 64;
    public static final int USE_CONFIG = -1;

    // type 要是 Mob，不是的放不出来、记 WARN；没有精英变体的种类 leader 不起作用
    public record Member(EntityType<?> type, int count, boolean leader) {
    }

    public HoannaNestType {
        members = List.copyOf(members);
    }

    public int waveSize() {
        return members.stream().mapToInt(Member::count).sum();
    }

    public int recharge(int configured) {
        return rechargeTicks >= 0 ? rechargeTicks : configured;
    }

    public int reset(int configured) {
        return resetTicks >= 0 ? resetTicks : configured;
    }
}
