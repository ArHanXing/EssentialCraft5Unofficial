package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.BootstrapClient;
import com.flameforge.essentialcraft5.gun.LensEffects;
import com.flameforge.essentialcraft5.item.bauble.BaubleEffects;
import com.flameforge.essentialcraft5.item.ember.InlayEvents;
import com.flameforge.essentialcraft5.api.MatrixRanks;
import com.flameforge.essentialcraft5.matrix.MatrixRank;
import com.flameforge.essentialcraft5.matrix.MatrixResonance;
import com.flameforge.essentialcraft5.matrix.MatrixResonanceConfig;
import com.flameforge.essentialcraft5.matrix.MatrixTooltip;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.registry.ECEffects;
import com.flameforge.essentialcraft5.registry.ECStaffs;
import com.flameforge.essentialcraft5.registry.ECTags;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import com.flameforge.essentialcraft5.util.ECLandedHit;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

// 打实在 LivingDamageEvent LOWEST 记、本刻末结算：后来被取消的、伤害成了 0 又没打掉伤害吸收的不算；被 PvP、队伍、领地拦下的不发这个事件。
// 效果没加上不扣 MRU；给过 +10% 增伤的那一下打实了照扣，不能白拿增伤；同一刻同一对只扣一次。
// 同一刻、同一名玩家对同一个生物只结算第一段成了的；饰品打出的、尖刺圆盾的范围伤害不算武器打的。
// 特性增伤进 GearCombatEvents 的总闸池子，相加后封顶；神圣重锤打亡灵在本类 NORMAL 单独乘。只在服务端。
public final class MatrixTraits {

    public static final int MAX_PENDING = 256;

    // BONUS：效果没加上，但这一下吃了特性的 +10%，照扣一次钱
    public enum Applied {
        NONE, CORROSION, FREEZE, DISPEL, DRAIN, RETALIATE, BONUS
    }

    private record Pending(LivingDamageEvent event, ServerPlayer player, LivingEntity target, ItemStack weapon, int type, int level, boolean trait,
                           boolean bonus, boolean absorbed) {
    }

    private record HitKey(UUID player, LivingEntity other, boolean trait) {
    }

    private record WeaponMultiplier(Supplier<? extends Item> item, DoubleSupplier multiplier) {
    }

    private static final PerThreadList<Pending> PENDING = new PerThreadList<>();
    // 增伤在 LivingHurtEvent 给，打实以后才扣钱，先记在这里；每次 flush 清
    private static final Set<HitKey> BONUS_GIVEN = ConcurrentHashMap.newKeySet();
    private static final List<WeaponMultiplier> WEAPON_MULTIPLIERS = new CopyOnWriteArrayList<>();
    // 用服务端刻数：全服一条时间线，不受各维度 gameTime 不同的影响
    private static final Map<LivingEntity, Integer> DISPEL_READY = new WeakHashMap<>();
    private static boolean initialized;

