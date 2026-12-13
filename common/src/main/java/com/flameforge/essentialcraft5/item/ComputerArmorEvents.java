package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.gun.RayHitGate;
import com.flameforge.essentialcraft5.item.armor.MRUShield;
import com.flameforge.essentialcraft5.item.bauble.BaubleEffects;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.network.C2SComputerArmorPacket;
import com.flameforge.essentialcraft5.network.GearFx;
import com.flameforge.essentialcraft5.network.GearFxLimiter;
import com.flameforge.essentialcraft5.network.S2CBoardFlyingPacket;
import com.flameforge.essentialcraft5.registry.ECComputer;
import com.flameforge.essentialcraft5.registry.ECSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

// 胸甲免疫在攻击事件里整下取消，不红闪、不出受击声、不设无敌帧（原作在受伤事件里取消，凋零每跳一下都闪）；不含 indirect_magic。
// 反伤只反有直接实体的：轨道打击、射线枪补上攻击者是为了让 PvP、队伍、领地照攻击者管，不是为了吃反伤；排在 MRUShield 之前，挡掉也照反。
// 夜视只删自己给的：「给过」的标记放在持久数据根上，死亡不跟过去；没标记的一律不碰，别处给的隐藏夜视长得一模一样，只按特征认会被每秒删一次。
// 冲刺在服务端把速度设成视线方向 × 强度：原作在客户端加到原速度上，会和下落、鞘翅叠出更大的值，改过的客户端还能无冷却连冲。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ComputerArmorEvents {

    // 客户端登记同名的 KeyMapping，提示框用 Component.keybind 显示玩家现在绑的键
    public static final String KEY_BOOST = "key.essentialcraft5.computer_armor_boost";
    public static final String KEY_NIGHT_VISION = "key.essentialcraft5.computer_armor_night_vision";

    public static final int CHECK_INTERVAL = 20;
    public static final int NIGHT_VISION_TICKS = 400;
    // 400 起每 20 刻查一次，剩 280 时续；原版剩 200 刻以下开始闪，客户端也在自己倒数，
    // 留 80 刻余量，服务端卡到 12 TPS 左右也不会降到 200 以下。
    public static final int NIGHT_VISION_RENEW_BELOW = 300;
    // 同原作
    public static final int FIRE_RESISTANCE_TICKS = 100;
    public static final int TOGGLE_MIN_INTERVAL = 5;
    // 同原作：不到 0.5 设 0
    public static final float MIN_THORNS = 0.5F;
    public static final String NIGHT_VISION_TAG = "essentialcraft5:computer_night_vision";
    // 放在持久数据根上，死亡时不跟过去
    public static final String NIGHT_VISION_GIVEN_TAG = "essentialcraft5:computer_nv_given";
    // UUID 固定，换装时按它去掉
    public static final UUID SWIM_MODIFIER_ID = UUID.nameUUIDFromBytes("essentialcraft5:computer_armor/swim_speed".getBytes(StandardCharsets.UTF_8));

    // 按玩家对象弱引用，下线、重生就清掉；只在服务端线程读写
    private static final Map<Player, Long> LAST_DASH = new WeakHashMap<>();
    private static final Map<Player, Long> LAST_TOGGLE = new WeakHashMap<>();

    private ComputerArmorEvents() {
    }

    public static boolean isPiece(ItemStack stack, ArmorItem.Type type) {
        return stack.getItem() instanceof ComputerArmorItem armor && armor.getType() == type;
    }

    public static boolean wears(LivingEntity entity, ArmorItem.Type type) {
        return isPiece(entity.getItemBySlot(type.getSlot()), type);
    }

    public static boolean hasFullSet(LivingEntity entity) {
        for (ArmorItem.Type type : ArmorItem.Type.values()) {
            if (!wears(entity, type)) {
                return false;
            }
        }
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onComputerArmorAttack(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) {
            return;
        }
        if (isImmune(player, event.getSource())) {
            event.setCanceled(true);
        }
    }

    public static boolean isImmune(Player player, DamageSource source) {
        if (wears(player, ArmorItem.Type.CHESTPLATE)
                && (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.WITHER) || source.is(DamageTypes.STARVE))) {
            return true;
        }
        return wears(player, ArmorItem.Type.BOOTS) && source.is(DamageTypeTags.IS_FALL);
    }

    // NORMAL、不收已取消的，要排在 MRUShield（LOW）之前；混合端挂到 MRUShield.defer 上，放行了才反
    @SubscribeEvent
    public static void onComputerArmorThorns(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide || BaubleEffects.isBaubleDamage()) {
            return;
        }
        DamageSource source = event.getSource();
        if (!reflects(source) || !(source.getEntity() instanceof LivingEntity attacker) || attacker == player || !hasFullSet(player)) {
            return;
        }
        float amount = thornsAmount(event.getAmount(), ECComputer.Config.values().thornsRatio());
        if (amount <= 0F) {
            return;
        }
        if (RayHitGate.isBukkitHybrid()) {
            MRUShield.defer(player, source, List.of(), () -> reflect(player, attacker, amount));
        } else {
            reflect(player, attacker, amount);
        }
    }

    public static boolean reflects(DamageSource source) {
        return !source.is(DamageTypes.THORNS) && source.getDirectEntity() != null;
    }

    public static float thornsAmount(float damage, double ratio) {
        if (!(damage > 0F) || !Float.isFinite(damage) || !(ratio > 0D)) {
            return 0F;
        }
        float amount = (float) (damage * ratio);
        return amount < MIN_THORNS || !Float.isFinite(amount) ? 0F : amount;
    }

    private static void reflect(Player wearer, LivingEntity attacker, float amount) {
        if (!attacker.isAlive() || attacker.isRemoved() || attacker.level() != wearer.level()) {
            return;
        }
        boolean hurt = BaubleEffects.asReflectDamage(() -> attacker.hurt(wearer.damageSources().thorns(wearer), amount));
        if (hurt) {
            // 原作放一声 0.2 音量的 lightning_hit，ECSounds.LIGHTNING_HIT 指的是原版声音
            wearer.level().playSound(null, wearer.getX(), wearer.getY(), wearer.getZ(), ECSounds.LIGHTNING_HIT.get(), SoundSource.PLAYERS, 0.2F, 1F);
        }
    }

    @SubscribeEvent
    public static void onComputerArmorJump(LivingEvent.LivingJumpEvent event) {
        // 按类判断，不碰 ECComputer 的字段（同风之护腿的写法）
        if (event.getEntity() instanceof Player player && wears(player, ArmorItem.Type.LEGGINGS)) {
            double boost = ECComputer.Config.values().leggingsJump();
            if (boost > 0D) {
                Vec3 motion = player.getDeltaMovement();
                player.setDeltaMovement(motion.x, motion.y + boost, motion.z);
            }
        }
    }

    @SubscribeEvent
    public static void onComputerArmorPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % CHECK_INTERVAL != 0) {
            return;
        }
        periodic(player);
    }

    public static void periodic(ServerPlayer player) {
        ECComputer.Config.Values values = ECComputer.Config.values();
        boolean helmet = wears(player, ArmorItem.Type.HELMET);
        if (helmet) {
            if (player.getAirSupply() < player.getMaxAirSupply()) {
                player.setAirSupply(player.getMaxAirSupply());
            }
            FoodData food = player.getFoodData();
            if (food.getFoodLevel() < 20) {
                food.setFoodLevel(20);
            }
            if (values.helmetSaturation() && food.getSaturationLevel() < food.getFoodLevel()) {
                food.setSaturation(food.getFoodLevel());
            }
        }
        if (helmet && nightVisionOn(player)) {
            keepNightVision(player);
        } else {
            removeOwnNightVision(player);
        }
        if (wears(player, ArmorItem.Type.LEGGINGS) && player.isOnFire()) {
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, FIRE_RESISTANCE_TICKS, 0, true, true));
        }
        refreshSwimSpeed(player);
        ComputerBoardItem.refreshIfGranted(player);
    }

    // 放在 PlayerPersisted 下，死亡复制玩家时 Forge 会带过去
    public static boolean nightVisionOn(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(NIGHT_VISION_TAG);
    }

    private static void setNightVision(Player player, boolean on) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (on) {
            persisted.putBoolean(NIGHT_VISION_TAG, true);
        } else {
            persisted.remove(NIGHT_VISION_TAG);
        }
        root.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    // 只看特征，删之前还要看「给过」的标记
    public static boolean isOwnNightVision(@Nullable MobEffectInstance effect) {
        return effect != null && effect.getEffect() == MobEffects.NIGHT_VISION && !effect.isVisible() && !effect.showIcon()
                && !effect.isInfiniteDuration() && effect.getDuration() <= NIGHT_VISION_TICKS;
    }

    public static boolean nightVisionGiven(Player player) {
        return player.getPersistentData().getBoolean(NIGHT_VISION_GIVEN_TAG);
    }

    // 身上的夜视是无限时长、放大等级大于 0、还剩得多的都不碰：addEffect 合并时会把旧效果的图标改成隐藏，
    // 无限时长的随后还会被当成自己那份删掉。
    private static void keepNightVision(Player player) {
        MobEffectInstance current = player.getEffect(MobEffects.NIGHT_VISION);
        if (current != null && (current.isInfiniteDuration() || current.getAmplifier() > 0 || current.getDuration() >= NIGHT_VISION_RENEW_BELOW)) {
            return;
        }
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, NIGHT_VISION_TICKS, 0, false, false, false));
        player.getPersistentData().putBoolean(NIGHT_VISION_GIVEN_TAG, true);
    }

    private static void removeOwnNightVision(Player player) {
        CompoundTag root = player.getPersistentData();
        if (!root.getBoolean(NIGHT_VISION_GIVEN_TAG)) {
            return;
        }
        root.remove(NIGHT_VISION_GIVEN_TAG);
        if (isOwnNightVision(player.getEffect(MobEffects.NIGHT_VISION))) {
            player.removeEffect(MobEffects.NIGHT_VISION);
        }
    }

    public static void handlePacket(ServerPlayer player, byte action) {
        if (action == C2SComputerArmorPacket.NIGHT_VISION) {
            toggleNightVision(player);
        } else if (action == C2SComputerArmorPacket.DASH) {
            tryDash(player);
        }
    }

    public static boolean toggleNightVision(ServerPlayer player) {
        if (player.isSpectator() || !wears(player, ArmorItem.Type.HELMET)) {
            return false;
        }
        long now = player.level().getGameTime();
        Long last = LAST_TOGGLE.get(player);
        if (last != null && now - last >= 0 && now - last < TOGGLE_MIN_INTERVAL) {
            return false;
        }
        LAST_TOGGLE.put(player, now);
        boolean on = !nightVisionOn(player);
        setNightVision(player, on);
        if (on) {
            keepNightVision(player);
        } else {
            removeOwnNightVision(player);
        }
        player.displayClientMessage(Component.translatable(on ? "message.essentialcraft5.computer_armor.night_vision_on"
                : "message.essentialcraft5.computer_armor.night_vision_off").withStyle(ChatFormatting.DARK_AQUA), true);
        return true;
    }

    public static boolean tryDash(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isPassenger() || player.isSleeping() || !hasFullSet(player)) {
            return false;
        }
        ECComputer.Config.Values values = ECComputer.Config.values();
        long now = player.level().getGameTime();
        Long last = LAST_DASH.get(player);
        if (last != null && now - last >= 0 && now - last < values.dashCooldown()) {
            return false;
        }
        if (values.dashMru() > 0 && !MRUDrain.playerUseMRU(player, player.getItemBySlot(EquipmentSlot.CHEST), values.dashMru())) {
            MRUStaffItem.tellNoMRU(player, values.dashMru());
            return false;
        }
        LAST_DASH.put(player, now);
        player.setDeltaMovement(player.getLookAngle().scale(values.dashStrength()));
        player.hurtMarked = true;
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS,
                1F, 0.5F + player.getRandom().nextFloat());
        GearFxLimiter.send(player.serverLevel(), GearFx.JET_DASH, player, player.position(), (float) values.dashStrength(), 4);
        return true;
    }

    @SubscribeEvent
    public static void onComputerArmorChanged(LivingEquipmentChangeEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || event.getSlot().getType() != EquipmentSlot.Type.ARMOR) {
            return;
        }
        ItemStack from = event.getFrom();
        // 同一种物品（只是 MRU、阶之类的 NBT 变了）不算摘下
        boolean removed = from.getItem() instanceof ComputerArmorItem && !event.getTo().is(from.getItem());
        if (entity instanceof Player player) {
            refreshSwimSpeed(player);
            if (removed && event.getSlot() == EquipmentSlot.HEAD) {
                removeOwnNightVision(player);
            }
        }
    }

    public static void refreshSwimSpeed(Player player) {
        AttributeInstance attribute = player.getAttribute(ForgeMod.SWIM_SPEED.get());
        if (attribute == null) {
            return;
        }
        double amount = hasFullSet(player) ? ECComputer.Config.values().swimSpeed() : 0D;
        AttributeModifier current = attribute.getModifier(SWIM_MODIFIER_ID);
        if (current != null && current.getAmount() == amount) {
            return;
        }
        if (current != null) {
            attribute.removeModifier(SWIM_MODIFIER_ID);
        }
        if (amount > 0D) {
            attribute.addTransientModifier(new AttributeModifier(SWIM_MODIFIER_ID, "essentialcraft5 computer_armor swim", amount,
                    AttributeModifier.Operation.ADDITION));
        }
    }

    @SubscribeEvent
    public static void onComputerBoardSyncTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player) {
            ComputerBoardItem.syncFlying(player);
        }
    }

    @SubscribeEvent
    public static void onComputerBoardStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer tracker && event.getTarget() instanceof ServerPlayer target) {
            ComputerBoardItem.sendFlyingState(tracker, target);
        }
    }

    @SubscribeEvent
    public static void onComputerArmorServerStopped(ServerStoppedEvent event) {
        LAST_DASH.clear();
        LAST_TOGGLE.clear();
        ComputerBoardItem.clearFlyingState();
    }
}
