package com.flameforge.essentialcraft5.mixin.seal;

import com.flameforge.essentialcraft5.entity.boss.seal.CalamitySeal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraftforge.common.extensions.IForgeItemStack;
import org.spongepowered.asm.mixin.Mixin;

import java.util.Map;

// ItemStack 自己没覆写这两个 Forge 接口默认方法，这里加的直接盖过默认方法，原版和直接调 getEnchantmentLevel / getAllEnchantments 的模组都走到这里。
// 方法名是 Forge 声明的、不混淆，remap = false；方法体里调原版方法照常写官方名，出 jar 时由 reobf 改成 SRG。
@Mixin(value = ItemStack.class, remap = false)
public abstract class ItemStackSealMixin implements IForgeItemStack {

    @Override
    public int getEnchantmentLevel(Enchantment enchantment) {
        ItemStack self = (ItemStack) (Object) this;
        return CalamitySeal.level(self, enchantment, self.getItem().getEnchantmentLevel(self, enchantment));
    }

    @Override
    public Map<Enchantment, Integer> getAllEnchantments() {
        ItemStack self = (ItemStack) (Object) this;
        return CalamitySeal.filterEffects(self, self.getItem().getAllEnchantments(self));
    }
}
