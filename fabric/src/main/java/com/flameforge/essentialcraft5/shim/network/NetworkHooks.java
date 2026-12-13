package com.flameforge.essentialcraft5.shim.network;

import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.util.function.Consumer;

public final class NetworkHooks {
    private NetworkHooks() {
    }

    public static void openScreen(ServerPlayer player, MenuProvider provider) {
        player.openMenu(provider);
    }

    public static void openScreen(ServerPlayer player, MenuProvider provider, BlockPos pos) {
        openScreen(player, provider, buffer -> buffer.writeBlockPos(pos));
    }

    public static void openScreen(ServerPlayer player, MenuProvider provider, Consumer<FriendlyByteBuf> writer) {
        if (provider instanceof EmptyMenuProvider) {
            player.openMenu(provider);
            return;
        }
        player.openMenu(new ExtendedScreenHandlerFactory() {
            @Override
            public Component getDisplayName() {
                return provider.getDisplayName();
            }

            @Override
            public boolean shouldCloseCurrentScreen() {
                return provider.shouldCloseCurrentScreen();
            }

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player owner) {
                return provider.createMenu(id, inventory, owner);
            }

            @Override
            public void writeScreenOpeningData(ServerPlayer owner, FriendlyByteBuf buffer) {
                writer.accept(buffer);
            }
        });
    }
}
