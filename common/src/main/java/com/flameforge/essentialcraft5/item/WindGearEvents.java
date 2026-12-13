package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.network.GearFx;
import com.flameforge.essentialcraft5.network.GearFxLimiter;
import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.data.ECModifierIds;
import com.flameforge.essentialcraft5.item.attunement.AttunementGains;
import com.flameforge.essentialcraft5.registry.ECWindGear;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

// 开挖时换形态用最低优先级、被取消的也照换：领地取消左键只拦挖方块；只在一端换的话客户端每个往返重开一次挖掘，工具来回闪。
// 空中跳由客户端自己提速、不加包：服务端照客户端报的位置挪人，上升 0.5 远低于移动太快的门槛，往上走的移动包原版会清摔落距离。
// 服务端只为给旁人放粒子，从移动包的痕迹认空中跳（见 trackMotion）；按位置判飞行的反作弊会拦，那种服务器把 air_jump_velocity 填 0。
// 疾跑、顺风的修饰符每刻按状态补摘，不靠换装事件：同调写盘改了物品数据时原版当成换了一件。顺风只认敌人射来的，免得对着雪球时钟挂常驻加成。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class WindGearEvents {

    // 同原作；原版起跳 0.42，合计约能跳 2.5 格高
    public static final double LEGGINGS_JUMP_BOOST = 0.2D;

    public static final int STEADFAST_STAGE = 1;
    public static final int SPRINT_STAGE = 2;
    public static final int TAILWIND_STAGE = 3;

    public static final ResourceLocation SPRINT_ID = ECModifierIds.WIND_SPRINT;
    public static final ResourceLocation TAILWIND_SPEED_ID = ECModifierIds.WIND_TAILWIND_SPEED;
    public static final ResourceLocation TAILWIND_ATTACK_ID = ECModifierIds.WIND_TAILWIND_ATTACK;

    public static final double IMPULSE_MIN_RISE = 0.1D;
    // 只受重力时每刻少约 0.08；空中跳的包和前一个下落包挤在同一刻时净值可能还是往下，所以另看比上一刻多升了多少
    public static final double IMPULSE_MIN_GAIN = 0.15D;
    public static final double TELEPORT_DISTANCE = 4D;

    private static final Map<Player, SetState> SERVER = Collections.synchronizedMap(new WeakHashMap<>());

    private WindGearEvents() {
    }

    private static final class SetState {
        boolean tracked;
        @Nullable
        ResourceKey<Level> dimension;
        double lastX;
        double lastY;
        double lastZ;
        double lastDy;
        float lastFall;
        boolean airborne;
        int impulses;
        int tailwind;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) {
            return;
        }
        WindToolForms.onStartMining(event.getEntity(), event.getLevel(), event.getPos());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onPlaceResolved(BlockEvent.EntityPlaceEvent event) {
        WindToolForms.onPlaceResolved(event);
    }

    @SubscribeEvent
    public static void onLivingJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        // 按类判断，不碰 ECWindGear 的字段：万一注册类没接线，碰字段会让它在第一次起跳时才去登记物品（注册期已过，直接崩）
        if (player.getItemBySlot(EquipmentSlot.LEGS).getItem() instanceof WindArmorItem armor && armor.getType() == ArmorItem.Type.LEGGINGS) {
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x, motion.y + LEGGINGS_JUMP_BOOST, motion.z);
        }
        if (!player.level().isClientSide) {
            groundJump(player);
        }
    }

    // 落地包和起跳包挤在同一刻处理时，trackMotion 看不到中间那次着地，在这里清次数。
    // 只认摔落距离是 0 的：服务端重力模拟会把空中的人落到地上，接着空中跳的包往上走时原版也会调 jumpFromGround，那时摔落距离还大于 0。
    private static void groundJump(Player player) {
        SetState state = SERVER.get(player);
        if (state == null || player.fallDistance > 0F) {
            return;
        }
        state.impulses = 0;
        state.airborne = true;
        state.lastFall = 0F;
        state.lastDy = 0D;
    }

    // 乘在别的倍数上、不覆盖，和别的监听器谁先谁后结果一样
    @SubscribeEvent
    public static void windArmorFall(LivingFallEvent event) {
        if (WindArmorItem.fullSetStage(event.getEntity()) < 0) {
            return;
        }
        double multiplier = ECWindGear.Config.values().fallDamageMultiplier();
        if (multiplier < 1D) {
            event.setDamageMultiplier((float) (event.getDamageMultiplier() * multiplier));
        }
    }

    // mayfly 的人双击跳跃是开关飞行，不给空中跳
    public static boolean canAirJump(Player player, int used) {
        if (player.onGround() || player.isPassenger() || player.isSpectator() || player.isSleeping() || player.isFallFlying()
                || player.isInWater() || player.isInLava() || player.onClimbable()
                || player.getAbilities().flying || player.getAbilities().mayfly) {
            return false;
        }
        int stage = WindArmorItem.fullSetStage(player);
        return stage >= 0 && used >= 0 && used < ECWindGear.Config.values().airJumps(stage);
    }

    // 已经比它往上快时什么都不改、返回 false：不让空中跳变成刹车，也不白占一次次数
    public static boolean airJump(Player player, int used) {
        if (!canAirJump(player, used)) {
            return false;
        }
        double velocity = ECWindGear.Config.values().airJumpVelocity();
        Vec3 motion = player.getDeltaMovement();
        if (motion.y >= velocity) {
            return false;
        }
        player.setDeltaMovement(motion.x, velocity, motion.z);
        player.resetFallDistance();
        return true;
    }

    // 上一刻还在地上时按下的那一下，原版 aiStep 已经拿去地面起跳了（它看的是上一刻的 onGround）；
    // 两格高的地方起跳撞上天花板，竖直速度已经是负的，也还是那一下地面起跳。
    public static boolean isAirJumpPress(boolean pressed, boolean grounded, boolean groundedBefore) {
        return pressed && !grounded && !groundedBefore;
    }

    @SubscribeEvent
    public static void windArmorPlayerTickStart(PlayerTickEvent.Pre event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide && !(player instanceof FakePlayer)) {
            serverTickStart(player);
        }
    }

    @SubscribeEvent
    public static void windArmorPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide && !(player instanceof FakePlayer)) {
            serverTick(player);
        }
    }

    // 要在 START 看：这时位置和 onGround 还是最后一个移动包报的，END 时已经被服务端按重力模拟过一刻
    public static void serverTickStart(Player player) {
        int stage = WindArmorItem.fullSetStage(player);
        if (stage < 0) {
            return;
        }
        trackMotion(player, SERVER.computeIfAbsent(player, key -> new SetState()), stage, ECWindGear.Config.values());
    }

    public static void serverTick(Player player) {
        int stage = WindArmorItem.fullSetStage(player);
        if (stage < 0) {
            SERVER.remove(player);
            applyModifiers(player, 0D, 0D, 0D);
            return;
        }
        ECWindGear.Config.Values values = ECWindGear.Config.values();
        SetState state = SERVER.computeIfAbsent(player, key -> new SetState());
        boolean tailwind = stage >= TAILWIND_STAGE && state.tailwind > 0;
        if (state.tailwind > 0) {
            state.tailwind--;
        }
        double sprint = stage >= SPRINT_STAGE && player.isSprinting() ? values.sprintSpeedBonus() : 0D;
        applyModifiers(player, sprint, tailwind ? values.tailwindSpeedBonus() : 0D, tailwind ? values.tailwindAttackSpeedBonus() : 0D);
    }

    // 位置没变就是这一刻没收到移动包，这时的 onGround 是服务端重力模拟出来的，不能拿来清次数。
    // 普通起跳的上升段摔落距离一直是 0，一刻收几个包都不会被认成空中跳。
    private static void trackMotion(Player player, SetState state, int stage, ECWindGear.Config.Values values) {
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        ResourceKey<Level> dimension = player.level().dimension();
        boolean fresh = !state.tracked || state.dimension != dimension;
        if (!fresh && x == state.lastX && y == state.lastY && z == state.lastZ) {
            return;
        }
        boolean grounded = player.onGround() || player.isInWater() || player.isInLava() || player.onClimbable() || player.isPassenger()
                || player.getAbilities().flying || player.isFallFlying();
        float fall = player.fallDistance;
        if (fresh) {
            state.tracked = true;
            state.dimension = dimension;
            state.impulses = 0;
            remember(state, x, y, z, 0D, fall, grounded);
            return;
        }
        double dx = x - state.lastX;
        double dy = y - state.lastY;
        double dz = z - state.lastZ;
        boolean teleported = dx * dx + dy * dy + dz * dz > TELEPORT_DISTANCE * TELEPORT_DISTANCE;
        if (grounded) {
            state.impulses = 0;
        } else if (!teleported && state.airborne && state.lastFall > 0F && fall <= 0F
                && (dy >= IMPULSE_MIN_RISE || dy - state.lastDy >= IMPULSE_MIN_GAIN)
                && state.impulses < values.airJumps(stage)) {
            state.impulses++;
            airJumpEffects(player);
            com.flameforge.essentialcraft5.item.attunement.ArmorAwakenings.stormStep(player, stage);
        }
        remember(state, x, y, z, teleported ? 0D : dy, fall, grounded);
    }

    private static void remember(SetState state, double x, double y, double z, double dy, float fall, boolean grounded) {
        state.lastX = x;
        state.lastY = y;
        state.lastZ = z;
        state.lastDy = dy;
        state.lastFall = grounded ? 0F : fall;
        state.airborne = !grounded;
    }

    // playSound 传玩家是原版的预测写法：服务端调时跳过本人，客户端调时只放给自己；画面客户端先画，收到自己的事件就跳过
    public static void airJumpEffects(Player player) {
        player.level().playSound(player, player.getX(), player.getY(), player.getZ(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 0.4F, 1.6F);
        if (player.level() instanceof ServerLevel level) {
            GearFxLimiter.send(level, GearFx.AIR_JUMP, player, player.position(), 0F, 3);
        }
    }

    public static void onSetDeflected(Player player, Projectile projectile, int stage) {
        if (player.level().isClientSide) {
            return;
        }
        Entity owner = projectile.getOwner();
        if (owner != null) {
            AttunementGains.armorHitAbsorbed(player, player.damageSources().thrown(projectile, owner));
        }
        if (stage >= TAILWIND_STAGE && tailwindSource(player, owner)) {
            int ticks = ECWindGear.Config.values().tailwindTicks();
            if (ticks > 0) {
                SERVER.computeIfAbsent(player, key -> new SetState()).tailwind = ticks;
            }
        }
    }

    // 没有主人的（发射器射出的）、同队伍不许互伤的玩家扔来的不算；女巫药水、雪傀儡雪球按射手自然分开，不另按弹射物种类排除。
    public static boolean tailwindSource(Player player, @Nullable Entity owner) {
        if (!(owner instanceof LivingEntity living) || living == player || living.getUUID().equals(player.getUUID())) {
            return false;
        }
        if (living instanceof Enemy || AttunementGains.isBoss(living)) {
            return true;
        }
        return living instanceof Player shooter && shooter.canHarmPlayer(player);
    }

    public static int tailwindLeft(Player player) {
        SetState state = SERVER.get(player);
        return state == null ? 0 : state.tailwind;
    }

    public static int serverAirJumps(Player player) {
        SetState state = SERVER.get(player);
        return state == null ? 0 : state.impulses;
    }

    public static void forgetForTest(Player player) {
        SERVER.remove(player);
    }

    public static void applyModifiers(Player player, double sprint, double tailwindSpeed, double tailwindAttack) {
        setModifier(player, Attributes.MOVEMENT_SPEED, SPRINT_ID, sprint);
        setModifier(player, Attributes.MOVEMENT_SPEED, TAILWIND_SPEED_ID, tailwindSpeed);
        setModifier(player, Attributes.ATTACK_SPEED, TAILWIND_ATTACK_ID, tailwindAttack);
    }

    private static void setModifier(Player player, Holder<Attribute> attribute, ResourceLocation id, double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier current = instance.getModifier(id);
        if (amount <= 0D) {
            if (current != null) {
                instance.removeModifier(id);
            }
            return;
        }
        if (current != null) {
            if (current.amount() == amount && current.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
                return;
            }
            instance.removeModifier(id);
        }
        instance.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
}
