package com.flameforge.essentialcraft5.item.armor;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

// 挨打时的处理全在 MRUShield，实现只说挡哪些、管几份、每点多少 MRU；新覆盖面另守三条：要有攻击者、不对自己和玩家、不从无尽晶体扣。
// 别的模块认 MRU 盔甲也看这个接口（全息投影的护甲破坏者对它改扣电 5 × mruPerDamage）。
public interface IMRUShieldArmor {

    // share 按二十分之几，可以是小数；extended 是新覆盖面：要有攻击者、不对玩家攻击者、不从无尽晶体扣
    record Coverage(double share, double priceMultiplier, boolean extended) {

        public Coverage {
            share = Double.isFinite(share) ? Math.max(0D, share) : 0D;
            priceMultiplier = Double.isFinite(priceMultiplier) ? Math.max(0D, priceMultiplier) : 1D;
        }

        public static Coverage standard(int share) {
            return new Coverage(share, 1D, false);
        }

        public Coverage scaled(double shareFactor, double priceFactor) {
            return new Coverage(share * shareFactor, priceMultiplier * priceFactor, extended);
        }
    }

    // 调用方已经排除了 bypasses_armor
    boolean shields(ItemStack stack, DamageSource source);

    /** 这个部位管的份额，按二十分之几（虚空、宅男都是头 3、胸 8、腿 6、靴 3） */
    int shieldShare(ArmorItem.Type type);

    /** 挡下的伤害每点花多少 MRU（0 阶原价；同调阶的降价、新覆盖面的加价放在 {@link Coverage#priceMultiplier()} 里） */
    int mruPerDamage(ItemStack stack);

    // MRUShield 已经排除了 bypasses_invulnerability 和 unshieldable；默认实现不挡 bypasses_armor
    @Nullable
    default Coverage coverage(ItemStack stack, DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_ARMOR) || !(stack.getItem() instanceof ArmorItem armor) || !shields(stack, source)) {
            return null;
        }
        return Coverage.standard(shieldShare(armor.getType()));
    }
}
