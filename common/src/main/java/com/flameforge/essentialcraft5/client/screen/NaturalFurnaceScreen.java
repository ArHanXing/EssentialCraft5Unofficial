package com.flameforge.essentialcraft5.client.screen;

import com.flameforge.essentialcraft5.client.screen.element.FlameProgressElement;
import com.flameforge.essentialcraft5.client.screen.element.MRUGeneratedElement;
import com.flameforge.essentialcraft5.client.screen.element.ScreenElement;
import com.flameforge.essentialcraft5.menu.NaturalFurnaceMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

// 元素和坐标照搬原作 GuiFlowerBurner；原作显示正在烧的植物的槽位框现在是真的植物格，放的是还没烧的，正在烧的改成悬停火苗时写
public class NaturalFurnaceScreen extends MachineScreen<NaturalFurnaceMenu> {

    public NaturalFurnaceScreen(NaturalFurnaceMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        elements.add(mruStorage(7, 4));
        elements.add(mruState(25, 58));
        elements.add(balance(25, 22));
        elements.add(new MRUGeneratedElement(25, 40, menu::generation, "gui.essentialcraft5.natural_furnace.hint", 3));
        elements.add(new BurningFlameElement(new FlameProgressElement(NaturalFurnaceMenu.PLANT_SLOT_X - 1, 25,
                menu::burnTime, menu::maxBurnTime), menu));
    }

    private record BurningFlameElement(FlameProgressElement flame, NaturalFurnaceMenu menu) implements ScreenElement {

        @Override
        public int x() {
            return flame.x();
        }

        @Override
        public int y() {
            return flame.y();
        }

        @Override
        public void render(GuiGraphics graphics, int left, int top) {
            flame.render(graphics, left, top);
        }

        @Override
        public int width() {
            return flame.width();
        }

        @Override
        public int height() {
            return flame.height();
        }

        @Override
        public List<Component> tooltip() {
            int burn = menu.burnTime();
            Item item = Item.byId(menu.burningItemId());
            if (burn <= 0 || item == Items.AIR) {
                return List.of(Component.translatable("gui.essentialcraft5.natural_furnace.idle").withStyle(ChatFormatting.GRAY));
            }
            int seconds = (burn + 19) / 20;
            return List.of(Component.translatable("gui.essentialcraft5.natural_furnace.burning", new ItemStack(item).getHoverName()),
                    Component.translatable("gui.essentialcraft5.natural_furnace.burn_left", seconds).withStyle(ChatFormatting.GRAY));
        }
    }
}
