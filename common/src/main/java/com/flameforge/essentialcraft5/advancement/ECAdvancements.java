package com.flameforge.essentialcraft5.advancement;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;

// 进度 JSON 的条件写 minecraft:impossible，这里把剩下的条件全部补齐，同 CorruptionTicker.award；
// 假玩家不发（原版也不给假玩家存进度，免得空跑），进度不存在（数据包删了）时安静地返回 false。
public final class ECAdvancements {

    private ECAdvancements() {
    }

    public static boolean awardIfPresent(@Nullable ServerPlayer player, ResourceLocation id) {
        if (player == null || player instanceof FakePlayer || id == null) {
            return false;
        }
        AdvancementHolder advancement = player.server.getAdvancements().get(id);
        if (advancement == null) {
            return false;
        }
        AdvancementProgress progress = player.getAdvancements().getOrStartProgress(advancement);
        if (progress.isDone()) {
            return false;
        }
        for (String criterion : progress.getRemainingCriteria()) {
            player.getAdvancements().award(advancement, criterion);
        }
        return true;
    }
}
