package com.flameforge.essentialcraft5.shim.core.trinkets;

import java.util.function.BiPredicate;
import java.util.function.Predicate;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.curios.api.CuriosApi;
import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.flameforge.essentialcraft5.shim.curios.api.type.capability.ICurio;
import com.flameforge.essentialcraft5.shim.event.entity.living.EnderManAngerEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.EventPriority;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class TrinketGameplay {
    private TrinketGameplay() {
    }

    static void register() {
        ShimLoading.GAME_BUS.addListener(EventPriority.NORMAL, false, EnderManAngerEvent.class, event -> {
            if (active(event.getPlayer(), (curio, context) -> curio.isEnderMask(context, event.getEntity()))) {
                event.setCanceled(true);
            }
        });
    }

    public static boolean blocksAnger(EnderMan enderman, Player player) {
        EnderManAngerEvent event = new EnderManAngerEvent(enderman, player);
        ShimLoading.GAME_BUS.post(event);
        return event.isCanceled();
    }

    public static boolean neutralToPiglins(LivingEntity wearer) {
        return active(wearer, ICurio::makesPiglinsNeutral);
    }

    public static boolean walksOnSnow(LivingEntity wearer) {
        return active(wearer, ICurio::canWalkOnPowderedSnow);
    }

    private static boolean active(LivingEntity wearer, BiPredicate<ICurio, SlotContext> test) {
        var component = TrinketsApi.getTrinketComponent(wearer).orElse(null);
        if (component == null) {
            return false;
        }
        for (var equipped : component.getAllEquipped()) {
            ItemStack stack = equipped.getB();
            if (TrinketsApi.getTrinket(stack.getItem()) instanceof TrinketBridge bridge
                    && test.test(new ICurio(bridge.item(), stack), TrinketSlots.context(equipped.getA(), wearer))) {
                return true;
            }
        }
        return false;
    }

    public static boolean contains(Player player, Predicate<ItemStack> test) {
        // 活着时查所有权，濒死时只让生效的饰品参与免死判定。过滤仅限当前物品，不外泄到调用者。
        boolean dying = player.isDeadOrDying();
        return TrinketsApi.TRINKET_COMPONENT.maybeGet(player)
                .map(component -> component.isEquipped(stack -> !stack.isEmpty()
                        && (!dying || CuriosApi.visible(player, stack)) && test.test(stack)))
                .orElse(false);
    }
}
