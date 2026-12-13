package com.flameforge.essentialcraft5.shim.core.trinkets;

import java.util.UUID;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.core.trinkets.migration.TrinketMigration;
import com.flameforge.essentialcraft5.shim.curios.api.CuriosApi;
import com.flameforge.essentialcraft5.shim.curios.api.SlotAttribute;
import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.flameforge.essentialcraft5.shim.curios.api.event.CurioEquipEvent;
import com.flameforge.essentialcraft5.shim.curios.api.type.capability.ICurioItem;
import com.google.common.collect.Multimap;
import dev.emi.trinkets.api.SlotAttributes;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.Trinket;
import dev.emi.trinkets.api.TrinketItem;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public record TrinketBridge(ICurioItem item) implements Trinket {
    private static final ThreadLocal<ItemStack> FROM_HAND = new ThreadLocal<>();

    public static void register() {
        for (Item candidate : BuiltInRegistries.ITEM) {
            if (candidate instanceof ICurioItem curio) {
                CuriosApi.registerCurio(candidate, curio);
            }
        }
        TrinketChanges.register();
        TrinketGameplay.register();
        TrinketMigration.register();
        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (player.isSpectator() || stack.getCount() != 1 || player.getCooldowns().isOnCooldown(stack.getItem())
                    || !(TrinketsApi.getTrinket(stack.getItem()) instanceof TrinketBridge)) {
                return InteractionResultHolder.pass(stack);
            }
            // 3.7 的 equipItem 会依次尝试空格，右键许可也必须按它正尝试的那一格判断。
            FROM_HAND.set(stack);
            try {
                return TrinketItem.equipItem(player, stack)
                        ? InteractionResultHolder.success(stack) : InteractionResultHolder.pass(stack);
            } finally {
                FROM_HAND.remove();
            }
        });
    }

    @Override
    public boolean canEquip(ItemStack stack, SlotReference ref, LivingEntity wearer) {
        SlotContext context = TrinketSlots.context(ref, wearer);
        if (FROM_HAND.get() == stack && !item.canEquipFromUse(context, stack)) {
            return false;
        }
        CurioEquipEvent event = new CurioEquipEvent(stack, context);
        ShimLoading.GAME_BUS.post(event);
        return switch (event.getResult()) {
            case DENY -> false;
            case ALLOW -> true;
            case DEFAULT -> item.canEquip(context, stack);
        };
    }

    @Override
    public void tick(ItemStack stack, SlotReference ref, LivingEntity wearer) {
        item.curioTick(TrinketSlots.context(ref, wearer), stack);
    }

    @Override
    public void onEquip(ItemStack stack, SlotReference ref, LivingEntity wearer) {
        SlotContext context = TrinketSlots.context(ref, wearer);
        ItemStack previous = TrinketChanges.equipped(context, ref, stack);
        item.onEquip(context, previous, stack);
    }

    @Override
    public void onUnequip(ItemStack stack, SlotReference ref, LivingEntity wearer) {
        SlotContext context = TrinketSlots.context(ref, wearer);
        ItemStack replacement = ref.inventory().getItem(ref.index());
        TrinketChanges.unequipped(context, ref, stack, replacement);
        item.onUnequip(context, replacement, stack);
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getModifiers(ItemStack stack, SlotReference ref, LivingEntity wearer, UUID id) {
        Multimap<Attribute, AttributeModifier> modifiers = Trinket.super.getModifiers(stack, ref, wearer, id);
        item.getAttributeModifiers(TrinketSlots.context(ref, wearer), id, stack).forEach((attribute, modifier) -> {
            if (attribute instanceof SlotAttribute slot) {
                SlotAttributes.addSlotModifier(modifiers, TrinketSlots.path(slot.getIdentifier()),
                        modifier.getId(), modifier.getAmount(), modifier.getOperation());
            } else {
                modifiers.put(attribute, modifier);
            }
        });
        return modifiers;
    }
}
