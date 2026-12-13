package com.flameforge.essentialcraft5.shim.network.handling;

import net.minecraft.network.Connection;
import net.minecraft.world.entity.player.Player;

public interface IPayloadContext {
    Player player();

    Connection connection();

    record Received(Player player, Connection connection) implements IPayloadContext {
    }
}
