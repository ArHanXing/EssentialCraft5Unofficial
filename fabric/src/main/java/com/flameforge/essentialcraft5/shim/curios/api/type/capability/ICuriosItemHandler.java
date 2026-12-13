package com.flameforge.essentialcraft5.shim.curios.api.type.capability;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import com.flameforge.essentialcraft5.shim.curios.api.CuriosApi;
import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.flameforge.essentialcraft5.shim.curios.api.SlotResult;
import com.flameforge.essentialcraft5.shim.curios.api.type.inventory.ICurioStacksHandler;
import com.flameforge.essentialcraft5.shim.curios.api.type.inventory.IDynamicStackHandler;
import com.flameforge.essentialcraft5.shim.items.IItemHandlerModifiable;
import net.minecraft.nbt.Tag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;

public interface ICuriosItemHandler {
    LivingEntity getWearer();

    Map<String, ICurioStacksHandler> getCurios();

    IItemHandlerModifiable getEquippedCurios();

    Tag writeTag();

    default Optional<ICurioStacksHandler> getStacksHandler(String identifier) {
        return Optional.ofNullable(getCurios().get(identifier));
    }

    default int getSlots() {
        return getEquippedCurios().getSlots();
    }

    default void setEquippedCurio(String identifier, int index, ItemStack stack) {
        getStacksHandler(identifier).filter(handler -> index >= 0 && index < handler.getSlots())
                .ifPresent(handler -> handler.getStacks().setStackInSlot(index, stack));
    }

    default Optional<SlotResult> findCurio(String identifier, int index) {
        return getStacksHandler(identifier).filter(handler -> index >= 0 && index < handler.getSlots())
                .map(handler -> handler.getStacks().getStackInSlot(index))
                .filter(stack -> CuriosApi.visible(getWearer(), stack))
                .map(stack -> new SlotResult(new SlotContext(identifier, getWearer(), index, false, true), stack));
    }

    default boolean isEquipped(Item item) {
        return findFirstCurio(item).isPresent();
    }

    default boolean isEquipped(Predicate<ItemStack> filter) {
        return findFirstCurio(filter).isPresent();
    }

    default Optional<SlotResult> findFirstCurio(Item item) {
        return findFirstCurio(stack -> stack.is(item));
    }

    default Optional<SlotResult> findFirstCurio(Predicate<ItemStack> filter) {
        return search(filter, id -> true, true).stream().findFirst();
    }

    default List<SlotResult> findCurios(Item item) {
        return findCurios(stack -> stack.is(item));
    }

    default List<SlotResult> findCurios(Predicate<ItemStack> filter) {
        return search(filter, id -> true, false);
    }

    default List<SlotResult> findCurios(String... identifiers) {
        List<String> ids = Arrays.asList(identifiers);
        return search(stack -> true, ids::contains, false);
    }

    private List<SlotResult> search(Predicate<ItemStack> filter, Predicate<String> slots, boolean first) {
        List<SlotResult> result = new ArrayList<>();
        for (var entry : getCurios().entrySet()) {
            if (!slots.test(entry.getKey())) {
                continue;
            }
            IDynamicStackHandler stacks = entry.getValue().getStacks();
            for (int i = 0, count = stacks.getSlots(); i < count; i++) {
                ItemStack stack = stacks.getStackInSlot(i);
                if (CuriosApi.visible(getWearer(), stack) && filter.test(stack)) {
                    result.add(new SlotResult(new SlotContext(entry.getKey(), getWearer(), i, false, true), stack));
                    if (first) {
                        return result;
                    }
                }
            }
        }
        return result;
    }

    default int getFortuneLevel(LootContext loot) {
        int level = 0;
        for (SlotResult result : findCurios(stack -> true)) {
            level += CuriosApi.getCurio(result.stack()).map(curio -> curio.getFortuneLevel(result.slotContext(), loot)).orElse(0);
        }
        return level;
    }

    default int getLootingLevel(DamageSource damage, LivingEntity target, int base) {
        int level = 0;
        for (SlotResult result : findCurios(stack -> true)) {
            level += CuriosApi.getCurio(result.stack())
                    .map(curio -> curio.getLootingLevel(result.slotContext(), damage, target, base)).orElse(0);
        }
        return level;
    }
}
