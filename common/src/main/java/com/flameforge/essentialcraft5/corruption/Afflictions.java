package com.flameforge.essentialcraft5.corruption;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.data.ECModifierIds;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECCorruption;
import com.flameforge.essentialcraft5.registry.ECMRUCU;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 不做成药水效果：牛奶、不死图腾、净化道具、免疫负面效果的饰品都碰不到它，只能等时间走完，死亡时清掉。
// 旧的 MRU 腐化、心智悖论药水效果注册名要留着，删了读档报缺注册项；双手无力按比例扣，原作固定 −8 在整合包里等于没有。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class Afflictions {

    /** 心智悖论多长（原作 new PotionEffect(PotionRegistry.paradox, 2000, 1, true, true)） */
    public static final int PARADOX_TICKS = 2000;
    /** 旧药水效果是无限时长时折算成多少 tick（一小时） */
    public static final int LEGACY_INFINITE_TICKS = 72_000;

    private static final ResourceLocation HEAVY_HANDS_ATTACK_SPEED = ECModifierIds.HEAVY_HANDS_ATTACK_SPEED;
    private static final ResourceLocation WEAK_GRIP_ATTACK_DAMAGE = ECModifierIds.WEAK_GRIP_ATTACK_DAMAGE;
    private static final ResourceLocation LEADEN_LEGS_SPEED = ECModifierIds.LEADEN_LEGS_SPEED;

    private Afflictions() {
    }

    public static int remaining(Player player, Affliction affliction) {
        IPlayerData data = PlayerDataEvents.get(player);
        return data == null ? 0 : data.getAfflictionTicks(affliction.id());
    }

    public static int level(Player player, Affliction affliction) {
        IPlayerData data = PlayerDataEvents.get(player);
        return data == null ? 0 : data.getAfflictionLevel(affliction.id());
    }

    public static boolean has(Player player, Affliction affliction) {
        return remaining(player, affliction) > 0;
    }

    /**
     * 照原版状态效果叠加的规矩给上：身上没有、或新来的等级更高 → 整个换成新的；同级 → 只在更长时延长；更低 → 不动。
     *
     * @return 改了没有
     */
    public static boolean give(Player player, Affliction affliction, int ticks, int level) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null || ticks <= 0) {
            return false;
        }
        String id = affliction.id();
        int current = data.getAfflictionTicks(id);
        int currentLevel = data.getAfflictionLevel(id);
        if (current > 0 && (level < currentLevel || level == currentLevel && ticks <= current)) {
            return false;
        }
        data.setAffliction(id, ticks, Math.max(0, level));
        return true;
    }

    public static int clear(Player player) {
        IPlayerData data = PlayerDataEvents.get(player);
        return data == null ? 0 : data.clearAfflictions();
    }

    @SubscribeEvent
    public static void onAfflictionPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            return;
        }
        if (player.level().isClientSide) {
            // 客户端只有本人的数据（别人的是空的，减了也没事）
            data.tickAfflictions();
            return;
        }
        convertLegacy(player);
        int corruption = data.getAfflictionTicks(Affliction.MRU_CORRUPTION.id());
        if (corruption > 0 && corruption % MRUCorruption.PULSE_INTERVAL == 0 && player.isAlive()) {
            MRUCorruption.pulse(player, data.getAfflictionLevel(Affliction.MRU_CORRUPTION.id()));
        }
        if (data.tickAfflictions()) {
            data.markDirty();
        }
        updateModifiers(player, data);
    }

    /** 双手迟钝：挖掘速度乘挖掘疲劳同级的系数（原版 Player.getDigSpeed：I 0.3、II 0.09、III 0.0027、再往上 0.00081） */
    @SubscribeEvent
    public static void onAfflictionBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        if (has(player, Affliction.HEAVY_HANDS)) {
            event.setNewSpeed(event.getNewSpeed() * digFactor(level(player, Affliction.HEAVY_HANDS)));
        }
    }

    public static float digFactor(int level) {
        return switch (level) {
            case 0 -> 0.3F;
            case 1 -> 0.09F;
            case 2 -> 0.0027F;
            default -> 8.1E-4F;
        };
    }

    public static void updateModifiers(Player player, IPlayerData data) {
        modifier(player, Attributes.ATTACK_SPEED, HEAVY_HANDS_ATTACK_SPEED,
                amount(data, Affliction.HEAVY_HANDS, 0.10D));
        modifier(player, Attributes.ATTACK_DAMAGE, WEAK_GRIP_ATTACK_DAMAGE,
                amount(data, Affliction.WEAK_GRIP, 0.25D));
        modifier(player, Attributes.MOVEMENT_SPEED, LEADEN_LEGS_SPEED,
                amount(data, Affliction.LEADEN_LEGS, 0.15D));
    }

    /** 每级扣 perLevel（乘到总值上），最多扣 90%；没有这项后遗症时 0 */
    private static double amount(IPlayerData data, Affliction affliction, double perLevel) {
        if (data.getAfflictionTicks(affliction.id()) <= 0) {
            return 0D;
        }
        return -Math.min(0.9D, perLevel * (data.getAfflictionLevel(affliction.id()) + 1));
    }

    private static void modifier(Player player, Holder<Attribute> attribute, ResourceLocation id, double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier current = instance.getModifier(id);
        if (current != null && current.amount() != amount) {
            instance.removeModifier(id);
            current = null;
        }
        if (current == null && amount != 0D) {
            instance.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    public static void convertLegacy(Player player) {
        convert(player, ECMRUCU.MRU_CORRUPTION, Affliction.MRU_CORRUPTION);
        convert(player, ECCorruption.MINDFOLD_PARADOX, Affliction.PARADOX);
    }

    private static void convert(Player player, Holder<MobEffect> effect, Affliction affliction) {
        MobEffectInstance instance = player.getEffect(effect);
        if (instance == null) {
            return;
        }
        int ticks = instance.isInfiniteDuration() ? LEGACY_INFINITE_TICKS : instance.getDuration();
        player.removeEffect(effect);
        give(player, affliction, ticks, instance.getAmplifier());
    }
}
