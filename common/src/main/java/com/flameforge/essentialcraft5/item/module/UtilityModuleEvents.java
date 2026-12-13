package com.flameforge.essentialcraft5.item.module;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.data.ECModifierIds;
import com.flameforge.essentialcraft5.item.MagnetizingStaffItem;
import com.flameforge.essentialcraft5.registry.ECUtilityModules;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;


// 吸附不吸有丢出者的掉落物：原版只有玩家扔出的和生物扔出的才设 thrower，方块、死亡掉落、背包放不下退回地上的都没有，自己按 Q 扔掉的不会马上被吸回来。
// 攀行每刻按 active 加、摘固定 id 的临时修饰符：拆模块、缺电、脱靴下一刻就摘；重生换了玩家对象后等这一秒的电付上再加。
// 稳手不收电、倍数写死成常量：挖掘速度两端各算一次，客户端不看电量、配置也不一定两端一致，任何一边算得不一样都会让方块挖完又弹回来。
// 隐匿只管看的是 Mob 的情况，PvP 不受影响；和原版潜行 × 0.8、隐身 × 0.7、头颅 × 0.5 连乘。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class UtilityModuleEvents {

    public static final ResourceLocation STRIDE_MODIFIER = ECModifierIds.UTILITY_MODULE_STRIDE;
    // 抵掉 Player.getDigSpeed 里悬空、头在水里各 ÷ 5
    public static final float STEADY_HAND_FACTOR = 5F;

    private UtilityModuleEvents() {
    }

    @SubscribeEvent
    public static void onUtilityModulePlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        updateStride(player);
        int interval = UtilityModuleConfig.attraction().effectiveIntervalTicks();
        if (Math.floorMod(player.tickCount + player.getId(), interval) == 0) {
            attract(player);
        }
    }

    @SubscribeEvent
    public static void onUtilityModuleLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        removeStride(event.getEntity());
    }

    @Nullable
    public static MagnetizingStaffItem.Pulse attract(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isShiftKeyDown() || !ECProtection.isRealPlayer(player)
                || !ModuleCache.active(player, ECUtilityModules.ATTRACTION)) {
            return null;
        }
        return MagnetizingStaffItem.pulse(player.level(), player, UtilityModuleConfig.attraction().radius(), UtilityModuleEvents::unthrown);
    }

    public static boolean unthrown(ItemEntity item) {
        return ECItemEntities.thrower(item) == null;
    }

    public static void updateStride(Player player) {
        AttributeInstance attribute = player.getAttribute(Attributes.STEP_HEIGHT);
        if (attribute == null) {
            return;
        }
        AttributeModifier current = attribute.getModifier(STRIDE_MODIFIER);
        double bonus = UtilityModuleConfig.stride().stepBonus();
        if (bonus > 0D && ModuleCache.active(player, ECUtilityModules.STRIDE)) {
            if (current != null && current.amount() == bonus) {
                return;
            }
            if (current != null) {
                attribute.removeModifier(STRIDE_MODIFIER);
            }
            attribute.addTransientModifier(new AttributeModifier(STRIDE_MODIFIER, bonus, AttributeModifier.Operation.ADD_VALUE));
        } else if (current != null) {
            attribute.removeModifier(STRIDE_MODIFIER);
        }
    }

    public static void removeStride(Player player) {
        AttributeInstance attribute = player.getAttribute(Attributes.STEP_HEIGHT);
        if (attribute != null && attribute.getModifier(STRIDE_MODIFIER) != null) {
            attribute.removeModifier(STRIDE_MODIFIER);
        }
    }

    // 两端都监听：客户端预测挖掘进度、服务端判挖完，两边要一样
    @SubscribeEvent
    public static void onUtilityModuleBreakSpeed(PlayerEvent.BreakSpeed event) {
        float factor = steadyHandFactor(event.getEntity());
        if (factor != 1F) {
            event.setNewSpeed(event.getNewSpeed() * factor);
        }
    }

    public static float steadyHandFactor(Player player) {
        if (!ModuleCache.active(player, ECUtilityModules.STEADY_HAND)) {
            return 1F;
        }
        float factor = 1F;
        if (!player.onGround()) {
            factor *= STEADY_HAND_FACTOR;
        }
        if (player.isEyeInFluid(FluidTags.WATER)) {
            AttributeInstance submerged = player.getAttribute(Attributes.SUBMERGED_MINING_SPEED);
            double speed = submerged == null ? 1D : submerged.getValue();
            if (speed > 0D && speed < 1D) {
                factor /= (float) speed;
            }
        }
        return factor;
    }

    @SubscribeEvent
    public static void onUtilityModuleVisibility(LivingEvent.LivingVisibilityEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide && event.getLookingEntity() instanceof Mob) {
            double multiplier = veilMultiplier(player);
            if (multiplier != 1D) {
                event.modifyVisibility(multiplier);
            }
        }
    }

    // 潜行用 isDiscrete 判，和原版 × 0.8 那条同一个判断
    public static double veilMultiplier(Player player) {
        if (!ModuleCache.active(player, ECUtilityModules.VEIL)) {
            return 1D;
        }
        UtilityModuleConfig.Veil cfg = UtilityModuleConfig.veil();
        return player.isDiscrete() ? cfg.sneakMultiplier() : cfg.multiplier();
    }
}
