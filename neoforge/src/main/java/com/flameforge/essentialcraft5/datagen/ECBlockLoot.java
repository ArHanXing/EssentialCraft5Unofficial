package com.flameforge.essentialcraft5.datagen;

import com.flameforge.essentialcraft5.registry.ECBlocks;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.Set;
import java.util.stream.Collectors;

// 原作的掉落全写在代码里，1.20.1 每个方块都要有战利品表：getKnownBlocks 返回全部方块，漏写一个 datagen 就报错。
// BlockLootSubProvider 的工具方法大多是 protected，这里包一层 public 给 BlockSpec 的 lambda 用。
public class ECBlockLoot extends BlockLootSubProvider {

    public ECBlockLoot(HolderLookup.Provider registries) {
        super(Set.of(), FeatureFlags.REGISTRY.allFlags(), registries);
    }

    @Override
    protected void generate() {
        for (ECBlocks.Entry entry : ECBlocks.entries()) {
            entry.spec().lootGen().generate(this, entry.block().get());
        }
    }

    @Override
    protected Iterable<Block> getKnownBlocks() {
        return ECBlocks.all().stream().map(DeferredBlock::get).collect(Collectors.toList());
    }

    public Holder<Enchantment> enchantment(ResourceKey<Enchantment> key) {
        return registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    public void self(Block block) {
        dropSelf(block);
    }

    public void none(Block block) {
        add(block, LootTable.lootTable());
    }

    public void silkTouchOnly(Block block) {
        dropWhenSilkTouch(block);
    }

    public void table(Block block, LootTable.Builder table) {
        add(block, table);
    }

    public LootTable.Builder silkTouchOr(Block block, LootPoolSingletonContainer.Builder<?> otherwise) {
        return createSilkTouchDispatchTable(block, applyExplosionDecay(block, otherwise));
    }

    // 原作的时运公式各不相同，要精确还原时在模块里自己拼表，用 table
    public void ore(Block block, ItemLike drop, float min, float max) {
        add(block, silkTouchOr(block, LootItem.lootTableItem(drop)
                .apply(SetItemCountFunction.setCount(UniformGenerator.between(min, max)))
                .apply(ApplyBonusCount.addOreBonusCount(enchantment(Enchantments.FORTUNE)))));
    }

    public void counted(Block block, ItemLike drop, float min, float max) {
        add(block, LootTable.lootTable().withPool(applyExplosionCondition(block,
                net.minecraft.world.level.storage.loot.LootPool.lootPool().add(LootItem.lootTableItem(drop)
                        .apply(SetItemCountFunction.setCount(UniformGenerator.between(min, max)))))));
    }
}
