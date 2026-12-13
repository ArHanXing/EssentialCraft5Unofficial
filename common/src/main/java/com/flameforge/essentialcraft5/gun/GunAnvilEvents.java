package com.flameforge.essentialcraft5.gun;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.network.chat.Component;
import net.minecraft.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Optional;

// 右格按原作手册用枪托那种材料；原作代码放任意一种枪身材料都能修，和手册不符。
// 没磨损的枪不给修，原作照样出一把一模一样的枪、白扣经验
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class GunAnvilEvents {

    public static final int COST = 4;

    private GunAnvilEvents() {
    }

    @SubscribeEvent
    public static void onGunAnvilUpdate(AnvilUpdateEvent event) {
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();
        if (left.isEmpty() || right.isEmpty() || GunType.of(left).isEmpty() || GunParts.wear(left) <= 0) {
            return;
        }
        Optional<GunParts> parts = GunParts.read(left);
        if (parts.isEmpty()) {
            return;
        }
        Optional<GunMaterials.Body> base = GunMaterials.body(parts.get().base());
        Optional<GunMaterials.Body> offered = GunMaterials.bodyByItem(right);
        if (base.isEmpty() || offered.isEmpty() || !base.get().id().equals(offered.get().id())) {
            return;
        }
        ItemStack result = left.copy();
        result.setCount(1);
        GunParts.setWear(result, 0);
        String name = event.getName();
        if (name != null && !Util.isBlank(name)) {
            if (!name.equals(left.getHoverName().getString())) {
                result.setHoverName(Component.literal(name));
            }
        } else if (left.hasCustomHoverName()) {
            result.resetHoverName();
        }
        event.setOutput(result);
        event.setCost(COST);
        event.setMaterialCost(1);
    }
}
