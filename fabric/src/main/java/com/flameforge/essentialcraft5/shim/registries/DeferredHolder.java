package com.flameforge.essentialcraft5.shim.registries;

import com.mojang.datafixers.util.Either;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

public class DeferredHolder<R, T extends R> implements Supplier<T>, Holder<R> {
    private final ResourceKey<R> key;
    private volatile T value;

    protected DeferredHolder(ResourceKey<R> key) {
        this.key = key;
    }

    public static <R, T extends R> DeferredHolder<R, T> create(ResourceKey<? extends Registry<R>> registry,
                                                                ResourceLocation name) {
        return new DeferredHolder<>(ResourceKey.create(registry, name));
    }

    public ResourceLocation getId() {
        return key.location();
    }

    public ResourceKey<R> getKey() {
        return key;
    }

    void bind(T entry) {
        if (value != null) {
            throw new IllegalStateException("重复注册 " + key);
        }
        value = Objects.requireNonNull(entry);
    }

    @SuppressWarnings("unchecked")
    private Optional<Holder.Reference<R>> reference() {
        Registry<R> registry = (Registry<R>) BuiltInRegistries.REGISTRY.get(key.registry());
        return registry == null ? Optional.empty() : registry.getHolder(key);
    }

    @SuppressWarnings("unchecked")
    public static <V> Holder<V> canonical(Holder<V> holder) {
        if (holder instanceof DeferredHolder<?, ?> deferred) {
            // 存档编解码器要求注册表自身的引用，效果表也按引用匹配键。
            return (Holder<V>) deferred.reference()
                    .orElseThrow(() -> new IllegalStateException("找不到注册表引用 " + deferred.key));
        }
        return holder;
    }

    @Override
    public boolean isBound() {
        return value != null || reference().filter(Holder::isBound).isPresent();
    }

    @Override
    @SuppressWarnings("unchecked")
    public T get() {
        T result = value;
        if (result == null) {
            result = (T) reference().map(Holder::value)
                    .orElseThrow(() -> new IllegalStateException("尚未注册 " + key));
            value = result;
        }
        return result;
    }

    @Override
    public T value() {
        return get();
    }

    @Override
    public boolean is(ResourceLocation id) {
        return key.location().equals(id);
    }

    @Override
    public boolean is(ResourceKey<R> other) {
        return key == other;
    }

    @Override
    public boolean is(Predicate<ResourceKey<R>> predicate) {
        return predicate.test(key);
    }

    @Override
    public boolean is(TagKey<R> tag) {
        return reference().filter(holder -> holder.is(tag)).isPresent();
    }

    @Override
    public boolean is(Holder<R> other) {
        return other.is(key);
    }

    @Override
    public Stream<TagKey<R>> tags() {
        return reference().stream().flatMap(Holder::tags);
    }

    @Override
    public Either<ResourceKey<R>, R> unwrap() {
        return Either.left(key);
    }

    @Override
    public Optional<ResourceKey<R>> unwrapKey() {
        return Optional.of(key);
    }

    @Override
    public Kind kind() {
        return Kind.REFERENCE;
    }

    @Override
    public boolean canSerializeIn(HolderOwner<R> owner) {
        return reference().filter(holder -> holder.canSerializeIn(owner)).isPresent();
    }
}
