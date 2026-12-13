package com.flameforge.essentialcraft5.shim.attachment;

import com.flameforge.essentialcraft5.shim.registries.NeoForgeRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;

public final class AttachmentStore {
    public interface Access {
        AttachmentStore ec5$attachments();
    }

    private final IAttachmentHolder holder;
    private final Entity entity;
    private final Map<AttachmentType<?>, Object> values = new IdentityHashMap<>();
    private CompoundTag stored = new CompoundTag();

    public AttachmentStore(IAttachmentHolder holder, Entity entity) {
        this.holder = holder;
        this.entity = entity;
    }

    public void load(CompoundTag tag) {
        values.clear();
        stored = tag.copy();
    }

    @SuppressWarnings("unchecked")
    public <T> T get(AttachmentType<T> type) {
        T value = (T) values.get(type);
        if (value == null) {
            String key = NeoForgeRegistries.nameOf(type);
            Tag data = stored.get(key);
            value = data == null || type.serializer() == null ? type.factory().get()
                    : read(type.serializer(), data);
            values.put(type, Objects.requireNonNull(value));
            stored.remove(key);
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    private <T, N extends Tag> T read(IAttachmentSerializer<N, T> serializer, Tag data) {
        return serializer.read(holder, (N) data, entity.registryAccess());
    }

    public CompoundTag save() {
        // 没有读取过的附件（包括其他模组的键）原样保留。
        CompoundTag result = stored.copy();
        values.forEach((type, value) -> saveEntry(result, type, value));
        return result;
    }

    @SuppressWarnings("unchecked")
    private <T> void saveEntry(CompoundTag result, AttachmentType<T> type, Object value) {
        if (type.serializer() != null) {
            Tag data = type.serializer().write((T) value, entity.registryAccess());
            if (data != null) {
                result.put(NeoForgeRegistries.nameOf(type), data);
            }
        }
    }
}
