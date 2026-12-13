package com.flameforge.essentialcraft5.compat.curio;

import java.util.HashMap;
import java.util.Map;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.network.S2CCurioSealSlotPacket;
import com.flameforge.essentialcraft5.shim.bus.api.EventPriority;
import com.flameforge.essentialcraft5.shim.bus.api.SubscribeEvent;
import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSlots;
import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.flameforge.essentialcraft5.shim.event.tick.EntityTickEvent;
import com.flameforge.essentialcraft5.shim.event.tick.PlayerTickEvent;
import com.flameforge.essentialcraft5.shim.fml.common.EventBusSubscriber;
import com.google.common.collect.MapMaker;
import dev.emi.trinkets.TrinketModifiers;
import dev.emi.trinkets.api.SlotAttributes;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.SlotType;
import dev.emi.trinkets.api.TrinketComponent;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;

@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class SealSlotKeeper {
    private record Position(String group, String type, int index) {
    }

    private record ModifierKey(String target, ResourceLocation id) {
    }

    private record Snapshot(ItemStack stack, Map<ModifierKey, AttributeModifier> modifiers) {
    }

    // 玩家对象比 ResourceLocation 和实体 id 更早区分重生前后，弱键按对象身份匹配。
    private static final Map<ServerPlayer, Map<Position, Snapshot>> RECORDS = new MapMaker().weakKeys().makeMap();

    private SealSlotKeeper() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onSealSlotKeeperTick(EntityTickEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player && CurioSeal.isSealed(player)) {
            reconcile(player);
        }
    }

    // ServerPlayer 的 doTick 可由连接直接驱动，未必经过世界的实体 tick。
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onSealPlayerTick(PlayerTickEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            reconcile(player);
        }
    }

    public static void reconcile(ServerPlayer player) {
        if (CurioSeal.isSealed(player)) {
            TrinketsApi.TRINKET_COMPONENT.maybeGet(player).ifPresent(component -> reconcile(player, component));
        }
    }

    private static void reconcile(ServerPlayer player, TrinketComponent component) {
        Map<Position, Snapshot> before = RECORDS.getOrDefault(player, Map.of());
        Map<Position, Snapshot> next = new HashMap<>();
        component.forEach((ref, stack) -> {
            SlotType type = ref.inventory().getSlotType();
            Position key = new Position(type.getGroup(), type.getName(), ref.index());
            Snapshot previous = before.get(key);
            if (previous != null && ItemStack.matches(previous.stack(), stack)) {
                next.put(key, previous);
                return;
            }
            next.put(key, new Snapshot(stack.copy(), slotModifiers(player, ref, stack)));
            if (previous != null && (!CurioSeal.isExempt(previous.stack()) || !CurioSeal.isExempt(stack))) {
                SlotContext context = TrinketSlots.context(ref, player);
                S2CCurioSealSlotPacket.send(player, context.identifier(), context.index(), stack);
            }
        });
        // 先算出整套装备要留的修饰，再改格数。撤旧和补新之间不能读槽数，否则会按中间状态缩槽。
        Map<ModifierKey, AttributeModifier> wanted = new HashMap<>();
        next.values().forEach(value -> wanted.putAll(value.modifiers()));
        for (Snapshot old : before.values()) {
            for (ModifierKey key : old.modifiers().keySet()) {
                if (!wanted.containsKey(key)) {
                    TrinketInventory target = TrinketSlots.inventory(component, key.target());
                    if (target != null) {
                        target.removeModifier(key.id());
                    }
                }
            }
        }
        wanted.forEach((key, modifier) -> {
            TrinketInventory target = TrinketSlots.inventory(component, key.target());
            if (target == null) {
                return;
            }
            AttributeModifier existing = target.getModifiers().get(key.id());
            if (existing != null) {
                if (existing.amount() == modifier.amount() && existing.operation() == modifier.operation()) {
                    return;
                }
                target.removeModifier(key.id());
            }
            target.addModifier(modifier);
        });
        RECORDS.put(player, next);
    }

    private static Map<ModifierKey, AttributeModifier> slotModifiers(ServerPlayer player, SlotReference ref, ItemStack stack) {
        if (stack.isEmpty()) {
            return Map.of();
        }
        Map<ModifierKey, AttributeModifier> slots = new HashMap<>();
        var modifiers = TrinketModifiers.get(stack, ref, player);
        modifiers.forEach((attribute, modifier) -> {
            if (attribute.value() instanceof SlotAttributes.SlotEntityAttribute slot) {
                slots.put(new ModifierKey(slot.slot, modifier.id()), modifier);
            }
        });
        return slots;
    }

    static void forget(ServerPlayer player) {
        RECORDS.remove(player);
    }

    static void clear() {
        RECORDS.clear();
    }
}
