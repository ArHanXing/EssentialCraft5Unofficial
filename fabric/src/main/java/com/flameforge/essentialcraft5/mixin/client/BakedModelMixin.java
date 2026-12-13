package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.extensions.IBakedModelExtension;
import net.minecraft.client.resources.model.BakedModel;
import org.spongepowered.asm.mixin.Mixin;

// 编译期注入的扩展接口在游戏内也要挂到原版模型上。
@Mixin(BakedModel.class)
public interface BakedModelMixin extends IBakedModelExtension {
}
