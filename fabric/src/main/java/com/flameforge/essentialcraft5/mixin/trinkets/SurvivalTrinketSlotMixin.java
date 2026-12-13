package com.flameforge.essentialcraft5.mixin.trinkets;

import com.flameforge.essentialcraft5.shim.core.trinkets.SealedTrinketInventory;
import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSeal;
import dev.emi.trinkets.SurvivalTrinketSlot;
import dev.emi.trinkets.api.TrinketInventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SurvivalTrinketSlot.class)
abstract class SurvivalTrinketSlotMixin extends Slot implements TrinketSeal.SlotHook {
    @Shadow @Final @Mutable private TrinketInventory trinketInventory;

    private SurvivalTrinketSlotMixin() {
        super(null, 0, 0, 0);
    }

    // 封禁时重建背包也要显示真物品，父类和饰品槽各持有一份容器引用。
    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void ec5$realInventory(CallbackInfo callback) {
        if (trinketInventory instanceof SealedTrinketInventory masked) {
            trinketInventory = masked.real();
            ((SlotAccessor) this).ec5$setTrinketContainer(trinketInventory);
        }
    }

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true, require = 1)
    private void ec5$lockPlace(ItemStack stack, CallbackInfoReturnable<Boolean> callback) {
        if (TrinketSeal.isSealed(trinketInventory.getComponent().getEntity())) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "mayPickup", at = @At("HEAD"), cancellable = true, require = 1)
    private void ec5$lockPickup(Player player, CallbackInfoReturnable<Boolean> callback) {
        if (TrinketSeal.isSealed(trinketInventory.getComponent().getEntity())) {
            callback.setReturnValue(false);
        }
    }

    // 创造模式直接写整格，不会询问 mayPlace。
    @Override
    public void setByPlayer(ItemStack stack) {
        if (!TrinketSeal.isSealed(trinketInventory.getComponent().getEntity())) {
            super.setByPlayer(stack);
        }
    }

    @Override
    public void setByPlayer(ItemStack stack, ItemStack previous) {
        if (!TrinketSeal.isSealed(trinketInventory.getComponent().getEntity())) {
            super.setByPlayer(stack, previous);
        }
    }
}
