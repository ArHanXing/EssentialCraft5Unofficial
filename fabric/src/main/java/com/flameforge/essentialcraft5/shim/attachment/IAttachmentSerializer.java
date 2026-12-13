package com.flameforge.essentialcraft5.shim.attachment;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.Tag;

public interface IAttachmentSerializer<N extends Tag, T> {
    T read(IAttachmentHolder holder, N tag, HolderLookup.Provider registries);

    N write(T data, HolderLookup.Provider registries);
}
