package com.flameforge.essentialcraft5.mixin.curios;

import com.flameforge.essentialcraft5.compat.curio.CurioSeal;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 压制开始那一刻 Curios 比对出「有 → 空」，会把空栈发给本人和旁观者，客户端的饰品栏就被刷空了（物品其实还在服务端）。
// 所以包构造完时，正处在服务端线程的遮罩作用域里、实体对得上、是功能槽（handlerType 0）的，把物品换回真槽里的拷贝。
// remap = false：字段和构造器都是 Curios 自己声明的；处理方法只收 CallbackInfo，不引用内部枚举 HandlerType。
@Mixin(targets = "top.theillusivec4.curios.common.network.server.sync.SPacketSyncStack", remap = false)
public abstract class SPacketSyncStackMixin {

    @Shadow
    private int entityId;
    @Shadow
    private int slotId;
    @Shadow
    private String curioId;
    @Shadow
    private ItemStack stack;
    @Shadow
    private int handlerType;

    @Inject(method = "<init>(ILjava/lang/String;ILnet/minecraft/world/item/ItemStack;"
            + "Ltop/theillusivec4/curios/common/network/server/sync/SPacketSyncStack$HandlerType;Lnet/minecraft/nbt/CompoundTag;)V",
            at = @At("RETURN"), require = 0)
    private void ec5$keepRealStack(CallbackInfo ci) {
        if (this.handlerType == 0) {
            ItemStack real = CurioSeal.realStackForSync(this.entityId, this.curioId, this.slotId);
            if (real != null) {
                this.stack = real;
            }
        }
    }
}
