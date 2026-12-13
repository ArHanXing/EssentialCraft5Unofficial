package com.flameforge.essentialcraft5.item.armor;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.VoidArmorItem;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

// 原版换装按 id 去掉最大生命修饰符后不夹当前生命，要等下一次挨打或回血：满血时脱一件白得一下缓冲。
// 换装事件发出时修饰符还没换完（原版先发事件、再去旧加新），所以只记下生物、下一刻再夹；虚空套装在 VoidArmorEvents 里自己夹，这里跳过。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ArmorTakeoffClamp {

    // 各维度的生物刻都会查，要带同步
    private static final Set<LivingEntity> PENDING = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private ArmorTakeoffClamp() {
    }

    // 扣电、同调写盘、阶戳、升阶都只改 NBT，原版也当换装，这些不算脱下；换成同种低阶的一件时同调加的生命少了，算脱下。
    public static boolean samePiece(ItemStack from, ItemStack to) {
        return to.is(from.getItem()) && Attunement.stage(to) >= Attunement.stage(from);
    }

    static boolean handles(ItemStack stack) {
        if (!(stack.getItem() instanceof ArmorItem) || stack.getItem() instanceof VoidArmorItem) {
            return false;
        }
        return EssentialCraft5.MODID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace());
    }

    @SubscribeEvent
    public static void onArmorTakeoffChanged(LivingEquipmentChangeEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || event.getSlot().getType() != EquipmentSlot.Type.HUMANOID_ARMOR) {
            return;
        }
        ItemStack from = event.getFrom();
        if (handles(from) && !samePiece(from, event.getTo())) {
            PENDING.add(entity);
        }
    }

    @SubscribeEvent
    public static void onArmorTakeoffClampTick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) {
            return;
        }
        // 先判断客户端：单人时客户端线程也发这个事件，WeakHashMap 的 isEmpty 会清过期的键（改内部表），客户端线程一下都不能碰
        if (entity.level().isClientSide || PENDING.isEmpty() || !PENDING.remove(entity)) {
            return;
        }
        if (entity.getHealth() > entity.getMaxHealth()) {
            entity.setHealth(entity.getMaxHealth());
        }
    }

    @SubscribeEvent
    public static void onArmorTakeoffServerStopped(ServerStoppedEvent event) {
        PENDING.clear();
    }

    public static boolean pendingForTest(LivingEntity entity) {
        return PENDING.contains(entity);
    }
}
