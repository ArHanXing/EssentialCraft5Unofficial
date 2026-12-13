package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.CreativeVariants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;

// 原作靠 DummyCore 给每个模组建「方块」「物品」两页，这里照样；装饰另开第三页，塞进方块页会从 100 个变成 212 个。
// 装饰页没东西时原版自动不显示（CreativeModeTab.shouldDisplay）
public final class ECCreativeTabs {

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> BLOCKS = ECRegistries.CREATIVE_TABS.register("blocks",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + EssentialCraft5.MODID + ".blocks"))
                    .icon(() -> new ItemStack(ECBlocks.MOON_WELL.get()))
                    .displayItems((params, output) -> ECBlocks.entries().stream()
                            .filter(entry -> entry.spec().inCreativeTab() && !entry.spec().isDecoration())
                            .forEach(entry -> acceptBlock(entry, output)))
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> ITEMS = ECRegistries.CREATIVE_TABS.register("items",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + EssentialCraft5.MODID + ".items"))
                    .icon(() -> new ItemStack(ECItems.BOUND_GEM.get()))
                    .withTabsBefore(BLOCKS.getKey())
                    .displayItems((params, output) -> {
                        for (ECItems.Entry entry : ECItems.entries()) {
                            if (entry.spec().inCreativeTab() && !entry.spec().isDecoration()) {
                                acceptItem(entry, output);
                            }
                        }
                    })
                    .build());

    // 魔力凿还没注册时用拟态方块
    private static final ResourceLocation DECORATIONS_ICON = EssentialCraft5.id("magical_chisel");

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> DECORATIONS = ECRegistries.CREATIVE_TABS.register("decorations",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + EssentialCraft5.MODID + ".decorations"))
                    .icon(() -> BuiltInRegistries.ITEM.containsKey(DECORATIONS_ICON)
                            ? new ItemStack(BuiltInRegistries.ITEM.get(DECORATIONS_ICON))
                            : new ItemStack(ECRedstoneTools.MIMIC.get()))
                    .withTabsBefore(ITEMS.getKey())
                    .displayItems((params, output) -> {
                        for (ECItems.Entry entry : ECItems.entries()) {
                            if (entry.spec().inCreativeTab() && entry.spec().isDecoration()) {
                                acceptItem(entry, output);
                            }
                        }
                        ECBlocks.entries().stream()
                                .filter(entry -> entry.spec().inCreativeTab() && entry.spec().isDecoration())
                                .forEach(entry -> acceptBlock(entry, output));
                    })
                    .build());

    private ECCreativeTabs() {
    }

    private static void acceptBlock(ECBlocks.Entry entry, CreativeModeTab.Output output) {
        Item item = entry.block().get().asItem();
        if (item instanceof CreativeVariants variants) {
            variants.creativeVariants().forEach(output::accept);
        } else {
            output.accept(entry.block().get());
        }
    }

    private static void acceptItem(ECItems.Entry entry, CreativeModeTab.Output output) {
        Item item = entry.item().get();
        if (item instanceof CreativeVariants variants) {
            variants.creativeVariants().forEach(output::accept);
        } else {
            output.accept(item);
        }
    }

    static void init() {
    }
}
