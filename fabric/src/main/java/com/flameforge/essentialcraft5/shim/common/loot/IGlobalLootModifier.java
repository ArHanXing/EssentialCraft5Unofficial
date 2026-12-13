package com.flameforge.essentialcraft5.shim.common.loot;

import com.mojang.serialization.MapCodec;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;

public interface IGlobalLootModifier {
    ObjectArrayList<ItemStack> apply(ObjectArrayList<ItemStack> loot, LootContext context);

    MapCodec<? extends IGlobalLootModifier> codec();
}
