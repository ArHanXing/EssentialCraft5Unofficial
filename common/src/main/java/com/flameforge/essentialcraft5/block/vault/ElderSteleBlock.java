package com.flameforge.essentialcraft5.block.vault;

import com.flameforge.essentialcraft5.blockentity.VaultCoreBlockEntity;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

// 碑自己不存东西，碑文由宝库核心给：从碑的最下面一块往核心那一列找，只看已加载的区块
public class ElderSteleBlock extends Block {

    public ElderSteleBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer server) || !ECProtection.isRealPlayer(player)) {
            return InteractionResult.PASS;
        }
        VaultCoreBlockEntity core = VaultCoreBlockEntity.fromStele(level, pos);
        if (core == null) {
            server.displayClientMessage(Component.translatable("message.essentialcraft5.sealed_vault.riddle.unreadable"), true);
        } else {
            core.readRiddle(server);
        }
        return InteractionResult.CONSUME;
    }
}
