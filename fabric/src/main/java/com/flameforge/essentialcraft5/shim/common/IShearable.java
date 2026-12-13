package com.flameforge.essentialcraft5.shim.common;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Shearable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public interface IShearable {
    default boolean isShearable(Player player, ItemStack tool, Level level, BlockPos pos) {
        return ((Shearable) this).readyForShearing();
    }

    default List<ItemStack> onSheared(Player player, ItemStack tool, Level level, BlockPos pos) {
        if (!level.isClientSide && isShearable(player, tool, level, pos)) {
            ((Shearable) this).shear(SoundSource.BLOCKS);
        }
        // 原版 shear 已把掉落物生成在实体旁，剪毛器不应再生成一份。
        return List.of();
    }
}
