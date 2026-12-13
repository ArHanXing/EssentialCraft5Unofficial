package com.flameforge.essentialcraft5.datagen;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;

import static com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper.unsupported;

// 方块注册会引用 self 和 none，只有生成战利品表时才调用。
public abstract class ECBlockLoot {
    public Holder<Enchantment> enchantment(ResourceKey<Enchantment> key) {
        throw unsupported();
    }

    public void self(Block block) {
        throw unsupported();
    }

    public void none(Block block) {
        throw unsupported();
    }

    public void silkTouchOnly(Block block) {
        throw unsupported();
    }

    public void table(Block block, LootTable.Builder table) {
        throw unsupported();
    }

    public LootTable.Builder silkTouchOr(Block block, LootPoolSingletonContainer.Builder<?> otherwise) {
        throw unsupported();
    }

    public void ore(Block block, ItemLike drop, float min, float max) {
        throw unsupported();
    }

    public void counted(Block block, ItemLike drop, float min, float max) {
        throw unsupported();
    }
}
