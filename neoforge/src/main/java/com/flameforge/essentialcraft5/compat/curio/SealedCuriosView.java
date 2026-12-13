package com.flameforge.essentialcraft5.compat.curio;

import com.google.common.collect.Multimap;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.wrapper.CombinedInvWrapper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICurio;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

// 默认方法也显式转发：真的实现可能覆盖了它们。视图每刻新建，不存。
// 不转发 removeSlotModifiers / removeSlotModifier：槽一缩，多出来的物品会被挤出去、背包满了掉地上；额外槽位由 SealSlotKeeper 按真物品对账
// 已标为移除的接口方法（槽位锁定、附魔加成那几个）真的实现还在用，照样转发
@SuppressWarnings({"removal", "deprecation"})
public final class SealedCuriosView implements ICuriosItemHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger("essentialcraft5/curio_seal");
    private static volatile boolean warnedWrite;

    private final ICuriosItemHandler real;
    @Nullable
    private Map<String, ICurioStacksHandler> wrapped;

    public SealedCuriosView(ICuriosItemHandler real) {
        this.real = real;
    }

    public ICuriosItemHandler real() {
        return real;
    }

    static boolean visible(ItemStack stack) {
        return stack.isEmpty() || CurioSeal.isExempt(stack);
    }

    private ICurioStacksHandler wrap(ICurioStacksHandler handler) {
        return handler instanceof SealedStacksView ? handler : getCurios().getOrDefault(handler.getIdentifier(), new SealedStacksView(handler));
    }

    @Override
    public Map<String, ICurioStacksHandler> getCurios() {
        Map<String, ICurioStacksHandler> map = wrapped;
        if (map == null) {
            map = new LinkedHashMap<>();
            for (Map.Entry<String, ICurioStacksHandler> entry : real.getCurios().entrySet()) {
                map.put(entry.getKey(), new SealedStacksView(entry.getValue()));
            }
            wrapped = map;
        }
        return map;
    }

    @Override
    public Optional<ICurioStacksHandler> getStacksHandler(String identifier) {
        return real.getStacksHandler(identifier).map(this::wrap);
    }

    @Override
    public IItemHandlerModifiable getEquippedCurios() {
        Collection<ICurioStacksHandler> handlers = getCurios().values();
        IItemHandlerModifiable[] parts = new IItemHandlerModifiable[handlers.size()];
        int i = 0;
        for (ICurioStacksHandler handler : handlers) {
            parts[i++] = handler.getStacks();
        }
        return new CombinedInvWrapper(parts);
    }

    @Override
    public void removeSlotModifiers(Multimap<String, AttributeModifier> modifiers) {
        // 压制期间保留饰品给的额外槽位（见类注释），由 SealSlotKeeper 对账
    }

    @Override
    public void removeSlotModifier(String slot, ResourceLocation id) {
    }

    // 真的饰品栏的查询方法在返回处已经按压制过滤，这里直接转发

    @Override
    public boolean isEquipped(Item item) {
        return real.isEquipped(item);
    }

    @Override
    public boolean isEquipped(Predicate<ItemStack> filter) {
        return real.isEquipped(filter);
    }

    @Override
    public Optional<SlotResult> findFirstCurio(Item item) {
        return real.findFirstCurio(item);
    }

    @Override
    public Optional<SlotResult> findFirstCurio(Predicate<ItemStack> filter) {
        return real.findFirstCurio(filter);
    }

    @Override
    public Optional<SlotResult> findFirstCurio(Predicate<ItemStack> filter, String cacheKey) {
        return real.findFirstCurio(filter, cacheKey);
    }

    @Override
    public Optional<SlotResult> findFirstCurio(Predicate<ItemStack> filter, boolean includeInactive, String cacheKey) {
        return real.findFirstCurio(filter, includeInactive, cacheKey);
    }

    @Override
    public List<SlotResult> findCurios(Item item) {
        return real.findCurios(item);
    }

    @Override
    public List<SlotResult> findCurios(Predicate<ItemStack> filter) {
        return real.findCurios(filter);
    }

    @Override
    public List<SlotResult> findCurios(Predicate<ItemStack> filter, boolean includeInactive, String cacheKey) {
        return real.findCurios(filter, includeInactive, cacheKey);
    }

    @Override
    public List<SlotResult> findCurios(String... identifiers) {
        return real.findCurios(identifiers);
    }

    @Override
    public List<SlotResult> findCurios(boolean includeInactive, String... identifiers) {
        return real.findCurios(includeInactive, identifiers);
    }

    @Override
    public Optional<SlotResult> findCurio(String identifier, int index) {
        return real.findCurio(identifier, index);
    }

    @Override
    public Optional<SlotResult> findCurio(String identifier, int index, boolean includeInactive) {
        return real.findCurio(identifier, index, includeInactive);
    }

    @Override
    public int getFortuneLevel(@Nullable LootContext lootContext) {
        return real.getFortuneLevel(lootContext);
    }

    @Override
    public int getLootingLevel(@Nullable LootContext lootContext) {
        return real.getLootingLevel(lootContext);
    }

    @Override
    public void setCurios(Map<String, ICurioStacksHandler> map) {
        real.setCurios(map);
        wrapped = null;
    }

    @Override
    public int getSlots() {
        return real.getSlots();
    }

    @Override
    public int getVisibleSlots() {
        return real.getVisibleSlots();
    }

    @Override
    public void reset() {
        real.reset();
        wrapped = null;
    }

    @Override
    public void setEquippedCurio(String identifier, int index, ItemStack stack) {
        real.setEquippedCurio(identifier, index, stack);
    }

    @Override
    public boolean isSlotActive(String identifier, int index) {
        return real.isSlotActive(identifier, index);
    }

    @Override
    public void setSlotActive(String identifier, int index, boolean active) {
        real.setSlotActive(identifier, index, active);
    }

    @Override
    public void setSlotsActive(String identifier, boolean active) {
        real.setSlotsActive(identifier, active);
    }

    @Override
    public LivingEntity getWearer() {
        return real.getWearer();
    }

    @Override
    public void loseInvalidStack(ItemStack stack) {
        real.loseInvalidStack(stack);
    }

    @Override
    public void handleInvalidStacks() {
        real.handleInvalidStacks();
    }

    @Override
    public ListTag saveInventory(boolean clear) {
        return real.saveInventory(clear);
    }

    @Override
    public void loadInventory(ListTag data) {
        real.loadInventory(data);
    }

    @Override
    public Set<ICurioStacksHandler> getUpdatingInventories() {
        return real.getUpdatingInventories();
    }

    @Override
    public void addTransientSlotModifier(String slot, ResourceLocation id, double amount, AttributeModifier.Operation operation) {
        real.addTransientSlotModifier(slot, id, amount, operation);
    }

    @Override
    public void addTransientSlotModifiers(Multimap<String, AttributeModifier> modifiers) {
        real.addTransientSlotModifiers(modifiers);
    }

    @Override
    public void addPermanentSlotModifier(String slot, ResourceLocation id, double amount, AttributeModifier.Operation operation) {
        real.addPermanentSlotModifier(slot, id, amount, operation);
    }

    @Override
    public void addPermanentSlotModifiers(Multimap<String, AttributeModifier> modifiers) {
        real.addPermanentSlotModifiers(modifiers);
    }

    @Override
    public void clearSlotModifiers() {
        real.clearSlotModifiers();
    }

    @Override
    public Multimap<String, AttributeModifier> getModifiers() {
        return real.getModifiers();
    }

    @Override
    public Tag writeTag() {
        return real.writeTag();
    }

    @Override
    public void readTag(Tag tag) {
        real.readTag(tag);
        wrapped = null;
    }

    @Override
    public void clearCachedSlotModifiers() {
        real.clearCachedSlotModifiers();
    }

    @Override
    public Set<String> getLockedSlots() {
        return real.getLockedSlots();
    }

    @Override
    public void unlockSlotType(String identifier, int amount, boolean visible, boolean cosmetic) {
        real.unlockSlotType(identifier, amount, visible, cosmetic);
        wrapped = null;
    }

    @Override
    public void lockSlotType(String identifier) {
        real.lockSlotType(identifier);
        wrapped = null;
    }

    @Override
    public void processSlots() {
        real.processSlots();
    }

    @Override
    public int getFortuneBonus() {
        return real.getFortuneBonus();
    }

    @Override
    public void growSlotType(String identifier, int amount) {
        real.growSlotType(identifier, amount);
    }

    @Override
    public void shrinkSlotType(String identifier, int amount) {
        real.shrinkSlotType(identifier, amount);
    }

    public static final class SealedStacksView implements ICurioStacksHandler {

        private final ICurioStacksHandler real;
        @Nullable
        private SealedDynamicView stacks;

        SealedStacksView(ICurioStacksHandler real) {
            this.real = real;
        }

        @Override
        public IDynamicStackHandler getStacks() {
            IDynamicStackHandler current = real.getStacks();
            SealedDynamicView view = stacks;
            if (view == null || view.real != current) {
                // 真的槽位处理器换了对象（扩缩容时可能重建）就跟着换
                view = new SealedDynamicView(current);
                stacks = view;
            }
            return view;
        }

        @Override
        public IDynamicStackHandler getCosmeticStacks() {
            // 装饰槽本来就不生效，不遮
            return real.getCosmeticStacks();
        }

        @Override
        public NonNullList<Boolean> getRenders() {
            return real.getRenders();
        }

        // Curios 的 tick 只对「生效」的格子做去属性、onUnequip，不转发就全当不生效，压制形同虚设
        @Override
        public NonNullList<Boolean> getActiveStates() {
            return real.getActiveStates();
        }

        @Override
        public void updateActiveState(int index) {
            real.updateActiveState(index);
        }

        @Override
        public boolean canToggleRendering() {
            return real.canToggleRendering();
        }

        @Override
        public ICurio.DropRule getDropRule() {
            return real.getDropRule();
        }

        @Override
        public int getSlots() {
            return real.getSlots();
        }

        @Override
        public boolean isVisible() {
            return real.isVisible();
        }

        @Override
        public boolean hasCosmetic() {
            return real.hasCosmetic();
        }

        @Override
        public CompoundTag serializeNBT() {
            return real.serializeNBT();
        }

        @Override
        public void deserializeNBT(CompoundTag nbt) {
            real.deserializeNBT(nbt);
        }

        @Override
        public String getIdentifier() {
            return real.getIdentifier();
        }

        @Override
        public Map<ResourceLocation, AttributeModifier> getModifiers() {
            return real.getModifiers();
        }

        @Override
        public Set<AttributeModifier> getPermanentModifiers() {
            return real.getPermanentModifiers();
        }

        @Override
        public Set<AttributeModifier> getCachedModifiers() {
            return real.getCachedModifiers();
        }

        @Override
        public Collection<AttributeModifier> getModifiersByOperation(AttributeModifier.Operation operation) {
            return real.getModifiersByOperation(operation);
        }

        @Override
        public void addTransientModifier(AttributeModifier modifier) {
            real.addTransientModifier(modifier);
        }

        @Override
        public void addPermanentModifier(AttributeModifier modifier) {
            real.addPermanentModifier(modifier);
        }

        @Override
        public void removeModifier(ResourceLocation id) {
            real.removeModifier(id);
        }

        @Override
        public void clearModifiers() {
            real.clearModifiers();
        }

        @Override
        public void clearCachedModifiers() {
            real.clearCachedModifiers();
        }

        @Override
        public void copyModifiers(ICurioStacksHandler other) {
            real.copyModifiers(other instanceof SealedStacksView view ? view.real : other);
        }

        @Override
        public void update() {
            real.update();
        }

        @Override
        public CompoundTag getSyncTag() {
            return real.getSyncTag();
        }

        @Override
        public void applySyncTag(CompoundTag tag) {
            real.applySyncTag(tag);
        }

        @Override
        public int getSizeShift() {
            return real.getSizeShift();
        }

        @Override
        public void grow(int amount) {
            real.grow(amount);
        }

        @Override
        public void shrink(int amount) {
            real.shrink(amount);
        }
    }

    // 对「被压制、真格非空」的格子写空栈直接忽略：防以后的 Curios 把读到的空写回去，那就真丢了
    public static final class SealedDynamicView implements IDynamicStackHandler {

        final IDynamicStackHandler real;

        SealedDynamicView(IDynamicStackHandler real) {
            this.real = real;
        }

        boolean masked(int slot) {
            return slot >= 0 && slot < real.getSlots() && !visible(real.getStackInSlot(slot));
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            ItemStack stack = real.getStackInSlot(slot);
            return visible(stack) ? stack : ItemStack.EMPTY;
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            if (stack.isEmpty() && masked(slot)) {
                if (!warnedWrite) {
                    warnedWrite = true;
                    LOGGER.warn("Ignored a write of an empty stack into a sealed curio slot (slot {}); the item stays where it is.", slot);
                }
                return;
            }
            real.setStackInSlot(slot, stack);
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return masked(slot) ? ItemStack.EMPTY : real.extractItem(slot, amount, simulate);
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return real.insertItem(slot, stack, simulate);
        }

        @Override
        public void setPreviousStackInSlot(int slot, @NotNull ItemStack stack) {
            real.setPreviousStackInSlot(slot, stack);
        }

        @Override
        public ItemStack getPreviousStackInSlot(int slot) {
            return real.getPreviousStackInSlot(slot);
        }

        @Override
        public int getSlots() {
            return real.getSlots();
        }

        @Override
        public int getSlotLimit(int slot) {
            return real.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return real.isItemValid(slot, stack);
        }

        @Override
        public void grow(int amount) {
            real.grow(amount);
        }

        @Override
        public void shrink(int amount) {
            real.shrink(amount);
        }

        @Override
        public CompoundTag serializeNBT(HolderLookup.Provider provider) {
            return real.serializeNBT(provider);
        }

        @Override
        public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
            real.deserializeNBT(provider, nbt);
        }
    }

    List<String> maskedSlots() {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, ICurioStacksHandler> entry : getCurios().entrySet()) {
            SealedDynamicView view = (SealedDynamicView) entry.getValue().getStacks();
            for (int i = 0; i < view.getSlots(); i++) {
                if (view.masked(i)) {
                    out.add(entry.getKey() + "#" + i);
                }
            }
        }
        return out;
    }
}
