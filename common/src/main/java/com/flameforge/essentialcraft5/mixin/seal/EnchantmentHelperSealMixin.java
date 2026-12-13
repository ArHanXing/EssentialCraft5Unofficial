package com.flameforge.essentialcraft5.mixin.seal;

import com.flameforge.essentialcraft5.entity.boss.seal.CalamitySeal;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 天灾封印在 {@code EnchantmentHelper} 里的三处（{@link CalamitySeal}）：
 * <ul>
 *   <li>{@code getTagEnchantmentLevel}：直接查组件等级的模组也封；</li>
 *   <li>{@code getEnchantmentsForCrafting}（读整张附魔表）：去掉封着的，本人开着别的界面时不去；</li>
 *   <li>{@code setEnchantments}（写回附魔表）：写到被封的物品上时，把调用方没看见的那几条补回去，附魔不会因为封印丢掉。</li>
 * </ul>
 * {@code updateEnchantments} 自己直接读组件，不经过滤，不用管。运行时就是官方名，没有 refmap，{@code remap = false}。
 */
@Mixin(value = EnchantmentHelper.class, remap = false)
public abstract class EnchantmentHelperSealMixin {

    @Inject(method = "getTagEnchantmentLevel(Lnet/minecraft/core/Holder;Lnet/minecraft/world/item/ItemStack;)I",
            at = @At("RETURN"), cancellable = true)
    private static void ec5$sealTagLevel(Holder<Enchantment> enchantment, ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        int level = cir.getReturnValueI();
        int sealed = CalamitySeal.level(stack, enchantment, level);
        if (sealed != level) {
            cir.setReturnValue(sealed);
        }
    }

    @Inject(method = "getEnchantmentsForCrafting(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/enchantment/ItemEnchantments;",
            at = @At("RETURN"), cancellable = true)
    private static void ec5$sealTable(ItemStack stack, CallbackInfoReturnable<ItemEnchantments> cir) {
        ItemEnchantments enchantments = cir.getReturnValue();
        ItemEnchantments filtered = CalamitySeal.filterTable(stack, enchantments);
        if (filtered != enchantments) {
            cir.setReturnValue(filtered);
        }
    }

    /** 要补的时候带着补全的表重调一次、取消这一次（重调时没东西可补，照常写） */
    @Inject(method = "setEnchantments(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/enchantment/ItemEnchantments;)V",
            at = @At("HEAD"), cancellable = true)
    private static void ec5$sealRestore(ItemStack stack, ItemEnchantments enchantments, CallbackInfo ci) {
        ItemEnchantments fixed = CalamitySeal.restoreHidden(stack, enchantments);
        if (fixed != enchantments) {
            EnchantmentHelper.setEnchantments(stack, fixed);
            ci.cancel();
        }
    }
}
