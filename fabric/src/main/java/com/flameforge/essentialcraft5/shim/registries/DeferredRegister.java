package com.flameforge.essentialcraft5.shim.registries;

import com.flameforge.essentialcraft5.shim.bus.api.IEventBus;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

public class DeferredRegister<T> {
    private final ResourceKey<? extends Registry<T>> key;
    private final String namespace;
    private final Set<ResourceLocation> names = new HashSet<>();
    private final List<Consumer<RegisterEvent>> pending = new ArrayList<>();
    private boolean attached;

    private DeferredRegister(ResourceKey<? extends Registry<T>> key, String namespace) {
        this.key = key;
        this.namespace = namespace;
    }

    public static <T> DeferredRegister<T> create(ResourceKey<? extends Registry<T>> key, String namespace) {
        return new DeferredRegister<>(key, namespace);
    }

    public static <T> DeferredRegister<T> create(Registry<T> registry, String namespace) {
        return create(registry.key(), namespace);
    }

    public static Blocks createBlocks(String namespace) {
        return new Blocks(namespace);
    }

    public static Items createItems(String namespace) {
        return new Items(namespace);
    }

    public static DataComponents createDataComponents(ResourceKey<Registry<DataComponentType<?>>> key, String namespace) {
        return new DataComponents(key, namespace);
    }

    protected ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(namespace, name);
    }

    protected <I extends T, D extends DeferredHolder<T, I>> D add(D ref, Supplier<? extends I> factory) {
        if (attached || !names.add(ref.getId())) {
            throw new IllegalStateException("重复或过晚的注册：" + ref.getKey());
        }
        pending.add(event -> ref.bind(event.put(key, ref.getId(), factory.get())));
        return ref;
    }

    public <I extends T> DeferredHolder<T, I> register(String name, Supplier<? extends I> factory) {
        return add(DeferredHolder.create(key, id(name)), factory);
    }

    public void register(IEventBus bus) {
        if (attached) {
            throw new IllegalStateException("重复绑定 " + key.location());
        }
        attached = true;
        RegisterEvent.enqueue(bus, key, event -> {
            pending.forEach(entry -> entry.accept(event));
            pending.clear();
        });
    }

    public static final class Blocks extends DeferredRegister<Block> {
        private Blocks(String namespace) {
            super(Registries.BLOCK, namespace);
        }

        @Override
        public <B extends Block> DeferredBlock<B> register(String name, Supplier<? extends B> factory) {
            return add(DeferredBlock.createBlock(id(name)), factory);
        }
    }

    public static final class Items extends DeferredRegister<Item> {
        private Items(String namespace) {
            super(Registries.ITEM, namespace);
        }

        @Override
        public <I extends Item> DeferredItem<I> register(String name, Supplier<? extends I> factory) {
            return add(new DeferredItem<>(id(name)), factory);
        }
    }

    public static final class DataComponents extends DeferredRegister<DataComponentType<?>> {
        private DataComponents(ResourceKey<Registry<DataComponentType<?>>> key, String namespace) {
            super(key, namespace);
        }

        public <D> DeferredHolder<DataComponentType<?>, DataComponentType<D>> registerComponentType(
                String name, UnaryOperator<DataComponentType.Builder<D>> build) {
            return register(name, () -> build.apply(DataComponentType.builder()).build());
        }
    }
}
