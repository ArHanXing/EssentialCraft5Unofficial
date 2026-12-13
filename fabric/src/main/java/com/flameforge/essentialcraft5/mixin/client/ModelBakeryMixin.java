package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.event.ModelEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import net.minecraft.client.resources.model.ModelBakery;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelBakery.class)
abstract class ModelBakeryMixin {
    // 花纹和本体可能按任意次序烘焙，须等整张表齐了，在方块状态缓存建立前替换。
    @Inject(method = "bakeModels", at = @At("RETURN"), require = 1)
    private void ec5$wrapModels(CallbackInfo ci) {
        ModelBakery bakery = (ModelBakery) (Object) this;
        ShimLoading.MOD_BUS.post(new ModelEvent.ModifyBakingResult(bakery.getBakedTopLevelModels(), bakery));
    }
}
