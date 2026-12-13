package com.flameforge.essentialcraft5.shim.core.trinkets;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.core.trinkets.migration.TrinketMigration;
import com.flameforge.essentialcraft5.shim.curios.api.CuriosApi;
import com.flameforge.essentialcraft5.shim.curios.api.SlotAttribute;
import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.flameforge.essentialcraft5.shim.curios.api.event.CurioCanEquipEvent;
import com.flameforge.essentialcraft5.shim.curios.api.type.capability.ICurioItem;
import com.google.common.collect.Multimap;
import dev.emi.trinkets.api.SlotAttributes;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.Trinket;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public record TrinketBridge(ICurioItem item) implements Trinket {
    public static void register() {
        for (Item candidate : BuiltInRegistries.ITEM) {
            if (candidate instanceof ICurioItem curio) {
                CuriosApi.registerCurio(candidate, curio);
            }
        }
        TrinketChanges.register();
        TrinketGameplay.register();
        TrinketMigration.register();
    }

    @Override
    public boolean canEquipFromUse(ItemStack stack, LivingEntity wearer) {
        if (stack.getCount() != 1 || wearer.isSpectator()
                || wearer instanceof Player player && player.getCooldowns().isOnCooldown(stack.getItem())) {
            return false;
        }
        return TrinketsApi.getTrinketComponent(wearer).map(component -> {
            for (var group : component.getInventory().values()) {
                for (var inventory : group.values()) {
                    for (int i = 0; i < inventory.getContainerSize(); i++) {
                        SlotReference ref = new SlotReference(inventory, i);
                        if (inventory.getItem(i).isEmpty() && TrinketsApi.evaluatePredicateSet(
                                inventory.getSlotType().getValidatorPredicates(), stack, ref, wearer)
                                && item.canEquipFromUse(TrinketSlots.context(ref, wearer), stack)) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }).orElse(false);
    }

    @Override
    public boolean canEquip(ItemStack stack, SlotReference ref, LivingEntity wearer) {
        SlotContext context = TrinketSlots.context(ref, wearer);
        CurioCanEquipEvent event = new CurioCanEquipEvent(stack, context);
        ShimLoading.GAME_BUS.post(event);
        return switch (event.getEquipResult()) {
            case FALSE -> false;
            case TRUE -> true;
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
        ItemStack previous = TrinketChanges.previous(ref);
        item.onEquip(context, previous, stack);
    }

    @Override
    public void onUnequip(ItemStack stack, SlotReference ref, LivingEntity wearer) {
        SlotContext context = TrinketSlots.context(ref, wearer);
        ItemStack replacement = ref.inventory().getItem(ref.index());
        item.onUnequip(context, replacement, stack);
    }

    @Override
    public Multimap<Holder<Attribute>, AttributeModifier> getModifiers(ItemStack stack, SlotReference ref, LivingEntity wearer, ResourceLocation id) {
        Multimap<Holder<Attribute>, AttributeModifier> modifiers = Trinket.super.getModifiers(stack, ref, wearer, id);
        item.getAttributeModifiers(TrinketSlots.context(ref, wearer), id, stack).forEach((attribute, modifier) -> {
            if (attribute.value() instanceof SlotAttribute slot) {
                SlotAttributes.addSlotModifier(modifiers, TrinketSlots.path(slot.getIdentifier()),
                        modifier.id(), modifier.amount(), modifier.operation());
            } else {
                modifiers.put(attribute, modifier);
            }
        });
        return modifiers;
    }
}
