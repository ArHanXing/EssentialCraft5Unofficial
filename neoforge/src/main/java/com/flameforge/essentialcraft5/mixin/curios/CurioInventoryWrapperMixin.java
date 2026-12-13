package com.flameforge.essentialcraft5.mixin.curios;

import com.flameforge.essentialcraft5.compat.curio.CurioSeal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

// 持有者被压制时在返回处过滤：不在豁免标签里的去掉，findFirstCurio 接着找下一个，时运、抢夺按豁免的那几件重算；正在死亡时照样过滤，免死类饰品在死亡事件里查。
// 只注最里层的四个查询，别的重载和 api 里的默认方法 isEquipped 都转调它们；Curios 按游戏刻缓存的是过滤前的结果，命中缓存的也经过这里。
// remap = false：目标都是 Curios 自己声明的方法，写明文名，描述符里的类名写 Mojmap；处理方法不是 static。
// getEquippedCurios() / getCurios() 不过滤：Curios 自己和墓碑、自动装备、仓储类模组拿它们存取物品，遮了会丢东西。
@Mixin(targets = "top.theillusivec4.curios.common.capability.CurioInventoryCapability", remap = false)
public abstract class CurioInventoryWrapperMixin {

    @Unique
    private ICuriosItemHandler ec5$self() {
        return (ICuriosItemHandler) (Object) this;
    }

    @Inject(method = "findFirstCurio(Ljava/util/function/Predicate;ZLjava/lang/String;)Ljava/util/Optional;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private void ec5$filterFirst(Predicate<ItemStack> filter, boolean includeInactive, String cacheKey,
                                 CallbackInfoReturnable<Optional<SlotResult>> cir) {
        Optional<SlotResult> filtered = CurioSeal.filterFirst(ec5$self(), cir.getReturnValue(), filter, includeInactive);
        if (filtered != null) {
            cir.setReturnValue(filtered);
        }
    }

    @Inject(method = {
            "findCurios(Ljava/util/function/Predicate;ZLjava/lang/String;)Ljava/util/List;",
            "findCurios(Z[Ljava/lang/String;)Ljava/util/List;"},
            at = @At("RETURN"), cancellable = true, require = 0)
    private void ec5$filterAll(CallbackInfoReturnable<List<SlotResult>> cir) {
        List<SlotResult> filtered = CurioSeal.filterAll(ec5$self(), cir.getReturnValue());
        if (filtered != null) {
            cir.setReturnValue(filtered);
        }
    }

    @Inject(method = "findCurio(Ljava/lang/String;IZ)Ljava/util/Optional;", at = @At("RETURN"), cancellable = true, require = 0)
    private void ec5$filterSlot(CallbackInfoReturnable<Optional<SlotResult>> cir) {
        Optional<SlotResult> filtered = CurioSeal.filterSlot(ec5$self(), cir.getReturnValue());
        if (filtered != null) {
            cir.setReturnValue(filtered);
        }
    }

    @Inject(method = "getFortuneLevel(Lnet/minecraft/world/level/storage/loot/LootContext;)I", at = @At("RETURN"), cancellable = true, require = 0)
    private void ec5$filterFortune(LootContext lootContext, CallbackInfoReturnable<Integer> cir) {
        Integer level = CurioSeal.filterFortune(ec5$self(), lootContext);
        if (level != null) {
            cir.setReturnValue(level);
        }
    }

    @Inject(method = "getLootingLevel(Lnet/minecraft/world/level/storage/loot/LootContext;)I", at = @At("RETURN"), cancellable = true, require = 0)
    private void ec5$filterLooting(LootContext lootContext, CallbackInfoReturnable<Integer> cir) {
        Integer level = CurioSeal.filterLooting(ec5$self(), lootContext);
        if (level != null) {
            cir.setReturnValue(level);
        }
    }
}
