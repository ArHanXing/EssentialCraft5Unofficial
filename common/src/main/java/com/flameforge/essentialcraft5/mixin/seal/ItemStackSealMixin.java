package com.flameforge.essentialcraft5.mixin.seal;

import com.flameforge.essentialcraft5.entity.boss.seal.CalamitySeal;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import org.spongepowered.asm.mixin.Mixin;

// 先照默认实现取值（含附魔等级事件）再按封印过滤，封印因此排在所有事件监听之后。
// EnchantmentHelper.getItemEnchantmentLevel、runIterationOnItem 两个重载、hasTag 在 NeoForge 里都转到这两个方法。
@Mixin(value = ItemStack.class, remap = false)
public abstract class ItemStackSealMixin implements IItemStackExtension {

    @Override
    public int getEnchantmentLevel(Holder<Enchantment> enchantment) {
        ItemStack self = (ItemStack) (Object) this;
        return CalamitySeal.level(self, enchantment, CalamitySeal.unsealedLevel(self, enchantment));
    }

    @Override
    public ItemEnchantments getAllEnchantments(HolderLookup.RegistryLookup<Enchantment> lookup) {
        ItemStack self = (ItemStack) (Object) this;
        return CalamitySeal.filterEffects(self, CalamitySeal.unsealedEnchantments(self, lookup));
    }
}
