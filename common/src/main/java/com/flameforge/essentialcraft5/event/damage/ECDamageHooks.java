package com.flameforge.essentialcraft5.event.damage;

import com.flameforge.essentialcraft5.mixin.damage.LivingEntityDamageAccess;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.jetbrains.annotations.Nullable;

import java.util.Stack;

public final class ECDamageHooks {
    private ECDamageHooks() {
    }

    /** 返回 true 表示这一下到此为止，actuallyHurt 整段跳过 */
    public static boolean fireHurt(LivingEntity entity, DamageSource source) {
        DamageContainer container = current(entity);
        if (container == null) {
            return false;
        }
        float before = container.getNewDamage();
        ECLivingHurtEvent event = NeoForge.EVENT_BUS.post(new ECLivingHurtEvent(entity, source, container, before));
        float after = event.isCanceled() ? 0F : event.getAmount();
        if (after <= 0F) {
            container.setNewDamage(0F);
            return true;
        }
        if (after != before) {
            container.setNewDamage(after);
        }
        return false;
    }

    // LivingIncomingDamageEvent 被取消时 hurt 直接 return，容器没弹出来；
    // 留在栈顶的话，外层还没结算完的那一下会接着拿它当自己的容器
    public static void dropCancelled(LivingEntity entity, DamageContainer container) {
        Stack<DamageContainer> stack = ((LivingEntityDamageAccess) entity).ec5$damageContainers();
        if (!stack.isEmpty() && stack.peek() == container) {
            stack.pop();
        } else {
            stack.remove(container);
        }
    }

    /** 正在结算的这一下；不在 hurt 里时为 null。Post 不带容器，按「这一下」记账时从这里取 */
    @Nullable
    public static DamageContainer current(LivingEntity entity) {
        Stack<DamageContainer> stack = ((LivingEntityDamageAccess) entity).ec5$damageContainers();
        return stack.isEmpty() ? null : stack.peek();
    }
}
