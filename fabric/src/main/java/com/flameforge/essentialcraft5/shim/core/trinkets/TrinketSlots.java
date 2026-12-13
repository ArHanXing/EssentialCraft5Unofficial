package com.flameforge.essentialcraft5.shim.core.trinkets;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.flameforge.essentialcraft5.shim.curios.api.type.ISlotType;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.SlotType;
import dev.emi.trinkets.api.TrinketComponent;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

public final class TrinketSlots {
    private static final String RING = "ring";
    private static final String MAIN = "hand/ring";
    private static final String OFF = "offhand/ring";
    private static final String NECKLACE = "chest/necklace";
    private static final String BELT = "legs/belt";

    private TrinketSlots() {
    }

    public static String identifier(String path) {
        return switch (path) {
            case MAIN, OFF -> RING;
            case NECKLACE -> "necklace";
            case BELT -> "belt";
            default -> path;
        };
    }

    public static String path(String identifier) {
        return switch (identifier) {
            case RING -> MAIN;
            case "necklace" -> NECKLACE;
            case "belt" -> BELT;
            default -> identifier;
        };
    }

    static String identifier(SlotType type) {
        return identifier(type.getGroup() + "/" + type.getName());
    }

    private record Definition(String identifier, int size) implements ISlotType {
        @Override
        public String getIdentifier() {
            return identifier;
        }

        @Override
        public int getSize() {
            return size;
        }
    }

    public static Map<String, ISlotType> definitions(EntityType<?> type, Level level) {
        Map<String, ISlotType> result = new LinkedHashMap<>();
        TrinketsApi.getEntitySlots(level, type).values().forEach(group -> group.getSlots().values().forEach(slot ->
                result.compute(identifier(slot), (key, old) ->
                        new Definition(key, slot.getAmount() + (old == null ? 0 : old.getSize())))));
        return result;
    }

    public static TrinketInventory inventory(TrinketComponent component, String path) {
        int split = path.indexOf('/');
        if (split < 1) {
            return null;
        }
        return component.getInventory().getOrDefault(path.substring(0, split), Map.of()).get(path.substring(split + 1));
    }

    static int size(TrinketInventory inventory) {
        return inventory == null ? 0 : inventory.getContainerSize();
    }

    static int size(TrinketComponent component, String identifier) {
        int size = size(inventory(component, path(identifier)));
        return RING.equals(identifier) ? size + size(inventory(component, OFF)) : size;
    }

    // 两只手的原有格固定在最前面。主手扩容或缩回时，副手戒指不会换编号。
    public static int ringIndex(boolean offhand, int index, int mainSize, int offSize) {
        if (mainSize == 0 || offSize == 0) {
            return index;
        }
        if (offhand) {
            return index == 0 ? 1 : mainSize + index;
        }
        return index == 0 ? 0 : index + 1;
    }

    public record RingCell(boolean offhand, int index) {
    }

    public static RingCell ringCell(int index, int mainSize, int offSize) {
        if (index < 0 || index >= mainSize + offSize) {
            return null;
        }
        if (mainSize == 0 || offSize == 0) {
            return new RingCell(mainSize == 0, index);
        }
        if (index < 2) {
            return new RingCell(index == 1, 0);
        }
        return index <= mainSize ? new RingCell(false, index - 1) : new RingCell(true, index - mainSize);
    }

    static SlotReference reference(TrinketComponent component, String identifier, int index) {
        TrinketInventory inventory = inventory(component, path(identifier));
        if (RING.equals(identifier)) {
            TrinketInventory other = inventory(component, OFF);
            RingCell cell = ringCell(index, size(inventory), size(other));
            return cell == null ? null : new SlotReference(cell.offhand() ? other : inventory, cell.index());
        }
        return index >= 0 && index < size(inventory) ? new SlotReference(inventory, index) : null;
    }

    public static Optional<SlotReference> reference(SlotContext context) {
        if (context.entity() == null || context.cosmetic()) {
            return Optional.empty();
        }
        return TrinketsApi.getTrinketComponent(context.entity())
                .map(component -> reference(component, context.identifier(), context.index()));
    }

    public static SlotContext context(SlotReference reference, LivingEntity wearer) {
        TrinketInventory inventory = reference.inventory();
        SlotType type = inventory.getSlotType();
        String id = identifier(type);
        int index = reference.index();
        if (RING.equals(id)) {
            TrinketComponent component = inventory.getComponent();
            index = ringIndex(OFF.equals(type.getGroup() + "/" + type.getName()), index,
                    size(inventory(component, MAIN)), size(inventory(component, OFF)));
        }
        return new SlotContext(id, wearer, index, false, true);
    }

    static TrinketInventory second(TrinketComponent component, String identifier) {
        return RING.equals(identifier) ? inventory(component, OFF) : null;
    }
}
