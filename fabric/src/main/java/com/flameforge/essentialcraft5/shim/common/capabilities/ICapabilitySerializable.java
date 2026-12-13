package com.flameforge.essentialcraft5.shim.common.capabilities;

import com.flameforge.essentialcraft5.shim.common.util.INBTSerializable;
import net.minecraft.nbt.Tag;

public interface ICapabilitySerializable<T extends Tag> extends ICapabilityProvider, INBTSerializable<T> {
}
