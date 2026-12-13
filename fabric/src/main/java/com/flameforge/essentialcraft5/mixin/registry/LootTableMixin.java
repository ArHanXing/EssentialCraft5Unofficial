package com.flameforge.essentialcraft5.mixin.registry;

import com.flameforge.essentialcraft5.shim.core.loot.GlobalLoot;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Optional;
import java.util.function.Consumer;

@Mixin(LootTable.class)
abstract class LootTableMixin implements GlobalLoot.Identified {
    @Unique private ResourceLocation ec5$tableId;

    @Override
    public ResourceLocation ec5$id() {
        return ec5$tableId;
    }

    @Override
    public void ec5$id(ResourceLocation id) {
        ec5$tableId = id;
    }

    @Shadow @Final private Optional<ResourceLocation> randomSequence;

    @WrapOperation(method = {
            "getRandomItems(Lnet/minecraft/world/level/storage/loot/LootContext;Ljava/util/function/Consumer;)V",
            "getRandomItems(Lnet/minecraft/world/level/storage/loot/LootParams;JLjava/util/function/Consumer;)V"
    }, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/loot/LootTable;getRandomItemsRaw(Lnet/minecraft/world/level/storage/loot/LootContext;Ljava/util/function/Consumer;)V"), require = 2)
    private void ec5$modify(LootTable table, LootContext context, Consumer<ItemStack> output, Operation<Void> original) {
        GlobalLoot.generate(table, context, output, receiver -> original.call(table, context, receiver));
    }

    @Redirect(method = "getRandomItems(Lnet/minecraft/world/level/storage/loot/LootParams;Ljava/util/function/Consumer;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/loot/LootTable;getRandomItemsRaw(Lnet/minecraft/world/level/storage/loot/LootParams;Ljava/util/function/Consumer;)V"), require = 1)
    private void ec5$modifyParams(LootTable table, LootParams params, Consumer<ItemStack> output) {
        LootContext context = new LootContext.Builder(params).create(randomSequence);
        GlobalLoot.generate(table, context, output, receiver -> table.getRandomItemsRaw(context, receiver));
    }
}
