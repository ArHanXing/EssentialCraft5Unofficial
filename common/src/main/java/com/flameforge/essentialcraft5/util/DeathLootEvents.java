package com.flameforge.essentialcraft5.util;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// 线圈、反应堆这类 no_death_loot 伤害打死的非玩家生物不掉物品和经验，免得当刷怪塔的收割机；#forge:bosses 不拦，免得线圈补刀吞掉下界之星。
// lastDamageSource 在 die() 之后才赋值，经验事件里拿到的是上一下伤害，所以在 LivingDeathEvent（LOWEST、不收已取消的）里先按伤害源记下。
// 不整表取消掉落：掉落率 >1、没有消失诅咒的装备和 InventoryCarrier 背包里的东西照掉，不然怪捡走的玩家装备跟着消失；按物品、数量、NBT 一件对一件配。
// 掉落率反射调 m_21519_，不读字段（模组生物可能覆盖这个方法），也不加 AT；反射失败全当必掉。混合端上杀怪给钱类插件照样认线圈补刀，已知不修。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class DeathLootEvents {

    // 原版 Mob.dropCustomDeathLoot 判的就是 f > 1.0F
    public static final float GUARANTEED_DROP_CHANCE = 1.0F;

    // 几个维度的 tick 可能同时往里记
    private static final Map<LivingEntity, Record> RECORDS = new ConcurrentHashMap<>();

    @Nullable
    private static final Method GET_EQUIPMENT_DROP_CHANCE = findDropChanceMethod();
    private static boolean reflectionFailureLogged;

    private DeathLootEvents() {
    }

    private record Record(boolean suppress, List<ItemStack> guaranteed) {
    }

    public static boolean suppressesLoot(LivingEntity victim, DamageSource source) {
        return !(victim instanceof Player)
                && source.is(ECDamageTypes.NO_DEATH_LOOT)
                && !victim.getType().is(Tags.EntityTypes.BOSSES);
    }

    // 要在 LivingDropsEvent 的监听器里调，记录本 tick 结束前都在，优先级不限。
    // 重复调结果不变，onLivingDrops 删两遍靠这一点。
    public static void keepGuaranteedEquipment(LivingEntity victim, Collection<ItemEntity> drops) {
        Record record = RECORDS.get(victim);
        List<ItemStack> remaining = record == null ? new ArrayList<>() : new ArrayList<>(record.guaranteed());
        Iterator<ItemEntity> it = drops.iterator();
        while (it.hasNext()) {
            ItemStack dropped = it.next().getItem();
            boolean keep = false;
            for (Iterator<ItemStack> candidates = remaining.iterator(); candidates.hasNext(); ) {
                if (sameStack(dropped, candidates.next())) {
                    candidates.remove();
                    keep = true;
                    break;
                }
            }
            if (!keep) {
                it.remove();
            }
        }
    }

    // 只能在死亡事件里调：dropCustomDeathLoot 掉出去以后那一格就空了。
    // 背包不排除消失诅咒，原版 Piglin.dropCustomDeathLoot 掉背包也不看。
    public static List<ItemStack> guaranteedEquipment(LivingEntity entity) {
        if (!(entity instanceof Mob mob)) {
            return List.of();
        }
        List<ItemStack> result = null;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = mob.getItemBySlot(slot);
            // 空格子不反射：绝大多数怪身上什么都没有
            if (stack.isEmpty() || EnchantmentHelper.hasVanishingCurse(stack)) {
                continue;
            }
            if (dropChance(mob, slot) > GUARANTEED_DROP_CHANCE) {
                if (result == null) {
                    result = new ArrayList<>(2);
                }
                result.add(stack.copy());
            }
        }
        // 猪灵背包里的金制品和金粒死时会被 Piglin.dropCustomDeathLoot 全部掉出来，这时背包还没倒空
        if (mob instanceof InventoryCarrier carrier) {
            SimpleContainer inventory = carrier.getInventory();
            if (inventory != null) {
                for (int i = 0; i < inventory.getContainerSize(); i++) {
                    ItemStack stack = inventory.getItem(i);
                    if (!stack.isEmpty()) {
                        if (result == null) {
                            result = new ArrayList<>(4);
                        }
                        result.add(stack.copy());
                    }
                }
            }
        }
        return result == null ? List.of() : result;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || victim instanceof Player) {
            return;
        }
        boolean suppress = suppressesLoot(victim, event.getSource());
        List<ItemStack> guaranteed = guaranteedEquipment(victim);
        if (suppress || !guaranteed.isEmpty()) {
            RECORDS.put(victim, new Record(suppress, guaranteed));
        } else {
            RECORDS.remove(victim);
        }
    }

    /** HIGHEST：取消以后，后面不收已取消事件的监听器不会再改经验 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExperienceDrop(LivingExperienceDropEvent event) {
        Record record = RECORDS.get(event.getEntity());
        if (record != null && record.suppress()) {
            event.setCanceled(true);
        }
    }

    // 删两遍：HIGHEST 先删，中间优先级把掉落拿走的模组（塞给玩家、收进墓碑）看到的已经是删过的表；
    // LOWEST 再删一遍，清掉别的模组在中间优先级往表里加的东西，不然线圈打死的怪照样掉它们加的物品。
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDrops(LivingDropsEvent event) {
        stripDrops(event);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDropsLate(LivingDropsEvent event) {
        stripDrops(event);
    }

    private static void stripDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        Record record = RECORDS.get(victim);
        if ((record != null && record.suppress()) || suppressesLoot(victim, event.getSource())) {
            keepGuaranteedEquipment(victim, event.getDrops());
        }
    }

    /** 死亡和掉落在同一次 die() 里同步发完，tick 结束时记录都用完了 */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !RECORDS.isEmpty()) {
            RECORDS.clear();
        }
    }

    // 不比 Forge capability：混合端把掉落物按副本重建过；往宽里判只会多留一件，不会吞东西
    private static boolean sameStack(ItemStack a, ItemStack b) {
        if (a.getItem() != b.getItem() || a.getCount() != b.getCount()) {
            return false;
        }
        CompoundTag ta = a.getTag();
        CompoundTag tb = b.getTag();
        boolean emptyA = ta == null || ta.isEmpty();
        boolean emptyB = tb == null || tb.isEmpty();
        if (emptyA || emptyB) {
            return emptyA == emptyB;
        }
        return ta.equals(tb);
    }

    private static float dropChance(Mob mob, EquipmentSlot slot) {
        if (GET_EQUIPMENT_DROP_CHANCE != null) {
            try {
                return (Float) GET_EQUIPMENT_DROP_CHANCE.invoke(mob, slot);
            } catch (ReflectiveOperationException | RuntimeException e) {
                logReflectionFailure(e);
            }
        }
        // 拿不到掉落率：当成必掉（宁可多留一件怪自己的装备，也不吞玩家的东西）
        return Float.MAX_VALUE;
    }

    @Nullable
    private static Method findDropChanceMethod() {
        try {
            // m_21519_ = Mob.getEquipmentDropChance(EquipmentSlot)，SRG 名，开发环境自动换成官方名
            return ObfuscationReflectionHelper.findMethod(Mob.class, "m_21519_", EquipmentSlot.class);
        } catch (RuntimeException e) {
            logReflectionFailure(e);
            return null;
        }
    }

    private static void logReflectionFailure(Exception e) {
        if (!reflectionFailureLogged) {
            reflectionFailureLogged = true;
            EssentialCraft5.LOGGER.error("读不到生物装备掉落率（Mob.getEquipmentDropChance / m_21519_），「击杀不掉落」改为保留所有装备", e);
        }
    }
}
