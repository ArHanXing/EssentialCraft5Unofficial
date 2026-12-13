package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.effect.ArmorShredEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.function.Supplier;

// 原作 Potion 的 isBadEffect 为 true → HARMFUL，false → BENEFICIAL；没有自己逻辑的效果用 simple，不用写类。
// 图标放 textures/mob_effect/注册名.png（18×18，原作的图集按格子切出来），RegistryFrameworkTests 会查注册了的效果都有图标和中英文名字。
// 要带属性修饰符用 MobEffect#addAttributeModifier（等级自动乘），不要每 tick 改属性；药水效果只在没有或快到期时刷新。
// mru_corruption 仍在 ECMRUCU 里用 RegisterEvent 注册，注册名不变。
public final class ECEffects {

    private ECEffects() {
    }

    /** 由 ECRegistries.register() 调，只为触发类加载 */
    static void init() {
    }

    // 谁加的都一样生效，事件在 effect/EffectEvents；都是负面效果，牛奶和净化清得掉，对状态效果免疫的首领不吃

    // 取消的是 LivingEntity#heal，直接 setHealth 的拦不住
    public static final DeferredHolder<MobEffect, MobEffect> CORROSION = simple("corrosion", MobEffectCategory.HARMFUL, 0x7FB24A);
    public static final DeferredHolder<MobEffect, ArmorShredEffect> ARMOR_SHRED = register("armor_shred", ArmorShredEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> BISECTED = simple("bisected", MobEffectCategory.HARMFUL, 0xF040E8);
    // 管末影人 / 潜影贝的瞬移、末影珍珠、紫颂果；指令、传送门、别的模组的传送不管
    public static final DeferredHolder<MobEffect, MobEffect> ANCHORED = simple("anchored", MobEffectCategory.HARMFUL, 0x6E5AB4);

    // 矩阵过滤模块不拦的效果：辐射、MRU 腐化、心智悖论、锚定，免得「拦下的效果记成矩阵损伤 → 矩阵损伤又带来这些效果」绕成圈。
    // MRU 腐化、心智悖论现在是矩阵后遗症，旧效果只为存档兼容还注册着，留在标签里免得 /effect 给的被拦下记账。
    public static final TagKey<MobEffect> UNFILTERABLE = TagKey.create(Registries.MOB_EFFECT, EssentialCraft5.id("unfilterable"));

    public static <E extends MobEffect> DeferredHolder<MobEffect, E> register(String name, Supplier<E> effect) {
        return ECRegistries.MOB_EFFECTS.register(name, effect);
    }

    // MobEffect 的构造器是 protected，所以给一个空子类
    public static DeferredHolder<MobEffect, MobEffect> simple(String name, MobEffectCategory category, int color) {
        return register(name, () -> new SimpleEffect(category, color));
    }

    public static final class SimpleEffect extends MobEffect {

        public SimpleEffect(MobEffectCategory category, int color) {
            super(category, color);
        }
    }
}
