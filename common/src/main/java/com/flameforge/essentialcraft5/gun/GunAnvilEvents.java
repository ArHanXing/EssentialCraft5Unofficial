package com.flameforge.essentialcraft5.gun;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.data.VanillaStackData;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringUtil;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.Optional;

// 右格按原作手册用枪托那种材料；原作代码放任意一种枪身材料都能修，和手册不符。
// 没磨损的枪不给修，原作照样出一把一模一样的枪、白扣经验
@EventBusSubscriber(modid = EssentialCraft5.MODID)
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
        if (name != null && !StringUtil.isBlank(name)) {
            if (!name.equals(left.getHoverName().getString())) {
                VanillaStackData.setCustomName(result, Component.literal(name));
            }
        } else if (VanillaStackData.hasCustomName(left)) {
            VanillaStackData.setCustomName(result, null);
        }
        event.setOutput(result);
        event.setCost(COST);
        event.setMaterialCost(1);
    }
}
