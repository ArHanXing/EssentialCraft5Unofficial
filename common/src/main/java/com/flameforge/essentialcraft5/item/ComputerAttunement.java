package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.item.armor.IMRUShieldArmor;
import com.flameforge.essentialcraft5.item.armor.MRUShieldAbsorbedEvent;
import com.flameforge.essentialcraft5.item.attunement.ArmorAwakenings;
import com.flameforge.essentialcraft5.item.attunement.ArmorGrowth;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementConfig;
import com.flameforge.essentialcraft5.item.attunement.AttunementStageEvent;
import com.flameforge.essentialcraft5.item.attunement.AttunementStageLines;
import com.flameforge.essentialcraft5.item.module.ModuleCache;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECAttunement;
import com.flameforge.essentialcraft5.registry.ECComputer;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import com.flameforge.essentialcraft5.event.damage.ECLivingHurtEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

// PvP 的份额和单价是护盾的规则、不是同调效果，0 阶也生效，不然升阶反而让护盾对玩家变差；只加价挡不住电多的，所以限份额，每下至少一半落到护甲和生命上。
// 按件算的（槽数、单价、覆盖面）各件只看自己的阶，全套效果看四件里最低的阶；新覆盖面由 MRUShield 守「有攻击者、不是自己、不是玩家」，腐化这类 magic() 自伤照扣血。
// 修复、屏障都按服务器刻数计时，各世界的 gameTime 不一样，换维度会错；屏障冷却存在玩家数据里，退出重进、死亡都不清。
// 工作台升阶时没有玩家，靠穿上时原版的换装事件作废模块快照；指令升阶的在 AttunementStageEvent 里当场作废。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ComputerAttunement {

    public static final int CHEST_SLOT_STAGE = 1;
    public static final int MAGIC_STAGE = 2;
    public static final int HEAD_LEGS_SLOT_STAGE = 3;
    public static final int REPAIR_STAGE = 3;
    public static final int PIERCING_STAGE = 4;
    public static final int BOOTS_SLOT_STAGE = 5;
    public static final int OVERLOAD_STAGE = 5;
    public static final int REPAIR_INTERVAL = 20;

    // 挨打在世界 tick 里记，几个维度可能同时写，表要带同步
    private static final Map<Player, Long> LAST_HURT = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Player, Long> BARRIER_UNTIL = Collections.synchronizedMap(new WeakHashMap<>());

    private ComputerAttunement() {
    }

    public static int fullSetStage(LivingEntity entity) {
        return Attunement.fullSetStage(entity, ECAttunement.COMPUTER_ARMOR);
    }

    // 随阶只升不降：降了会把装着的模块挤到格数以外
    public static int slotBonus(ArmorItem.Type type, int stage) {
        return switch (type) {
            case CHESTPLATE -> stage >= CHEST_SLOT_STAGE ? 1 : 0;
            case HELMET, LEGGINGS -> stage >= HEAD_LEGS_SLOT_STAGE ? 1 : 0;
            case BOOTS -> stage >= BOOTS_SLOT_STAGE ? 1 : 0;
            case BODY -> 0;
        };
    }

    public static int price(ItemStack stack) {
        return ECComputer.Config.attuned().price(ECComputer.Config.values().mruPerDamage(), Attunement.stage(stack));
    }

    // 数按现在的配置填，和挡伤害、回血、展开屏障用同一套，别另外写死
    @Nullable
    public static Component stageLine(int stage) {
        ECComputer.Config.Attuned cfg = ECComputer.Config.attuned();
        int base = ECComputer.Config.values().mruPerDamage();
        String prefix = "tooltip.essentialcraft5.attunement.computer_armor.stage_";
        return switch (stage) {
            case CHEST_SLOT_STAGE -> Component.translatable(prefix + stage, cfg.price(base, stage));
            case MAGIC_STAGE -> Component.translatable(prefix + stage, AttunementStageLines.number(cfg.magicPriceMultiplier()));
            case HEAD_LEGS_SLOT_STAGE -> Component.translatable(prefix + stage, AttunementStageLines.seconds(cfg.repairDelay()),
                    AttunementStageLines.percent(ArmorGrowth.computerRepairPercent()));
            case PIERCING_STAGE -> Component.translatable(prefix + stage, cfg.price(base, stage), AttunementStageLines.percent(cfg.piercingShare()),
                    AttunementStageLines.number(cfg.piercingPriceMultiplier()));
            case BOOTS_SLOT_STAGE -> Component.translatable(prefix + stage, AttunementStageLines.percent(cfg.overloadThreshold()),
                    AttunementStageLines.seconds(cfg.overloadDuration()), AttunementStageLines.seconds(ArmorGrowth.computerOverloadCooldown(stage)));
            default -> null;
        };
    }

    // bypasses_invulnerability、unshieldable 由 MRUShield 先排除，这里不用再判
    @Nullable
    public static IMRUShieldArmor.Coverage coverage(ItemStack stack, ArmorItem.Type type, DamageSource source) {
        int stage = Attunement.stage(stack);
        ECComputer.Config.Attuned cfg = ECComputer.Config.attuned();
        double price = cfg.priceMultiplier(stage);
        int share = ComputerArmorItem.share(type);
        boolean magic = ECDamageKinds.isMagic(source);
        if (!source.is(DamageTypeTags.BYPASSES_ARMOR) && ECComputer.Config.values().shieldScope().covers(source)) {
            IMRUShieldArmor.Coverage coverage = new IMRUShieldArmor.Coverage(share, price, false);
            return otherPlayer(source.getEntity(), stack, type) ? coverage.scaled(cfg.pvpShieldMaxShare(), cfg.pvpShieldCostMultiplier()) : coverage;
        }
        if (magic) {
            return stage >= MAGIC_STAGE ? new IMRUShieldArmor.Coverage(share, price * cfg.magicPriceMultiplier(), true) : null;
        }
        if (source.is(DamageTypeTags.BYPASSES_ARMOR) && stage >= PIERCING_STAGE) {
            return new IMRUShieldArmor.Coverage(share * cfg.piercingShare(), price * cfg.piercingPriceMultiplier(), true);
        }
        return null;
    }

    // 穿着这件的人自己点的 TNT、自己射的箭不算，照原样挡
    private static boolean otherPlayer(@Nullable Entity attacker, ItemStack stack, ArmorItem.Type type) {
        return attacker instanceof Player player && player.getItemBySlot(type.getSlot()) != stack;
    }

    private static long now(Player player) {
        MinecraftServer server = player.level().getServer();
        return server != null ? server.getTickCount() : player.level().getGameTime();
    }

    // 只认真扣了血的：护盾整下吃掉的不算受伤，不重新计时
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onComputerAttunedDamaged(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide && event.getNewDamage() > 0F) {
            LAST_HURT.put(player, now(player));
        }
    }

    @SubscribeEvent
    public static void onComputerAttunedTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % REPAIR_INTERVAL == 0) {
            repair(player);
        }
    }

    // GameTest 里的玩家不 tick，测试直接调
    public static float repair(Player player) {
        if (player.level().isClientSide || !player.isAlive() || player.isSpectator() || fullSetStage(player) < REPAIR_STAGE) {
            return 0F;
        }
        float max = player.getMaxHealth();
        float health = player.getHealth();
        if (!(health < max)) {
            return 0F;
        }
        ECComputer.Config.Attuned cfg = ECComputer.Config.attuned();
        Long last = LAST_HURT.get(player);
        if (last != null && now(player) - last < cfg.repairDelay()) {
            return 0F;
        }
        // 接管了 attuned.repair_percent（1% → 1.5%）
        float amount = (float) Math.min(max * ArmorGrowth.computerRepairPercent(), max - health);
        if (!(amount > 0F)) {
            return 0F;
        }
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        int cost = cost(amount, cfg.repairMruPerHealth());
        if (!MRUDrain.canAfford(player, chest, cost)) {
            return 0F;
        }
        player.heal(amount);
        float healed = player.getHealth() - health;
        if (healed > 0F) {
            MRUDrain.playerUseMRU(player, chest, cost(healed, cfg.repairMruPerHealth()));
        }
        return Math.max(0F, healed);
    }

    // 生命是 float，回 0.1 点会算成 0.1000004 这类数，先按千分之一点取整再乘，免得每秒多扣 1 MRU
    public static int cost(float amount, int perHealth) {
        double health = Math.round(amount * 1000D) / 1000D;
        return (int) Math.max(0D, Math.min(Integer.MAX_VALUE, Math.ceil(health * perHealth - 1.0E-9D)));
    }

    @SubscribeEvent
    public static void onComputerShieldAbsorbed(MRUShieldAbsorbedEvent event) {
        tryOverload(event.getPlayer(), event.getSource(), event.getAbsorbed());
    }

    public static boolean tryOverload(Player player, DamageSource source, float absorbed) {
        if (player.level().isClientSide || fullSetStage(player) < OVERLOAD_STAGE) {
            return false;
        }
        ECComputer.Config.Attuned cfg = ECComputer.Config.attuned();
        if (!(absorbed >= player.getMaxHealth() * cfg.overloadThreshold()) || cfg.overloadDuration() <= 0) {
            return false;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null || data.getAttunementOverloadCooldown() > 0) {
            return false;
        }
        int ticks = cfg.overloadDuration();
        Entity attacker = source.getEntity();
        if (attacker instanceof Player && attacker != player) {
            ticks = (int) Math.round(ticks * AttunementConfig.pvpEffectScale());
        }
        // 对玩家的倍数配成 0（或小到四舍五入成 0）时屏障根本展不开：这时不记冷却，接下来怪物打出的大伤害照样能展开
        if (ticks <= 0) {
            return false;
        }
        // 接管了 attuned.overload_cooldown（1200 → 900），再按全套的冷却缩减打折
        data.setAttunementOverloadCooldown(ArmorGrowth.computerOverloadCooldown(fullSetStage(player)));
        BARRIER_UNTIL.put(player, now(player) + ticks);
        player.displayClientMessage(Component.translatable("message.essentialcraft5.computer_armor.overload").withStyle(ChatFormatting.LIGHT_PURPLE), true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.8F, 1.6F);
        ArmorAwakenings.overchargePulse(player, source, absorbed);
        return true;
    }

    public static boolean barrierActive(Player player) {
        if (BARRIER_UNTIL.isEmpty()) {
            return false;
        }
        Long until = BARRIER_UNTIL.get(player);
        return until != null && now(player) < until;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onComputerOverloadAttack(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide && blocksByBarrier(player, event.getSource())) {
            event.setCanceled(true);
        }
    }

    // 别的模组直接调 actuallyHurt 不经过攻击事件，这里补挡
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onComputerOverloadHurt(ECLivingHurtEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide && blocksByBarrier(player, event.getSource())) {
            event.setCanceled(true);
        }
    }

    private static boolean blocksByBarrier(Player player, DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && barrierActive(player);
    }

    @SubscribeEvent
    public static void onComputerStageChanged(AttunementStageEvent event) {
        if (event.getFamily() != ECAttunement.COMPUTER_ARMOR || !(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        ModuleCache.invalidate(player);
        if (ComputerArmorEvents.wears(player, ArmorItem.Type.HELMET)) {
            ComputerSealField.sendTerminal(player);
        }
    }

    @SubscribeEvent
    public static void onComputerAttunedServerStopped(ServerStoppedEvent event) {
        LAST_HURT.clear();
        BARRIER_UNTIL.clear();
    }

    public static void setLastHurtForTest(Player player, @Nullable Integer ticksAgo) {
        if (ticksAgo == null) {
            LAST_HURT.remove(player);
        } else {
            LAST_HURT.put(player, now(player) - ticksAgo);
        }
    }

    public static void forgetForTest(Player player) {
        LAST_HURT.remove(player);
        BARRIER_UNTIL.remove(player);
    }
}
