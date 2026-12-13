package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.blockentity.SunRayAbsorberBlockEntity;
import com.flameforge.essentialcraft5.registry.ECSolar;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;

// 原作 canInteractWith 恒为真、走多远都不关，这里按距离判断
public class SunRayAbsorberMenu extends MachineMenu {

    public static final int EXTRA_GENERATION = 0;
    private static final int EXTRA_COUNT = 2;

    public SunRayAbsorberMenu(int id, Inventory playerInventory, SunRayAbsorberBlockEntity be) {
        super(ECSolar.SUN_RAY_ABSORBER_MENU.get(), id, playerInventory, be.getBlockPos(),
                MachineData.server(be, MachineData.wide(be::getGeneration)), ECSolar.SUN_RAY_ABSORBER.get(), be);
        addPlayerInventory(playerInventory);
    }

    public SunRayAbsorberMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        super(ECSolar.SUN_RAY_ABSORBER_MENU.get(), id, playerInventory, buf.readBlockPos(),
                MachineData.client(EXTRA_COUNT), ECSolar.SUN_RAY_ABSORBER.get(), null);
        addPlayerInventory(playerInventory);
    }

    public int generation() {
        return data.extraWide(EXTRA_GENERATION);
    }
}
