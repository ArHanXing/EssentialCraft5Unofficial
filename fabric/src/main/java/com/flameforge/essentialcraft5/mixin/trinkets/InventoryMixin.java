package com.flameforge.essentialcraft5.mixin.trinkets;

import java.util.function.Predicate;

import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketGameplay;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
abstract class InventoryMixin implements Container {
    @Inject(method = "contains(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"), cancellable = true, require = 1)
    private void ec5$containsStack(ItemStack sought, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() && !sought.isEmpty() && TrinketGameplay.contains(((Inventory) (Object) this).player,
                stack -> ItemStack.isSameItemSameTags(stack, sought))) {
            result.setReturnValue(true);
        }
    }

    @Inject(method = "contains(Lnet/minecraft/tags/TagKey;)Z", at = @At("RETURN"), cancellable = true, require = 1)
    private void ec5$containsTag(TagKey<Item> tag, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() && TrinketGameplay.contains(((Inventory) (Object) this).player, stack -> stack.is(tag))) {
            result.setReturnValue(true);
        }
    }

    // 1.20.1 由 Container 给出默认实现，Inventory 自身没有可注入的方法体。
    @Override
    public boolean hasAnyMatching(Predicate<ItemStack> test) {
        return Container.super.hasAnyMatching(test) || TrinketGameplay.contains(((Inventory) (Object) this).player, test);
    }
}
