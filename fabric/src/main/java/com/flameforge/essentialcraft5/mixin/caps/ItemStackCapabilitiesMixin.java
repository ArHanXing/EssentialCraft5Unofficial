package com.flameforge.essentialcraft5.mixin.caps;

import com.flameforge.essentialcraft5.shim.common.capabilities.CapabilityDispatcher;
import com.flameforge.essentialcraft5.shim.common.capabilities.ICapabilityProviderImpl;
import com.flameforge.essentialcraft5.shim.common.extensions.IForgeItemStack;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemStack.class)
abstract class ItemStackCapabilitiesMixin implements ICapabilityProviderImpl, IForgeItemStack {
    @Unique private CapabilityDispatcher ec5$dispatcher;

    @Override
    public InteractionResult onItemUseFirst(UseOnContext context) {
        return IForgeItemStack.super.onItemUseFirst(context);
    }

    @Override
    public boolean onDroppedByPlayer(Player player) {
        return IForgeItemStack.super.onDroppedByPlayer(player);
    }

    @Override
    public CapabilityDispatcher ec5$capabilities() {
        ItemStack stack = (ItemStack) (Object) this;
        if (stack.isEmpty()) {
            return ICapabilityProviderImpl.super.ec5$capabilities();
        }
        if (ec5$dispatcher == null) {
            ec5$dispatcher = CapabilityDispatcher.attach(ItemStack.class, stack);
        }
        return ec5$dispatcher;
    }
}
