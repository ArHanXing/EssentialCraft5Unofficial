package com.flameforge.essentialcraft5.shim.curios.api;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

import com.flameforge.essentialcraft5.shim.common.util.LazyOptional;
import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketBridge;
import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketInventoryView;
import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSlots;
import com.flameforge.essentialcraft5.shim.curios.api.type.ISlotType;
import com.flameforge.essentialcraft5.shim.curios.api.type.capability.ICurio;
import com.flameforge.essentialcraft5.shim.curios.api.type.capability.ICurioItem;
import com.flameforge.essentialcraft5.shim.curios.api.type.capability.ICuriosItemHandler;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import dev.emi.trinkets.api.SlotAttributes;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.apache.commons.lang3.tuple.ImmutableTriple;

public final class CuriosApi {
    private static final Helper HELPER = new Helper();
    private static BiPredicate<LivingEntity, ItemStack> hidden = (wearer, stack) -> false;

    private CuriosApi() {
    }

    public static void setQueryFilter(BiPredicate<LivingEntity, ItemStack> filter) {
        hidden = filter;
    }

    public static boolean visible(LivingEntity wearer, ItemStack stack) {
        return !stack.isEmpty() && !hidden.test(wearer, stack);
    }

    public static void registerCurio(Item item, ICurioItem curio) {
        TrinketsApi.registerTrinket(item, new TrinketBridge(curio));
    }

    public static LazyOptional<ICurio> getCurio(ItemStack stack) {
        if (!stack.isEmpty() && TrinketsApi.getTrinket(stack.getItem()) instanceof TrinketBridge bridge) {
            return LazyOptional.of(() -> new ICurio(bridge.item(), stack));
        }
        return LazyOptional.empty();
    }

    public static LazyOptional<ICuriosItemHandler> getCuriosInventory(LivingEntity wearer) {
        return TrinketsApi.getTrinketComponent(wearer).isPresent()
                ? LazyOptional.of(() -> new TrinketInventoryView(wearer)) : LazyOptional.empty();
    }

    public static Optional<ISlotType> getSlot(String identifier, Level level) {
        return Optional.ofNullable(getEntitySlots(EntityType.PLAYER, level).get(identifier));
    }

    public static Map<String, ISlotType> getEntitySlots(EntityType<?> type, Level level) {
        return TrinketSlots.definitions(type, level);
    }

    public static UUID getSlotUuid(SlotContext context) {
        return TrinketSlots.reference(context).map(SlotAttributes::getUuid).orElseGet(() ->
                UUID.nameUUIDFromBytes(("essentialcraft5:" + context.identifier() + "/" + context.index())
                        .getBytes(StandardCharsets.UTF_8)));
    }

    public static void addSlotModifier(Multimap<Attribute, AttributeModifier> attributes, String identifier,
                                       UUID id, double amount, AttributeModifier.Operation operation) {
        attributes.put(SlotAttribute.getOrCreate(identifier),
                new AttributeModifier(id, "essentialcraft5:" + identifier, amount, operation));
    }

    public static Multimap<Attribute, AttributeModifier> getAttributeModifiers(SlotContext context, UUID id, ItemStack stack) {
        return getCurio(stack).map(curio -> curio.getAttributeModifiers(context, id)).orElseGet(ImmutableMultimap::of);
    }

    public static Helper getCuriosHelper() {
        return HELPER;
    }

    public static final class Helper {
        private Helper() {
        }

        public Optional<ImmutableTriple<String, Integer, ItemStack>> findEquippedCurio(Item item, LivingEntity wearer) {
            return findEquippedCurio(stack -> stack.is(item), wearer);
        }

        public Optional<ImmutableTriple<String, Integer, ItemStack>> findEquippedCurio(Predicate<ItemStack> filter, LivingEntity wearer) {
            return getCuriosInventory(wearer).resolve().flatMap(inventory -> inventory.findFirstCurio(filter))
                    .map(found -> ImmutableTriple.of(found.slotContext().identifier(), found.slotContext().index(), found.stack()));
        }
    }
}
