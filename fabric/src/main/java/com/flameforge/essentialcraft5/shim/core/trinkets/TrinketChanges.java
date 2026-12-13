package com.flameforge.essentialcraft5.shim.core.trinkets;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.flameforge.essentialcraft5.shim.curios.api.event.CurioChangeEvent;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.TrinketsApi;
import dev.emi.trinkets.api.event.TrinketEquipCallback;
import dev.emi.trinkets.api.event.TrinketUnequipCallback;
import net.minecraft.world.item.ItemStack;

final class TrinketChanges {
    private record Outgoing(SlotReference ref, ItemStack stack) {
    }

    private static final ThreadLocal<Outgoing> OUTGOING = new ThreadLocal<>();

    private TrinketChanges() {
    }

    static void register() {
        // 3.10 同一格先通知卸下，再调用新物品的 onEquip。空格的两端也会收到回调。
        TrinketUnequipCallback.EVENT.register((old, ref, wearer) -> {
            ItemStack replacement = ref.inventory().getItem(ref.index());
            if (!wearer.level().isClientSide) {
                SlotContext context = TrinketSlots.context(ref, wearer);
                ShimLoading.GAME_BUS.post(new CurioChangeEvent(wearer, context.identifier(), context.index(), old, replacement));
            }
            if (TrinketsApi.getTrinket(replacement.getItem()) instanceof TrinketBridge) {
                OUTGOING.set(new Outgoing(ref, old));
            }
        });
        TrinketEquipCallback.EVENT.register((stack, ref, wearer) -> OUTGOING.remove());
    }

    static ItemStack previous(SlotReference ref) {
        Outgoing old = OUTGOING.get();
        OUTGOING.remove();
        return old != null && old.ref() == ref ? old.stack() : ItemStack.EMPTY;
    }
}
