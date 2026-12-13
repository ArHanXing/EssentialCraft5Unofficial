package com.flameforge.essentialcraft5.shim.core.trinkets;

import java.util.HashMap;
import java.util.Map;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.flameforge.essentialcraft5.shim.curios.api.event.CurioChangeEvent;
import com.flameforge.essentialcraft5.shim.event.TickEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.EventPriority;
import com.google.common.collect.MapMaker;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.SlotType;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

final class TrinketChanges {
    // SlotReference 会沿组件引用到玩家，不能放进弱键表的值里。
    private record Position(SlotType type, int index) {
        Position(SlotReference ref) {
            this(ref.inventory().getSlotType(), ref.index());
        }
    }

    // 单人双端和重生前后都可能复用实体 id，弱键要按对象身份比较。
    private static final Map<LivingEntity, Map<Position, ItemStack>> PREVIOUS = new MapMaker().weakKeys().makeMap();

    private TrinketChanges() {
    }

    static void register() {
        ShimLoading.GAME_BUS.addListener(EventPriority.HIGHEST, false, TickEvent.PlayerTickEvent.class, event -> {
            if (event.phase == TickEvent.Phase.END) {
                observe(event.player);
            }
        });
    }

    private static boolean bridged(ItemStack stack) {
        return !stack.isEmpty() && TrinketsApi.getTrinket(stack.getItem()) instanceof TrinketBridge;
    }

    private static Map<Position, ItemStack> previous(LivingEntity wearer) {
        return PREVIOUS.computeIfAbsent(wearer, ignored -> new HashMap<>());
    }

    static void unequipped(SlotContext context, SlotReference ref, ItemStack old, ItemStack replacement) {
        // 换上另一件已登记的饰品时，后面的 onEquip 会连同旧物品只发一次变化。
        if (bridged(replacement)) {
            previous(context.entity()).put(new Position(ref), old);
        } else {
            changed(context, old, replacement);
            remember(previous(context.entity()), new Position(ref), replacement);
        }
    }

    static ItemStack equipped(SlotContext context, SlotReference ref, ItemStack stack) {
        Map<Position, ItemStack> previous = previous(context.entity());
        Position position = new Position(ref);
        ItemStack old = previous.getOrDefault(position, ItemStack.EMPTY);
        changed(context, old, stack);
        remember(previous, position, stack);
        return old;
    }

    private static void remember(Map<Position, ItemStack> previous, Position position, ItemStack stack) {
        if (stack.isEmpty()) {
            previous.remove(position);
        } else {
            previous.put(position, stack.copy());
        }
    }

    private static void changed(SlotContext context, ItemStack old, ItemStack stack) {
        if (!context.entity().level().isClientSide) {
            ShimLoading.GAME_BUS.post(new CurioChangeEvent(context.entity(), context.identifier(), context.index(), old, stack));
        }
    }

    // 3.7 没有全局换装回调，其他物品相互替换时也要让玩家的饰品缓存失效。
    private static void observe(LivingEntity wearer) {
        TrinketsApi.getTrinketComponent(wearer).ifPresent(component -> {
            Map<Position, ItemStack> previous = previous(wearer);
            component.forEach((ref, stack) -> {
                Position position = new Position(ref);
                ItemStack old = previous.getOrDefault(position, ItemStack.EMPTY);
                if (!ItemStack.matches(old, stack)) {
                    if (!bridged(old) && !bridged(stack)) {
                        changed(TrinketSlots.context(ref, wearer), old, stack);
                    }
                    remember(previous, position, stack);
                }
            });
        });
    }
}
