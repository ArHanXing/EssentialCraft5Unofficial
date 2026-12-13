package com.flameforge.essentialcraft5.shim.core.trinkets;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.emi.trinkets.TrinketScreen;
import dev.emi.trinkets.TrinketSlot;
import dev.emi.trinkets.api.SlotGroup;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;

@Environment(EnvType.CLIENT)
public final class SealClientSlots {
    private SealClientSlots() {
    }

    public static List<Rect2i> badges(AbstractContainerScreen<?> screen, int left, int top, int size) {
        Player player = Minecraft.getInstance().player;
        if (player == null || !(screen instanceof TrinketScreen trinkets)) {
            return List.of();
        }
        Set<String> collapsed = new HashSet<>();
        Set<String> expanded = new HashSet<>();
        for (Slot slot : screen.getMenu().slots) {
            if (!(slot instanceof TrinketSlot trinket) || !(slot.container instanceof TrinketInventory inventory)
                    || inventory.getComponent().getEntity() != player) {
                continue;
            }
            String group = trinket.getType().getGroup();
            if (slot.isActive()) {
                expanded.add(group);
            } else if (!TrinketSeal.visible(slot.getItem())) {
                collapsed.add(group);
            }
        }
        collapsed.removeAll(expanded);
        if (collapsed.isEmpty()) {
            return List.of();
        }
        var groups = TrinketsApi.getPlayerSlots(player);
        List<Rect2i> result = new ArrayList<>();
        for (String name : collapsed) {
            SlotGroup group = groups.get(name);
            if (group == null) {
                continue;
            }
            // 原生分组矩形以背包左上角为原点，两种背包各有自己的布局。
            Rect2i anchor = trinkets.trinkets$getGroupRect(group);
            if (anchor.getWidth() < size || anchor.getHeight() < size
                    || anchor.getX() < 0 && trinkets.trinkets$isRecipeBookOpen()) {
                continue;
            }
            int x = anchor.getX() + anchor.getWidth() - size;
            int y = anchor.getY();
            if (left + x >= 0 && top + y >= 0 && left + x + size <= screen.width && top + y + size <= screen.height) {
                result.add(new Rect2i(x, y, size, size));
            }
        }
        return result;
    }

    public static InventoryScreen showcase(Player player) {
        return new InventoryScreen(player) {
            @Override
            public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                if ((Object) this instanceof TrinketScreen screen) {
                    SlotGroup group = TrinketsApi.getPlayerSlots(player).get("hand");
                    if (group != null) {
                        Rect2i anchor = screen.trinkets$getGroupRect(group);
                        if (anchor.getWidth() > 0 && anchor.getHeight() > 0) {
                            mouseX = screen.trinkets$getX() + anchor.getX() + anchor.getWidth() / 2;
                            mouseY = screen.trinkets$getY() + anchor.getY() + anchor.getHeight() / 2;
                        }
                    }
                }
                super.render(graphics, mouseX, mouseY, partialTick);
            }
        };
    }
}
