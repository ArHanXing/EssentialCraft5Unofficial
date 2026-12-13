package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

// 能力在物品创建那一刻挂上，要先打开 enabled 再 new 物品。
// 书与笔是拒绝取出的处理器，知识之书是取出时给错东西的处理器（东西本身不丢）
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class BuilderTestContainers {

    private static final ResourceLocation KEY = EssentialCraft5.id("builder_test_container");

    public static volatile boolean enabled;

    private BuilderTestContainers() {
    }

    @SubscribeEvent
    public static void onBuilderTestAttachCaps(AttachCapabilitiesEvent<ItemStack> event) {
        if (!enabled) {
            return;
        }
        ItemStack stack = event.getObject();
        int kind;
        if (stack.is(Items.BUNDLE) || stack.is(Items.PAPER)) {
            kind = 0;
        } else if (stack.is(Items.WRITABLE_BOOK)) {
            kind = 1;
        } else if (stack.is(Items.KNOWLEDGE_BOOK)) {
            kind = 2;
        } else {
            return;
        }
        event.addCapability(KEY, new Provider(kind));
    }

    public static IItemHandler handler(ItemStack container) {
        return container.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(() -> new IllegalStateException("不是测试容器：" + container));
    }

    private static final class Provider implements ICapabilityProvider {
        private final LazyOptional<IItemHandler> handler;

        Provider(int kind) {
            ItemStackHandler inner = switch (kind) {
                case 1 -> new ItemStackHandler(9) {
                    @Override
                    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                        return ItemStack.EMPTY;
                    }
                };
                case 2 -> new ItemStackHandler(9) {
                    @Override
                    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                        ItemStack out = super.extractItem(slot, amount, simulate);
                        if (!out.isEmpty()) {
                            CompoundTag tag = new CompoundTag();
                            tag.putBoolean("tampered", true);
                            out.setTag(tag);
                        }
                        return out;
                    }
                };
                default -> new ItemStackHandler(9);
            };
            this.handler = LazyOptional.of(() -> inner);
        }

        @Override
        public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
            return cap == ForgeCapabilities.ITEM_HANDLER ? handler.cast() : LazyOptional.empty();
        }
    }
}