    private MatrixTraits() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        registerWeaponMultiplier(ECStaffs.HOLY_MACE, ECStaffs.Config::holyMaceTraitMultiplier);
        MatrixTooltip.register(MatrixResonance::appendTooltip);
    }

    // 物品按需取，注册之前登记也行
    public static void registerWeaponMultiplier(Supplier<? extends Item> item, DoubleSupplier multiplier) {
        WEAPON_MULTIPLIERS.add(new WeaponMultiplier(item, multiplier));
    }

    public static double weaponMultiplier(ItemStack weapon) {
        for (WeaponMultiplier entry : WEAPON_MULTIPLIERS) {
            Item item = entry.item().get();
            if (item != null && weapon.is(item)) {
                return Math.max(0D, entry.multiplier().getAsDouble());
            }
        }
        return 1D;
    }

    public static boolean isAttuned(ItemStack weapon) {
        return !weapon.isEmpty() && weapon.is(ECTags.MATRIX_ATTUNED);
    }

    public static double strength(int level, ItemStack weapon, @Nullable Entity target) {
        return MatrixResonance.traitMultiplier(level) * weaponMultiplier(weapon) * MatrixResonance.pvpScale(target);
    }

    public static double traitBonus(DamageSource source, LivingEntity target) {
        ServerPlayer player = weaponAttacker(source, target);
        if (player == null) {
            return 0D;
        }
        ItemStack weapon = player.getMainHandItem();
        if (!isAttuned(weapon)) {
            return 0D;
        }
        int type = MatrixResonance.type(player);
        int level = MatrixResonance.level(player);
        double bonus = switch (level <= 0 ? MatrixResonance.NEUTRAL : type) {
            case MatrixResonance.CHAOS -> ECEffects.CORROSION.isPresent() && target.hasEffect(ECEffects.CORROSION.get())
                    ? MatrixResonanceConfig.chaosTraitBonusVsCorroded() : 0D;
            case MatrixResonance.FROZEN -> target.isFullyFrozen() ? MatrixResonanceConfig.frozenTraitBonusVsFrozen() : 0D;
            default -> 0D;
        };
        if (!(bonus > 0D) || !MRUDrain.canAfford(player, weapon, MatrixResonanceConfig.traitMruCost())) {
            return 0D;
        }
        return bonus * MatrixResonance.pvpScale(target);
    }

    public static double holyMaceBonus(DamageSource source, LivingEntity target) {
        if (target.getMobType() != MobType.UNDEAD) {
            return 0D;
        }
        ServerPlayer player = weaponAttacker(source, target);
        return player != null && player.getMainHandItem().is(ECStaffs.HOLY_MACE.get()) ? ECStaffs.Config.holyMaceUndeadBonus() : 0D;
    }

    @Nullable
    private static ServerPlayer weaponAttacker(DamageSource source, LivingEntity target) {
        if (!(source.getEntity() instanceof ServerPlayer player) || player == target || !ECProtection.isRealPlayer(player)
                || BaubleEffects.isBaubleDamage() || InlayEvents.isNotWeaponHit()) {
            return null;
        }
        return InlayEvents.weaponHit(source, player, player.getMainHandItem()) ? player : null;
    }

    static void note(LivingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        List<Pending> pendings = PENDING.mine();
        if (pendings.size() >= MAX_PENDING || !ECLandedHit.landed(event)) {
            return;
        }
        DamageSource source = event.getSource();
        ServerPlayer attacker = weaponAttacker(source, victim);
        if (attacker != null) {
            ItemStack weapon = attacker.getMainHandItem();
            int level = MatrixResonance.level(attacker);
            if (level > 0 && isAttuned(weapon)) {
                boolean bonus = BONUS_GIVEN.contains(new HitKey(attacker.getUUID(), victim, true));
                pendings.add(new Pending(event, attacker, victim, weapon, MatrixResonance.type(attacker), level, true, bonus,
                        ECLandedHit.absorbed(event) > 0F));
            }
        }
        // 凝滞反冻给真正挥过来的那只（直接实体：替主人咬人的宠物冻宠物）；近战口径同凝滞减伤（魔法、无视护甲的不算），荆棘之类的反伤不算
        if (victim instanceof ServerPlayer player && ECProtection.isRealPlayer(player) && MatrixResonance.frozenMeleeHit(source, player)
                && source.getDirectEntity() instanceof LivingEntity hitter && hitter != player && !ECDamageKinds.isReflected(source)
                && pendings.size() < MAX_PENDING) {
            int level = MatrixResonance.level(player, MatrixResonance.FROZEN);
            if (level > 0) {
                pendings.add(new Pending(event, player, hitter, ItemStack.EMPTY, MatrixResonance.FROZEN, level, false, false,
                        ECLandedHit.absorbed(event) > 0F));
            }
        }
    }

    public static int flush() {
        BONUS_GIVEN.clear();
        if (PENDING.isEmpty()) {
            return 0;
        }
        List<Pending> batch = PENDING.drain();
        Set<HitKey> done = new HashSet<>();
        int applied = 0;
        for (Pending pending : batch) {
            HitKey key = new HitKey(pending.player().getUUID(), pending.target(), pending.trait());
            if (done.contains(key)) {
                continue;
            }
            if (resolve(pending) != Applied.NONE) {
                done.add(key);
                applied++;
            }
        }
        return applied;
    }

    public static int pendingCount() {
        return PENDING.size();
    }

    private static Applied resolve(Pending pending) {
        LivingDamageEvent event = pending.event();
        ServerPlayer player = pending.player();
        // 记下以后被取消、或者被改成 0 又没吃到伤害吸收的，不算打实
        if (event.isCanceled() || !(event.getAmount() > 0F || pending.absorbed()) || player.isRemoved()) {
            return Applied.NONE;
        }
        if (!pending.trait()) {
            return retaliate(player, pending.target(), pending.level()) ? Applied.RETALIATE : Applied.NONE;
        }
        Applied applied = trigger(player, pending.target(), pending.weapon(), pending.type(), pending.level(), event.getAmount());
        if (applied == Applied.NONE && pending.bonus()) {
            // 增伤已经给了、效果没加上：照扣一次（扣不起就算了，增伤那一刻是付得起的）
            int cost = MatrixResonanceConfig.traitMruCost();
            if (cost <= 0 || MRUDrain.playerUseMRU(player, pending.weapon(), cost)) {
                return Applied.BONUS;
            }
        }
        return applied;
    }

    public static void registerGearSources() {
        com.flameforge.essentialcraft5.item.attunement.GearPool.registerOffense("trait", context -> {
            double trait = traitBonus(context.source(), context.target());
            if (trait > 0D && context.source().getEntity() instanceof ServerPlayer player) {
                markBonus(player, context.target());
            }
            return trait;
        });
    }

    private static void markBonus(ServerPlayer player, LivingEntity target) {
        if (BONUS_GIVEN.size() < MAX_PENDING) {
            BONUS_GIVEN.add(new HitKey(player.getUUID(), target, true));
        }
    }

    // 挂在目标身上的三种要目标还活着；吸取回给自己，打死的那一下也算
    public static Applied trigger(ServerPlayer player, LivingEntity target, ItemStack weapon, int type, int level, float dealt) {
        int cost = MatrixResonanceConfig.traitMruCost();
        if (level <= 0 || !MRUDrain.canAfford(player, weapon, cost)) {
            return Applied.NONE;
        }
        double strength = strength(level, weapon, target);
        if (!(strength > 0D)) {
            return Applied.NONE;
        }
        Applied applied = Applied.NONE;
        switch (type) {
            case MatrixResonance.CHAOS -> {
                if (target.isAlive() && LensEffects.corrode(target, player, scaled(LensEffects.Config.corrosionTicks(), strength))) {
                    applied = Applied.CORROSION;
                }
            }
            case MatrixResonance.FROZEN -> {
                if (target.isAlive() && LensEffects.freeze(target, scaled(LensEffects.Config.freezePerHit(), strength))) {
                    applied = Applied.FREEZE;
                }
            }
            case MatrixResonance.MAGIC -> {
                if (target.isAlive() && LensEffects.Config.dispel() && dispelReady(target) && LensEffects.dispelOne(target) != null) {
                    markDispelled(target);
                    applied = Applied.DISPEL;
                }
            }
            case MatrixResonance.SHADE -> {
                if (LensEffects.drain(player, dealt, LensEffects.Config.drainPercent() * strength)) {
                    applied = Applied.DRAIN;
                }
            }
            default -> {
            }
        }
        if (applied != Applied.NONE && cost > 0) {
            MRUDrain.playerUseMRU(player, weapon, cost);
        }
        return applied;
    }

    public static boolean retaliate(Player victim, LivingEntity attacker, int level) {
        if (!attacker.isAlive() || attacker.level() != victim.level()) {
            return false;
        }
        int ticks = scaled(MatrixResonanceConfig.frozenRetaliationTicks(level), MatrixResonance.pvpScale(attacker));
        return LensEffects.freeze(attacker, ticks);
    }

    private static int scaled(int base, double factor) {
        if (base <= 0 || !(factor > 0D)) {
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, Math.round(base * factor));
    }

    private static boolean dispelReady(LivingEntity target) {
        Integer ready = DISPEL_READY.get(target);
        return ready == null || now() >= ready;
    }

    private static void markDispelled(LivingEntity target) {
        int cooldown = MatrixResonanceConfig.magicTraitDispelCooldown();
        if (cooldown > 0) {
            DISPEL_READY.put(target, now() + cooldown);
        }
    }

    private static int now() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null ? 0 : server.getTickCount();
    }

    public static void clearDispelCooldowns() {
        DISPEL_READY.clear();
    }

    public static void appendTooltip(ItemStack weapon, @Nullable Player viewer, List<Component> tooltip) {
        double multiplier = weaponMultiplier(weapon);
        tooltip.add(Component.translatable("tooltip.essentialcraft5.matrix_trait", MatrixResonanceConfig.traitMruCost()).withStyle(ChatFormatting.DARK_AQUA));
        if (multiplier != 1D) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.matrix_trait.multiplier", MatrixResonance.decimal(multiplier))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        int level = MatrixResonance.level(viewer);
        if (viewer == null || level <= 0) {
            // 暗影属性要八阶才有相性，「要三阶」那句对他不对
            if (viewer != null && MatrixResonance.type(viewer) == MatrixResonance.SHADE && MatrixRanks.get(viewer) < MatrixResonance.SHADE_RANK) {
                tooltip.add(Component.translatable("tooltip.essentialcraft5.soul_stone.alignment_shade_locked", MatrixRank.rankName(MatrixResonance.SHADE_RANK))
                        .withStyle(ChatFormatting.DARK_GRAY));
            } else {
                tooltip.add(Component.translatable("tooltip.essentialcraft5.matrix_trait.inactive").withStyle(ChatFormatting.DARK_GRAY));
            }
            return;
        }
        int type = MatrixResonance.type(viewer);
        double strength = MatrixResonance.traitMultiplier(level) * multiplier;
        tooltip.add(Component.translatable("tooltip.essentialcraft5.matrix_trait.active",
                MatrixResonance.alignmentName(type, level).withStyle(ChatFormatting.LIGHT_PURPLE), effectLine(type, strength)).withStyle(ChatFormatting.DARK_GRAY));
    }

    public static MutableComponent effectLine(int type, double strength) {
        String key = "tooltip.essentialcraft5.matrix_trait." + MatrixResonance.key(type);
        return switch (type) {
            case MatrixResonance.CHAOS -> Component.translatable(key, MatrixResonance.decimal(scaled(LensEffects.Config.corrosionTicks(), strength) / 20D),
                    MatrixResonance.percent(MatrixResonanceConfig.chaosTraitBonusVsCorroded()));
            case MatrixResonance.FROZEN -> Component.translatable(key, scaled(LensEffects.Config.freezePerHit(), strength),
                    MatrixResonance.percent(MatrixResonanceConfig.frozenTraitBonusVsFrozen()));
            case MatrixResonance.MAGIC -> Component.translatable(key, MatrixResonance.decimal(MatrixResonanceConfig.magicTraitDispelCooldown() / 20D));
            case MatrixResonance.SHADE -> Component.translatable(key, MatrixResonance.percent(LensEffects.Config.drainPercent() * strength / 100D));
            default -> Component.empty();
        };
    }

    // 类名带模块前缀：Forge 按包名 + 简单类名 + 方法名 + 事件类型认监听器
    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class MatrixTraitEvents {

        private MatrixTraitEvents() {
        }

        // 神圣重锤打亡灵是武器本身的克制，同原版亡灵杀手，不进总闸的池子，单独乘
        @SubscribeEvent
        public static void matrixTraitHurt(LivingHurtEvent event) {
            LivingEntity target = event.getEntity();
            float amount = event.getAmount();
            if (target.level().isClientSide() || !(amount > 0F)) {
                return;
            }
            double holy = holyMaceBonus(event.getSource(), target);
            if (holy > 0D) {
                event.setAmount((float) (amount * (1D + holy)));
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void matrixTraitDamage(LivingDamageEvent event) {
            if (!event.getEntity().level().isClientSide()) {
                note(event);
            }
        }

        @SubscribeEvent
        public static void matrixTraitServerTick(TickEvent.ServerTickEvent event) {
            if (event.phase == TickEvent.Phase.END && (!PENDING.isEmpty() || !BONUS_GIVEN.isEmpty())) {
                flush();
            }
        }

        @SubscribeEvent
        public static void matrixTraitServerStopping(ServerStoppingEvent event) {
            PENDING.clear();
            BONUS_GIVEN.clear();
            DISPEL_READY.clear();
        }
    }

    // 事件类双端都有，客户端类只在 lambda 里加载
    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
    public static final class MatrixTraitTooltips {

        private MatrixTraitTooltips() {
        }

        @SubscribeEvent
        public static void matrixTraitTooltip(ItemTooltipEvent event) {
            ItemStack stack = event.getItemStack();
            // 同调装备没按住 Shift 时，矩阵特性几行和物品说明一起收起
            if (!isAttuned(stack) || com.flameforge.essentialcraft5.client.AttunementTooltips.holdsBackNotes(event)) {
                return;
            }
            Player viewer = event.getEntity() != null ? event.getEntity()
                    : DistExecutor.<Player>unsafeCallWhenOn(Dist.CLIENT, () -> BootstrapClient::localPlayer);
            appendTooltip(stack, viewer, event.getToolTip());
        }
    }
}
