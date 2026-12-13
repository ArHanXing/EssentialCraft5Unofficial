package com.flameforge.essentialcraft5.entity.mob;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.boss.BossDamageBudget;
import com.flameforge.essentialcraft5.entity.boss.ECBoss;
import com.flameforge.essentialcraft5.event.damage.DamageStages;
import com.flameforge.essentialcraft5.registry.ECTags;
import com.flameforge.essentialcraft5.util.ECLandedHit;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

// 有效伤害 = min(扣掉伤害吸收后的伤害, 挨打前的生命) + 吃掉的伤害吸收：按生命封顶，溺水塔、岩浆、摔落把怪磨到 1 血再补一刀的只算 1 点。
// 记在真玩家或主人在线的真玩家的宠物头上；没有攻击者的着火、中毒、凋零，100 刻内被真玩家打过的记给他（和原版 killed_by_player 同一个窗口），别的只进合计。
// 首领的单次封顶、每秒桶也在 LivingDamageEvent.Pre LOWEST 夹，谁先跑看注册顺序，所以按 BossDamageBudget.resolve 的结算数记，封顶以前的一大下不会把占比抬上去。
// 存在实体的持久数据里，随实体存盘；首领参战名单的 10% 门槛另有一份，这里不替它们记。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class MobDamageShare {

    public static final String KEY = EssentialCraft5.MODID + ":damage_share";
    public static final TagKey<EntityType<?>> TRACKED = ECTags.modEntity("damage_share_tracked");
    public static final int MAX_CONTRIBUTORS = 16;

    private static final String TAG_PLAYERS = "p";
    private static final String TAG_TOTAL = "t";
    private static final String TAG_WHO = "w";
    private static final String TAG_ID = "id";
    private static final String TAG_DAMAGE = "d";

    private MobDamageShare() {
    }

    public static boolean tracked(LivingEntity entity) {
        return !(entity instanceof Player) && (entity instanceof Enemy || entity.getType().is(TRACKED));
    }

    @Nullable
    public static UUID creditedPlayer(DamageSource source) {
        return creditedPlayer(source.getEntity());
    }

    @Nullable
    public static UUID creditedPlayer(LivingEntity victim, DamageSource source) {
        if (source.getEntity() != null || source.getDirectEntity() != null || !lingering(source)) {
            return creditedPlayer(source);
        }
        return creditedPlayer(victim.getKillCredit());
    }

    public static boolean lingering(DamageSource source) {
        return source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.MAGIC) || source.is(DamageTypes.WITHER);
    }

    @Nullable
    public static UUID creditedPlayer(@Nullable Entity attacker) {
        if (ECProtection.isRealPlayer(attacker)) {
            return attacker.getUUID();
        }
        if (attacker instanceof OwnableEntity pet && !(attacker instanceof Player)) {
            LivingEntity owner = pet.getOwner();
            if (ECProtection.isRealPlayer(owner)) {
                return owner.getUUID();
            }
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onMobDamageShare(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !tracked(victim) || !ECLandedHit.landed(event)) {
            return;
        }
        float amount = DamageStages.afterAbsorption(event);
        if (victim instanceof ECBoss) {
            amount = Math.min(amount, BossDamageBudget.resolve(event));
        }
        float dealt = (Float.isFinite(amount) ? Math.max(0F, Math.min(amount, victim.getHealth())) : 0F) + ECLandedHit.absorbed(event);
        if (!(dealt > 0F)) {
            return;
        }
        record(victim, creditedPlayer(victim, event.getSource()), dealt);
    }

    public static void record(LivingEntity victim, @Nullable UUID player, float dealt) {
        if (!(dealt > 0F) || !Float.isFinite(dealt)) {
            return;
        }
        CompoundTag data = victim.getPersistentData();
        CompoundTag share = data.getCompound(KEY);
        share.putFloat(TAG_TOTAL, share.getFloat(TAG_TOTAL) + dealt);
        if (player != null) {
            share.putFloat(TAG_PLAYERS, share.getFloat(TAG_PLAYERS) + dealt);
            ListTag who = share.getList(TAG_WHO, Tag.TAG_COMPOUND);
            boolean found = false;
            for (int i = 0; i < who.size(); i++) {
                CompoundTag entry = who.getCompound(i);
                if (entry.hasUUID(TAG_ID) && player.equals(entry.getUUID(TAG_ID))) {
                    entry.putFloat(TAG_DAMAGE, entry.getFloat(TAG_DAMAGE) + dealt);
                    found = true;
                    break;
                }
            }
            if (!found && who.size() < MAX_CONTRIBUTORS) {
                CompoundTag entry = new CompoundTag();
                entry.putUUID(TAG_ID, player);
                entry.putFloat(TAG_DAMAGE, dealt);
                who.add(entry);
            }
            share.put(TAG_WHO, who);
        }
        data.put(KEY, share);
    }

    public static float playerDamage(LivingEntity victim) {
        return victim.getPersistentData().getCompound(KEY).getFloat(TAG_PLAYERS);
    }

    public static float totalDamage(LivingEntity victim) {
        return victim.getPersistentData().getCompound(KEY).getFloat(TAG_TOTAL);
    }

    public static float share(LivingEntity victim) {
        CompoundTag share = victim.getPersistentData().getCompound(KEY);
        float total = share.getFloat(TAG_TOTAL);
        return total > 0F ? Math.min(1F, share.getFloat(TAG_PLAYERS) / total) : 0F;
    }

    public static float damageBy(LivingEntity victim, UUID player) {
        ListTag who = victim.getPersistentData().getCompound(KEY).getList(TAG_WHO, Tag.TAG_COMPOUND);
        for (int i = 0; i < who.size(); i++) {
            CompoundTag entry = who.getCompound(i);
            if (entry.hasUUID(TAG_ID) && player.equals(entry.getUUID(TAG_ID))) {
                return entry.getFloat(TAG_DAMAGE);
            }
        }
        return 0F;
    }

    public static Map<UUID, Float> contributors(LivingEntity victim) {
        ListTag who = victim.getPersistentData().getCompound(KEY).getList(TAG_WHO, Tag.TAG_COMPOUND);
        Map<UUID, Float> out = new LinkedHashMap<>();
        for (int i = 0; i < who.size(); i++) {
            CompoundTag entry = who.getCompound(i);
            if (entry.hasUUID(TAG_ID)) {
                out.put(entry.getUUID(TAG_ID), entry.getFloat(TAG_DAMAGE));
            }
        }
        return out;
    }

    public static void clear(LivingEntity victim) {
        victim.getPersistentData().remove(KEY);
    }
}
