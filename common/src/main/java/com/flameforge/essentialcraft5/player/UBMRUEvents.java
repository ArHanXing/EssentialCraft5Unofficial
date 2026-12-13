package com.flameforge.essentialcraft5.player;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.api.IUBMRUGainModifyHandler;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.item.creative.CreativeWardItem;
import com.flameforge.essentialcraft5.matrix.MatrixCodex;
import com.flameforge.essentialcraft5.matrix.MatrixConfig;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

// 击杀所得 (20 + r × 10) × 目标基础最大生命，r = nextFloat − nextFloat，同原作 DummyCore 的 randomFloat，即 10 ~ 30 倍、平均 20 倍。
// 只取基础最大生命，不算装备、药水、别的模组加的上限；加法按 long 算再夹到 int 上限，原作两个大数相加会绕回负数。
// 最低优先级、不接收已取消的事件：别的模组取消了死亡时不给也不清零；先结算击杀者再清零，PvP 时击杀者拿得到。
// 夺来的 UBMRU 不吃饰品修正：原作 PvP 夺取也乘倍率，两人戴 ×2 饰品轮流互杀，二十来轮就到上限，等于无限 MRU。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class UBMRUEvents {

    private UBMRUEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (!victim.level().isClientSide) {
            handleDeath(victim, event.getSource());
        }
    }

    // 普通 Player（非 ServerPlayer）的 die 会连发两次死亡事件，这里对玩家受害者是幂等的：第二次对方已清零，拿到 0
    public static void handleDeath(LivingEntity victim, DamageSource source) {
        // 矩阵图谱先记：这一下让击杀者的图谱多了一种就是首杀，UBMRU 另加一份
        List<Player> firstKills = victim instanceof Player ? List.of() : MatrixCodex.record(victim, source);
        if (source.getEntity() instanceof Player killer && !(killer instanceof FakePlayer)) {
            IPlayerData killerData = PlayerDataEvents.get(killer);
            if (killerData != null) {
                long gained;
                if (victim instanceof Player victimPlayer && !(victim instanceof FakePlayer)) {
                    IPlayerData victimData = PlayerDataEvents.get(victimPlayer);
                    // 带过无尽护佑护符（只放创造栏，item/creative/CreativeWardItem）还没退回的人：护符补出来的那份不许夺走，
                    // 最多拿走戴上之前的数。看的是记录而不是身上有没有护符：刚摘下、还没到下一次检查时被杀也一样
                    long own = victimData == null ? 0 : Math.max(0, victimData.getUBMRU());
                    int base = CreativeWardItem.recordedBase(victimPlayer);
                    gained = base >= 0 ? Math.min(own, base) : own;
                } else {
                    gained = applyGainModifiers(killer, killReward(victim, killer.getRandom()));
                    if (firstKills.contains(killer)) {
                        gained += firstKillBonus(gained);
                    }
                }
                long total = (long) killerData.getUBMRU() + gained;
                killerData.setUBMRU((int) Math.max(0L, Math.min(total, Integer.MAX_VALUE)));
            }
        }
        if (victim instanceof Player player && !(victim instanceof FakePlayer)) {
            IPlayerData data = PlayerDataEvents.get(player);
            if (data != null) {
                data.setUBMRU(0);
            }
            CreativeWardItem.clearBase(player);
        }
    }

    // 原作 addedEnergy += float 是把 float 截断成 int；这里同样截断，Java 的 float → int 超界时饱和，不会绕回
    public static int killReward(LivingEntity victim, RandomSource random) {
        float baseMaxHealth = (float) victim.getAttributeBaseValue(Attributes.MAX_HEALTH);
        float roll = random.nextFloat() - random.nextFloat();
        return Math.max(0, (int) ((20F + roll * 10F) * baseMaxHealth));
    }

    public static long firstKillBonus(long gained) {
        if (gained <= 0L) {
            return 0L;
        }
        double bonus = gained * MatrixConfig.firstKillUbmruMultiplier();
        return bonus > 0D && Double.isFinite(bonus) ? (long) Math.min(Integer.MAX_VALUE, Math.floor(bonus)) : 0L;
    }

    // 向下取整同原作 MathHelper.floor；只在所得大于 0 时生效
    private static long applyGainModifiers(Player killer, long gained) {
        if (gained <= 0) {
            return gained;
        }
        float[] value = {gained};
        CuriosCompat.forEachEquipped(killer, stack -> {
            if (stack.getItem() instanceof IUBMRUGainModifyHandler handler) {
                value[0] = Mth.floor(handler.getModifiedValue(value[0], stack, killer.getRandom(), killer));
            }
        });
        return Math.max(0L, (long) value[0]);
    }
}
