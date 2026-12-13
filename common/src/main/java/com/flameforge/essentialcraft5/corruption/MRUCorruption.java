package com.flameforge.essentialcraft5.corruption;

import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.api.MRUResistance;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

// 默认和原版中毒一样最多打到剩 1 点：移植修好泄漏以后，守着机器挂机十来分钟就每秒都可能挨一下。
// 等级由叠加时的剩余时长决定（见 stack），长时间守在机器旁边会越来越危险。
public final class MRUCorruption {

    /** 原作第一次叠加时给的时长 */
    public static final int INITIAL_DURATION = 200;
    /** 多少 tick 掷一次骰（原作 isReady：duration % 20 == 0） */
    public static final int PULSE_INTERVAL = 20;
    public static final TagKey<Item> HEALS_FROM_MRU_CORRUPTION = ECTags.modItem("heals_from_mru_corruption");

    private MRUCorruption() {
    }

    // 只在服务端；level ≥ 16 必中
    public static void pulse(Player player, int level) {
        if (player.level().isClientSide || player.getRandom().nextInt(16) >= level) {
            return;
        }
        float damage = damage(player);
        // 完全免疫时易伤为 0（比例配成 0 时同样）：原作照样 hurt(0)，不掉血但会触发一次 LivingAttackEvent、把肩上的鹦鹉赶下来（Player.hurt），这里直接跳过
        if (damage > 0F) {
            if (healsInstead(player)) {
                player.heal(damage);
            } else if (CorruptionEffects.mruCorruptionLethal()) {
                player.hurt(player.damageSources().magic(), damage);
            } else {
                // 像原版中毒一样打不死人：最多打到只剩 1 点（半颗心）。守着机器挂机的人不会因此死掉、东西撒一地。
                // 先按现在的生命少打一点，伤害真落下时再夹一次（别的模组、混合端插件在伤害事件里加成了也不超过）
                float allowed = Math.min(damage, CappedHurt.leavingOne(player.getHealth()));
                if (allowed > 0F) {
                    CappedHurt.hurtLeavingOne(player, player.damageSources().magic(), allowed);
                }
            }
        }
    }

    public static float damage(Player player) {
        return CorruptionEffects.HealthCost.MRU_CORRUPTION.of(player) * vulnerability(player);
    }

    public static boolean healsInstead(Player player) {
        return CuriosCompat.has(player, HEALS_FROM_MRU_CORRUPTION);
    }

    public static float vulnerability(Player player) {
        return MRUResistance.vulnerability(player, MRUResistance.Type.MRU_CORRUPTION);
    }

    // 等同连续调 times 次原作 calculateAndAddMRUCorruptionPE；不检查创造 / 旁观模式，由调用方判断
    public static void stack(Player target, int times) {
        IPlayerData data = PlayerDataEvents.get(target);
        if (times <= 0 || data == null) {
            return;
        }
        String id = Affliction.MRU_CORRUPTION.id();
        int current = data.getAfflictionTicks(id);
        int remaining = times;
        int duration;
        int level = 0;
        if (current <= 0) {
            duration = INITIAL_DURATION;
            remaining--;
        } else {
            duration = current;
        }
        if (remaining > 0) {
            // 最后一层叠加前的时长是 duration + 2 × (remaining − 1)
            level = (duration + 2 * (remaining - 1)) / 2000;
            duration += 2 * remaining;
        }
        data.setAffliction(id, duration, level);
    }
}
