package com.flameforge.essentialcraft5.data;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// 自有数据默认都在 custom_data 里，这里只放旧档另有存法的（元素水晶）和改得太勤、整份复制吃不消的（物品 MRU）。
public final class ECDataComponents {

    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, EssentialCraft5.MODID);

    // 名字不能改：旧档迁移按这个 id 放
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CrystalData>> CRYSTAL =
            COMPONENTS.registerComponentType("crystal", builder -> builder
                    .persistent(CrystalData.CODEC)
                    .networkSynchronized(CrystalData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemMRU>> ITEM_MRU =
            COMPONENTS.registerComponentType("mru", builder -> builder
                    .persistent(ItemMRU.CODEC)
                    .networkSynchronized(ItemMRU.STREAM_CODEC));

    private ECDataComponents() {
    }

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
    }
}
