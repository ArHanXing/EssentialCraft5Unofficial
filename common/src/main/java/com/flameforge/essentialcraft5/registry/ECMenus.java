package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.menu.ChargingChamberMenu;
import com.flameforge.essentialcraft5.menu.MoonWellMenu;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.IContainerFactory;
import net.neoforged.neoforge.registries.DeferredHolder;

// 原作的 GUI 走 IGuiHandler + guiID，这里每台机器一个 MenuType
public final class ECMenus {

    public static final DeferredHolder<MenuType<?>, MenuType<MoonWellMenu>> MOON_WELL = register("moon_well", MoonWellMenu::new);
    public static final DeferredHolder<MenuType<?>, MenuType<ChargingChamberMenu>> CHARGING_CHAMBER =
            register("charging_chamber", ChargingChamberMenu::new);

    private ECMenus() {
    }

    static void init() {
    }

    public static <M extends AbstractContainerMenu> DeferredHolder<MenuType<?>, MenuType<M>> register(String name, IContainerFactory<M> factory) {
        return ECRegistries.MENU_TYPES.register(name, () -> IMenuTypeExtension.create(factory));
    }
}
