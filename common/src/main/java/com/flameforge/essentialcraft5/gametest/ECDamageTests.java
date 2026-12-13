package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.event.damage.ECLivingHurtEvent;
import com.flameforge.essentialcraft5.mixin.damage.LivingEntityDamageAccess;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.Stack;
import java.util.function.Supplier;

// 监听器会从实体的容器栈顶取这一下，所以发之前先把新容器压到栈上、发完弹掉，和真挨一下时一样
public final class ECDamageTests {

    private ECDamageTests() {
    }

    public static LivingIncomingDamageEvent incoming(LivingEntity entity, DamageSource source, float amount) {
        DamageContainer container = new DamageContainer(source, amount);
        return within(entity, container, () -> NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(entity, container)));
    }

    public static ECLivingHurtEvent hurt(LivingEntity entity, DamageSource source, float amount) {
        DamageContainer container = new DamageContainer(source, amount);
        return within(entity, container, () -> NeoForge.EVENT_BUS.post(new ECLivingHurtEvent(entity, source, container, amount)));
    }

    // amount 是护甲之后、扣伤害吸收之前的数；吸收值要先放开上限再设
    public static LivingDamageEvent.Pre pre(LivingEntity entity, DamageSource source, float amount) {
        DamageContainer container = new DamageContainer(source, amount);
        return within(entity, container, () -> NeoForge.EVENT_BUS.post(new LivingDamageEvent.Pre(entity, container)));
    }

    // 只发事件，不真的改生命和吸收值
    public static LivingDamageEvent.Post post(LivingEntity entity, DamageSource source, float health, float absorbed) {
        DamageContainer container = new DamageContainer(source, health + absorbed);
        if (absorbed > 0F) {
            container.setReduction(DamageContainer.Reduction.ABSORPTION, absorbed);
        }
        return within(entity, container, () -> NeoForge.EVENT_BUS.post(new LivingDamageEvent.Post(entity, container)));
    }

    public static LivingDamageEvent.Post post(LivingEntity entity, DamageSource source, float health) {
        return post(entity, source, health, 0F);
    }

    // 1.21.1 的吸收值上限是属性、默认 0，不放开的话 setAbsorptionAmount 会被夹成 0
    public static void allowAbsorption(LivingEntity entity, float absorption) {
        entity.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(Math.max(2048D, absorption));
        entity.setAbsorptionAmount(absorption);
    }

    private static <T> T within(LivingEntity entity, DamageContainer container, Supplier<T> post) {
        Stack<DamageContainer> stack = ((LivingEntityDamageAccess) entity).ec5$damageContainers();
        stack.push(container);
        try {
            return post.get();
        } finally {
            stack.remove(container);
        }
    }
}
