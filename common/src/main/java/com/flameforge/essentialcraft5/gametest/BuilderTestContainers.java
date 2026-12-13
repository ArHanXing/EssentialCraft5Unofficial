package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.data.StackData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

// 只在 BuilderUpgradeTests 的 batch 里打开（@BeforeBatch 开、@AfterBatch 关），关着时什么都不给，游戏里不起作用。
// 测的是随身容器取料的通用路径，游戏里装真的背包类模组时走的也是这条。
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class BuilderTestContainers {

    public static volatile boolean enabled;

    // 物品能力每次查询都现取，容器里的东西得跟着物品对象走；ItemStack 不覆写 equals，弱表按对象认
    private static final Map<ItemStack, IItemHandler> HANDLERS = Collections.synchronizedMap(new WeakHashMap<>());

    private BuilderTestContainers() {
    }

    @SubscribeEvent
    public static void onBuilderTestRegisterCaps(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.ItemHandler.ITEM, (stack, context) -> provide(stack, 0), Items.BUNDLE, Items.PAPER);
        event.registerItem(Capabilities.ItemHandler.ITEM, (stack, context) -> provide(stack, 1), Items.WRITABLE_BOOK);
        event.registerItem(Capabilities.ItemHandler.ITEM, (stack, context) -> provide(stack, 2), Items.KNOWLEDGE_BOOK);
    }

    public static IItemHandler handler(ItemStack container) {
        return ECCapabilities.items(container).orElseThrow(() -> new IllegalStateException("不是测试容器：" + container));
    }

    private static @Nullable IItemHandler provide(ItemStack stack, int kind) {
        if (!enabled) {
            return null;
        }
        return HANDLERS.computeIfAbsent(stack, s -> create(kind));
    }

    private static IItemHandler create(int kind) {
        return switch (kind) {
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
                        StackData.edit(out, tag -> tag.putBoolean("tampered", true));
                    }
                    return out;
                }
            };
            default -> new ItemStackHandler(9);
        };
    }
}
