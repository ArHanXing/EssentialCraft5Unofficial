package com.flameforge.essentialcraft5.shim.common.capabilities;

import com.flameforge.essentialcraft5.shim.common.util.LazyOptional;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.AttachCapabilitiesEvent;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import com.flameforge.essentialcraft5.shim.items.IItemHandler;
import com.flameforge.essentialcraft5.shim.items.ShulkerItems;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShulkerBoxBlock;

import java.util.List;
import java.util.Map;

public final class CapabilityDispatcher {
    static final CapabilityDispatcher EMPTY = new CapabilityDispatcher(null, Map.of(), List.of());
    private final ICapabilityProvider intrinsic;
    private final Map<ResourceLocation, ICapabilityProvider> entries;
    private final List<Runnable> listeners;
    private volatile boolean valid = true;
    private CompoundTag unknown;

    private CapabilityDispatcher(ICapabilityProvider intrinsic, Map<ResourceLocation, ICapabilityProvider> entries,
                                 List<Runnable> listeners) {
        this.intrinsic = intrinsic;
        this.entries = entries;
        this.listeners = listeners;
    }

    public static <T> CapabilityDispatcher attach(Class<T> type, T target) {
        AttachCapabilitiesEvent<T> event = new AttachCapabilitiesEvent<>(type, target);
        ShimLoading.GAME_BUS.post(event);
        ICapabilityProvider intrinsic = null;
        if (target instanceof ItemStack stack && !stack.isEmpty()) {
            intrinsic = stack.getItem().initCapabilities(stack, null);
            if (intrinsic == null && stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock) {
                LazyOptional<IItemHandler> slots = LazyOptional.of(() -> new ShulkerItems(stack));
                intrinsic = new ICapabilityProvider() {
                    @Override
                    public <C> LazyOptional<C> getCapability(Capability<C> type, Direction side) {
                        return ForgeCapabilities.ITEM_HANDLER.orEmpty(type, slots);
                    }
                };
            }
        }
        if (intrinsic == null && event.getCapabilities().isEmpty() && event.getListeners().isEmpty()) {
            return EMPTY;
        }
        return new CapabilityDispatcher(intrinsic, event.getCapabilities(), event.getListeners());
    }

    public <T> LazyOptional<T> find(Capability<T> capability, Direction side) {
        if (!valid) {
            return LazyOptional.empty();
        }
        if (intrinsic != null) {
            LazyOptional<T> result = intrinsic.getCapability(capability, side);
            if (result.isPresent()) {
                return result;
            }
        }
        for (ICapabilityProvider provider : entries.values()) {
            LazyOptional<T> result = provider.getCapability(capability, side);
            if (result.isPresent()) {
                return result;
            }
        }
        return LazyOptional.empty();
    }

    public boolean isEmpty() {
        return this == EMPTY;
    }

    public void invalidate() {
        if (this != EMPTY && valid) {
            valid = false;
            listeners.forEach(Runnable::run);
        }
    }

    public void revive() {
        valid = true;
    }

    // 只接管已挂载的键，旧存档里别的提供者留下的数据仍要能交回去。
    public void load(CompoundTag data) {
        if (this == EMPTY) {
            return;
        }
        unknown = data.copy();
        entries.forEach((name, provider) -> {
            String key = name.toString();
            if (provider instanceof ICapabilitySerializable<?> serializable && data.contains(key)) {
                read(serializable, data.get(key));
                unknown.remove(key);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static <T extends Tag> void read(ICapabilitySerializable<T> provider, Tag tag) {
        provider.deserializeNBT((T) tag);
    }

    public CompoundTag save() {
        CompoundTag data = unknown == null ? new CompoundTag() : unknown.copy();
        entries.forEach((name, provider) -> {
            if (provider instanceof ICapabilitySerializable<?> serializable) {
                Tag tag = serializable.serializeNBT();
                if (tag != null) {
                    data.put(name.toString(), tag);
                }
            }
        });
        return data;
    }
}
