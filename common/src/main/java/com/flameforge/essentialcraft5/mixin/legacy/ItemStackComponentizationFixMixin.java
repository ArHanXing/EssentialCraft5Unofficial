package com.flameforge.essentialcraft5.mixin.legacy;

import com.mojang.serialization.Dynamic;
import net.minecraft.util.datafix.fixes.ItemStackComponentizationFix;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 元素水晶 1.20.1 把尺寸和四元素写在不带 id 的 BlockEntityTag 里，原样搬进 block_entity_data 会校验不过、整个丢掉；
 * 在原版处理之前挪进水晶组件。组件 id 和字段名（size、fire、water、earth、air）跟着旧键走，不能改
 */
@Mixin(ItemStackComponentizationFix.class)
public abstract class ItemStackComponentizationFixMixin {

    private static final String CRYSTAL_ITEM = "essentialcraft5:elemental_crystal";
    private static final String CRYSTAL_COMPONENT = "essentialcraft5:crystal";

    @Inject(method = "fixItemStack", at = @At("HEAD"))
    private static void ec5$crystal(@Coerce Object data, Dynamic<?> root, CallbackInfo ci) {
        ItemStackDataAccessor stack = (ItemStackDataAccessor) data;
        if (!CRYSTAL_ITEM.equals(stack.ec5$item())) {
            return;
        }
        Dynamic<?> tag = stack.ec5$tag();
        tag.get("BlockEntityTag").result().ifPresent(crystal -> {
            stack.ec5$setComponent(CRYSTAL_COMPONENT, crystal);
            stack.ec5$setTag(tag.remove("BlockEntityTag"));
        });
    }
}
