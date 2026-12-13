package com.flameforge.essentialcraft5.mixin.trinkets;

import java.util.function.Predicate;

import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketGameplay;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
abstract class InventoryMixin {
    @Inject(method = "contains(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"), cancellable = true, require = 1)
    private void ec5$containsStack(ItemStack sought, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() && !sought.isEmpty() && TrinketGameplay.contains(((Inventory) (Object) this).player,
                stack -> ItemStack.isSameItemSameComponents(stack, sought))) {
            result.setReturnValue(true);
        }
    }

    @Inject(method = "contains(Lnet/minecraft/tags/TagKey;)Z", at = @At("RETURN"), cancellable = true, require = 1)
    private void ec5$containsTag(TagKey<Item> tag, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() && TrinketGameplay.contains(((Inventory) (Object) this).player, stack -> stack.is(tag))) {
            result.setReturnValue(true);
        }
    }

    @Inject(method = "contains(Ljava/util/function/Predicate;)Z", at = @At("RETURN"), cancellable = true, require = 1)
    private void ec5$containsMatching(Predicate<ItemStack> test, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() && TrinketGameplay.contains(((Inventory) (Object) this).player, test)) {
            result.setReturnValue(true);
        }
    }
}
