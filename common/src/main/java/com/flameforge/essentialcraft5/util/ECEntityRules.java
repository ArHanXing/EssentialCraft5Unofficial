package com.flameforge.essentialcraft5.util;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

// 放这里不放 ECProtection：这是生物归属规则，不是权限探测；领地那一关另走 ECProtection.checkAsOwner。
// isSpared 谁的机器都不碰；belongsToOther 只差驯服 / 有主一项：主人就是机器主人时可以处理。
// 起名的、拴绳的、村民、玩家造的傀儡、认主的悦灵、装鞍的骆驼，机器主人自己的也不动：名字和拴绳是玩家表示别动，悦灵认的主可能是别人。
// 玩家不是谁的财产，也不该被机器当牲口处理，belongsToOther 对玩家一律返回 true；盔甲架、展示框走领地。
public final class ECEntityRules {

    // true：机器主人自己驯服的照常处理；false：驯服的一律不碰，belongsToOther 退化成 isSpared（玩家除外）
    public static final boolean TAMED_BY_MACHINE_OWNER_IS_OWN = true;

    private ECEntityRules() {
    }

    // 玩家、盔甲架、创造模式、旁观者不在名单里，调用处各自处理
    public static boolean isSpared(LivingEntity entity) {
        return alwaysSpared(entity) || isTamed(entity);
    }

    // machineOwner 传 ECProtection.actingOwner(machine)，别传 ECProtection.owner：单人里没记主人时它是 null，会把房主自己驯服的也当成别人的。
    // 驯服了却没记主人的（指令生成的驯服马之类）算别人的。
    public static boolean belongsToOther(LivingEntity entity, @Nullable UUID machineOwner) {
        if (entity instanceof Player) {
            return true;
        }
        if (alwaysSpared(entity)) {
            return true;
        }
        if (!isTamed(entity)) {
            return false;
        }
        if (!TAMED_BY_MACHINE_OWNER_IS_OWN || machineOwner == null) {
            return true;
        }
        return !machineOwner.equals(tamedOwner(entity));
    }

    @Nullable
    public static UUID tamedOwner(LivingEntity entity) {
        return entity instanceof OwnableEntity ownable ? ownable.getOwnerUUID() : null;
    }

    public static boolean isTamed(LivingEntity entity) {
        if (entity instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return true;
        }
        if (entity instanceof TamableAnimal tamable && tamable.isTame()) {
            return true;
        }
        // 骆驼的 isTamed() 恒为 true（原版不用驯服就能骑、拿仙人掌繁殖），野生的没记主人：只按上面的主人 UUID 算，否则机器永远不处理骆驼
        return entity instanceof AbstractHorse horse && !(horse instanceof Camel) && horse.isTamed();
    }

    // 骆驼 isTamed() 恒为真、从不记主人，只能靠鞍看出有人在用：装了鞍的谁的机器都不碰，机器主人自己的也不喂、不传。
    // 没装鞍的照野生动物算。
    private static boolean alwaysSpared(LivingEntity entity) {
        if (entity.hasCustomName()) {
            return true;
        }
        if (entity instanceof AbstractVillager || entity instanceof SnowGolem) {
            return true;
        }
        if (entity instanceof IronGolem golem && golem.isPlayerCreated()) {
            return true;
        }
        if (entity instanceof Allay allay && allay.getBrain().hasMemoryValue(MemoryModuleType.LIKED_PLAYER)) {
            return true;
        }
        if (entity instanceof Camel camel && camel.isSaddled()) {
            return true;
        }
        return entity instanceof Mob mob && mob.isLeashed();
    }
}
