package com.flameforge.essentialcraft5.mixin.curios;

import com.flameforge.essentialcraft5.compat.curio.CurioSeal;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// 压制开始那一刻 Curios 比对出「有 → 空」，会把空栈发给本人和旁观者，客户端的饰品栏就被刷空了（物品其实还在服务端）。
// 所以在构造器入口换物品参数：正处在服务端线程的遮罩作用域里、实体对得上、是功能槽（handlerType 0）的，换成真槽里的拷贝。
// 包是 record、字段是 final，构造完改不了，只能在入口换；remap = false，构造器是 Curios 自己声明的。
@Mixin(targets = "top.theillusivec4.curios.common.network.server.sync.SPacketSyncStack", remap = false)
public abstract class SPacketSyncStackMixin {

    @ModifyVariable(method = "<init>(ILjava/lang/String;ILnet/minecraft/world/item/ItemStack;ILnet/minecraft/nbt/CompoundTag;)V",
            at = @At("HEAD"), argsOnly = true, require = 0)
    private static ItemStack ec5$keepRealStack(ItemStack stack,
                                               @Local(argsOnly = true, ordinal = 0) int entityId,
                                               @Local(argsOnly = true) String curioId,
                                               @Local(argsOnly = true, ordinal = 1) int slotId,
                                               @Local(argsOnly = true, ordinal = 2) int handlerType) {
        if (handlerType != 0) {
            return stack;
        }
        ItemStack real = CurioSeal.realStackForSync(entityId, curioId, slotId);
        return real != null ? real : stack;
    }
}
