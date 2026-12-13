package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.AnvilUpdateEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.AnvilRepairEvent;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilMenu.class)
abstract class AnvilMenuMixin extends ItemCombinerMenu {
    @Shadow @Final private DataSlot cost;
    @Shadow private String itemName;
    @Shadow private int repairItemCountCost;

    @Unique private static final ThreadLocal<Float> essentialcraft5$chance = new ThreadLocal<>();

    protected AnvilMenuMixin(MenuType<?> type, int id, Inventory inventory, ContainerLevelAccess access) {
        super(type, id, inventory, access);
    }

    @Inject(method = "createResult", at = @At(value = "FIELD", target = "Lnet/minecraft/world/inventory/AnvilMenu;repairItemCountCost:I",
            opcode = Opcodes.PUTFIELD, ordinal = 0, shift = At.Shift.AFTER), cancellable = true, require = 1)
    private void essentialcraft5$update(CallbackInfo ci) {
        ItemStack left = inputSlots.getItem(0);
        ItemStack right = inputSlots.getItem(1);
        int base = left.getBaseRepairCost() + (right.isEmpty() ? 0 : right.getBaseRepairCost());
        var event = new AnvilUpdateEvent(left, right, itemName, base, player);
        boolean denied = ShimLoading.GAME_BUS.post(event);
        if (!denied && event.getOutput().isEmpty()) {
            return;
        }
        resultSlots.setItem(0, denied ? ItemStack.EMPTY : event.getOutput());
        repairItemCountCost = denied ? 0 : event.getMaterialCost();
        cost.set(denied ? 0 : event.getCost());
        broadcastChanges();
        ci.cancel();
    }

    @WrapMethod(method = "onTake", require = 1)
    private void essentialcraft5$take(Player player, ItemStack output, Operation<Void> original) {
        Float previous = essentialcraft5$chance.get();
        try {
            original.call(player, output);
        } finally {
            if (previous == null) {
                essentialcraft5$chance.remove();
            } else {
                essentialcraft5$chance.set(previous);
            }
        }
    }

    @Inject(method = "onTake", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/Container;setItem(ILnet/minecraft/world/item/ItemStack;)V", ordinal = 0), require = 1)
    private void essentialcraft5$repair(Player player, ItemStack output, CallbackInfo ci) {
        var event = new AnvilRepairEvent(player, inputSlots.getItem(0), inputSlots.getItem(1), output);
        ShimLoading.GAME_BUS.post(event);
        essentialcraft5$chance.set(event.getBreakChance());
    }

    // onTake 通过静态回调处理铁砧损坏，回调名保留中间映射。
    @ModifyConstant(method = "method_24922", constant = @Constant(floatValue = 0.12F), require = 1)
    private static float essentialcraft5$breakChance(float original) {
        Float value = essentialcraft5$chance.get();
        return value == null ? original : value;
    }
}
