package com.flameforge.essentialcraft5.item.bauble;

import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * 特殊饰品的效果实现（原作 ItemBaublesSpecial.getModifiedValue / onWornTick 和 ECEventHandler 里的饰品分支），事件类和物品类都调这里。
 * 数值照原作，改动写在各方法注释里。
 *
 * <h2>击杀 UBMRU 修正（原作 getModifiedValue，由 UBMRUEvents 依次调用，前一件的结果传给后一件、每次向下取整）</h2>
 * 稳定 +0~99；经验 −10%（拿走的部分每 {@code bauble_limits.experience_ring_ubmru_per_xp} 点变 1 点经验）；生命挂坠 −30%（这部分 ÷30 回血）；医师腰带 → 0；
 * ν −25%（外加范围伤害）；χ ÷2；ω ×2。
 * 只在杀非玩家生物、所得大于 0 时调用（夺取别的玩家的 UBMRU 不吃饰品倍率，见 UBMRUEvents）。
 *
 * <h2>递归标记</h2>
 * ν 的范围伤害、ι 转出的魔法伤害、σ 的反伤都在 {@link #asBaubleDamage} 里打出：这期间的 LivingHurtEvent 不再进 ζ / η / ι / σ 的逻辑
 * （两个戴 σ 的人互打不会来回弹、ι 的魔法伤害不会再被拆一次）。ν 打死的怪不再触发 ν 的范围伤害（{@link #nuChain} 自己的标记）。
 * θ 是防御效果、不会递归，照常生效。
 * <p>
 * 挨打以后自动打回去的那几种（σ 的反弹、宅男全套的反伤）另外套一层 {@link #asReflectDamage}（它里面照样算饰品伤害）：σ 的反弹和普通近战是同一个伤害类型
 * （{@code playerAttack}），只能靠这个标记认出来。交手记录（util/ECCombatTags）不把它当成「对方动过手」，削减模块不给它叠破甲（{@code ECDamageKinds.isReflected}）；
 * ν 的连锁、ι 的魔法伤害是佩戴者自己这一下引出来的，不在这一层里。
 */
public final class BaubleEffects {

    private static final Logger LOGGER = LogUtils.getLogger();

    public static final int ZETA_COST = 300;
    public static final int THETA_COST_PER_DAMAGE = 5000;
    public static final int OMICRON_COST = 500;
    // 原作的数；实际读 bauble_limits.rho_ubmru_per_xp
    public static final int RHO_UBMRU_PER_XP = ECBaubles.Limits.DEFAULT_RHO_UBMRU_PER_XP;
    public static final int TAU_COST = 1000;
    public static final int PHI_COST = 1000;
    public static final int PHI_SHEARS_DAMAGE = 32;
    public static final float NU_DAMAGE = 3F;
    public static final int KAPPA_INTERVAL = 10;
    public static final float KAPPA_EXHAUSTION = 0.01F;
    // 原作每 tick 额外 −1，合并成每 20 tick −20
    public static final int DOCTOR_INTERVAL = 20;

    // 原作 isPotionBad 的八种
    public static final Set<Holder<MobEffect>> DOCTOR_EFFECTS = Set.of(MobEffects.WITHER, MobEffects.POISON, MobEffects.HUNGER, MobEffects.BLINDNESS,
            MobEffects.CONFUSION, MobEffects.DIG_SLOWDOWN, MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS);

    private static final ThreadLocal<int[]> BAUBLE_DAMAGE = ThreadLocal.withInitial(() -> new int[1]);
    private static final ThreadLocal<int[]> REFLECT_DAMAGE = ThreadLocal.withInitial(() -> new int[1]);
    private static final ThreadLocal<int[]> NU_CHAIN = ThreadLocal.withInitial(() -> new int[1]);

    private BaubleEffects() {
    }

    public static boolean has(LivingEntity entity, Item bauble) {
        return SpecialBaubleItem.isWearer(entity) && CuriosCompat.has(entity, bauble);
    }

    @Nullable
    public static IPlayerData data(Player player) {
        return PlayerDataEvents.get(player);
    }

    public static boolean spendUBMRU(Player player, long cost) {
        IPlayerData data = data(player);
        if (data == null || data.getUBMRU() < cost) {
            return false;
        }
        data.setUBMRU((int) Math.max(0L, data.getUBMRU() - cost));
        return true;
    }

    public static void addUBMRU(Player player, long amount) {
        IPlayerData data = data(player);
        if (data != null && amount > 0) {
            data.setUBMRU((int) Math.min(Integer.MAX_VALUE, Math.max(0L, (long) data.getUBMRU() + amount)));
        }
    }

    public static boolean isBoss(Entity entity) {
        return entity.getType().is(Tags.EntityTypes.BOSSES);
    }

    public static boolean isBaubleDamage() {
        return BAUBLE_DAMAGE.get()[0] > 0;
    }

    public static boolean asBaubleDamage(BooleanSupplier action) {
        int[] depth = BAUBLE_DAMAGE.get();
        depth[0]++;
        try {
            return action.getAsBoolean();
        } finally {
            depth[0]--;
        }
    }

    public static boolean isReflectDamage() {
        return REFLECT_DAMAGE.get()[0] > 0;
    }

    public static boolean asReflectDamage(BooleanSupplier action) {
        int[] depth = REFLECT_DAMAGE.get();
        depth[0]++;
        try {
            return asBaubleDamage(action);
        } finally {
            depth[0]--;
        }
    }

    // 多给 3 格，照顾延迟和连锁挖掘。挡的是别的模组用玩家身份远程发的 BreakEvent 和按玩家算的掉落，
    // 不挡的话 ρ 会把一份根本不会掉的经验换成 UBMRU。
    public static boolean isMiningInReach(Player player, BlockPos pos) {
        return player.canInteractWithBlock(pos, 3D);
    }

    public static float stability(float original, ItemStack stack, RandomSource random, Player player) {
        return original + random.nextInt(100);
    }

    // 原作每 4 点换 1 点：UBMRU 平均是基础最大生命的 20 倍，刷怪塔里等于三倍以上的经验；改成 20 点换 1 点（僵尸约 +2、末影人约 +4）。
    // 原作的经验球 5 秒后才能捡，1.20 的经验球没有这个字段，去掉。
    public static float experience(float original, ItemStack stack, RandomSource random, Player player) {
        float tenth = original / 10F;
        int xp = ECBaubles.Limits.roundRandomly(tenth / (double) ECBaubles.Limits.experienceRingUbmruPerXp(), random);
        if (xp > 0 && player.level() instanceof ServerLevel server) {
            Vec3 at = player.position().add(random.nextFloat() - random.nextFloat(), random.nextFloat() - random.nextFloat(),
                    random.nextFloat() - random.nextFloat());
            ExperienceOrb.award(server, at, xp);
        }
        return original - tenth;
    }

    public static float lifePendant(float original, ItemStack stack, RandomSource random, Player player) {
        float part = original / 100F * 30F;
        player.heal(part / 30F);
        return original - part;
    }

    public static float doctorsBelt(float original, ItemStack stack, RandomSource random, Player player) {
        return 0F;
    }

    public static float chi(float original, ItemStack stack, RandomSource random, Player player) {
        return original / 2F;
    }

    public static float omega(float original, ItemStack stack, RandomSource random, Player player) {
        return original * 2F;
    }

    public static float nu(float original, ItemStack stack, RandomSource random, Player player) {
        float part = original / 100F * 25F;
        nuChain(player);
        return original - part;
    }

    // 范围同原作（玩家位置 ±0.5 再 grow(6, 3, 6)）；多了 nu_max_targets 上限，这圈打死的怪不再触发这圈伤害，原作在刷怪塔里会一路连锁下去。
    // 伤害记在玩家头上，PvP、领地照常管得到。
    public static int nuChain(Player player) {
        int[] chaining = NU_CHAIN.get();
        int max = ECBaubles.Limits.nuMaxTargets();
        if (chaining[0] > 0 || max <= 0 || !(player.level() instanceof ServerLevel level)) {
            return 0;
        }
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        AABB box = new AABB(x - 0.5D, y - 0.5D, z - 0.5D, x + 0.5D, y + 0.5D, z + 0.5D).inflate(6D, 3D, 6D);
        List<Monster> mobs = level.getEntitiesOfClass(Monster.class, box, LivingEntity::isAlive);
        mobs.sort(Comparator.comparingDouble(mob -> mob.distanceToSqr(player)));
        DamageSource source = player.damageSources().playerAttack(player);
        int hit = 0;
        chaining[0]++;
        try {
            for (Monster mob : mobs) {
                if (hit >= max) {
                    break;
                }
                if (!mob.isAlive()) {
                    continue;
                }
                hit++;
                asBaubleDamage(() -> mob.hurt(source, NU_DAMAGE));
            }
        } finally {
            chaining[0]--;
        }
        return hit;
    }

    public static void kappaTick(Player player, ItemStack stack) {
        player.causeFoodExhaustion(KAPPA_EXHAUSTION);
        if (player.tickCount % KAPPA_INTERVAL == 0) {
            addUBMRU(player, 1);
        }
    }

    public static void doctorsBeltTick(Player player, ItemStack stack) {
        if (player.tickCount % DOCTOR_INTERVAL == 0) {
            shortenHarmfulEffects(player, DOCTOR_INTERVAL);
        }
    }

    @Nullable
    private static Field durationField;
    private static boolean durationFieldFailed;

    // 至少留 1 tick，让它按原版流程到期、移除属性修饰符；不重新加效果，重新加会重算属性、发事件。
    // duration 是私有的，同原作用反射改，改完要给本人发效果更新包；原作每 tick 减 1，这里每 20 tick 改一次。
    public static int shortenHarmfulEffects(LivingEntity entity, int ticks) {
        Field field = durationField();
        if (field == null || ticks <= 0) {
            return 0;
        }
        int changed = 0;
        for (MobEffectInstance instance : entity.getActiveEffects()) {
            if (!DOCTOR_EFFECTS.contains(instance.getEffect()) || instance.isInfiniteDuration()) {
                continue;
            }
            int duration = instance.getDuration();
            int cut = Math.min(ticks, duration - 1);
            if (cut <= 0) {
                continue;
            }
            try {
                field.setInt(instance, duration - cut);
            } catch (IllegalAccessException e) {
                return changed;
            }
            changed++;
            if (entity instanceof ServerPlayer serverPlayer && serverPlayer.connection != null) {
                serverPlayer.connection.send(new ClientboundUpdateMobEffectPacket(serverPlayer.getId(), instance, false));
            }
        }
        return changed;
    }

    @Nullable
    private static Field durationField() {
        if (durationField == null && !durationFieldFailed) {
            try {
                durationField = ObfuscationReflectionHelper.findField(MobEffectInstance.class, "duration");
            } catch (RuntimeException e) {
                durationFieldFailed = true;
                LOGGER.error("[EC5] 医师腰带找不到 MobEffectInstance.duration，缩短负面效果失效", e);
            }
        }
        return durationField;
    }

    // 种子、胡萝卜、红石粉在 1.12 里不是 ItemBlock，也算非方块掉落
    public static boolean isNonBlockDrop(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        return !(item instanceof BlockItem) || item instanceof ItemNameBlockItem;
    }

    // 放下去再挖回来的东西（红石线 → 红石粉、绊线 → 线、0 龄作物 → 种子）ο 不加，不然放下再挖一次就翻倍。
    // 已经长到最大龄的照样加，那是长出来的收成。
    // 作物按它自己的 isMaxAge 判断（火把花作物 age 属性只有 0~1、最大龄是 2，永远不算长成），别的方块看名叫 age 的整数属性。
    public static boolean isReplantedForm(ItemStack stack, @Nullable BlockState state) {
        if (state == null || state.isAir()) {
            return false;
        }
        Item own = state.getBlock().asItem();
        if (own == Items.AIR || !stack.is(own)) {
            return false;
        }
        return !isGrown(state);
    }

    public static boolean isGrown(BlockState state) {
        if (state.getBlock() instanceof CropBlock crop) {
            return crop.isMaxAge(state);
        }
        for (Property<?> property : state.getProperties()) {
            if (property instanceof IntegerProperty age && "age".equals(property.getName())) {
                return state.getValue(age) >= Collections.max(age.getPossibleValues());
            }
        }
        return false;
    }

    private static boolean omicronCanAdd(ItemStack stack, @Nullable BlockState state) {
        return isNonBlockDrop(stack) && stack.getCount() < stack.getMaxStackSize() && !isReplantedForm(stack, state);
    }

    // 原作每挖一格都先扣 500（挖泥土也扣），这里有东西可加才扣；放下再挖回来的方块自身物品不加，原作放下红石、种子再挖就翻倍。
    // 陶罐的陶片这类方块实体里的动态掉落、机器和法杖代挖的，在 BaubleLootModifiers.OmicronModifier 里挡。
    public static boolean omicronBonus(Player player, BlockPos pos, @Nullable BlockState state, List<ItemStack> loot) {
        if (!has(player, ECBaubles.OMICRON_AMULET.get()) || player.level().isClientSide || !isMiningInReach(player, pos)) {
            return false;
        }
        boolean any = false;
        for (ItemStack stack : loot) {
            if (omicronCanAdd(stack, state)) {
                any = true;
                break;
            }
        }
        if (!any || !spendUBMRU(player, OMICRON_COST)) {
            return false;
        }
        for (ItemStack stack : loot) {
            if (omicronCanAdd(stack, state)) {
                stack.grow(1);
            }
        }
        return true;
    }

    public static boolean tauBonus(Player player, List<ItemStack> loot, RandomSource random) {
        return tauBonus(player, null, loot, random);
    }

    // 只加生物自己掉落表里的东西：原作加在全部掉落上，把一组钻石扔给僵尸再杀掉就能复制。
    // 首领默认不加（tau_affects_bosses）：下界之星、全息投影的遗物和数学核心都是主线里故意设的门槛。
    public static boolean tauBonus(Player player, @Nullable Entity victim, List<ItemStack> loot, RandomSource random) {
        if (!has(player, ECBaubles.TAU_RING.get()) || player.level().isClientSide) {
            return false;
        }
        if (victim != null && isBoss(victim) && !ECBaubles.Limits.tauAffectsBosses()) {
            return false;
        }
        boolean any = false;
        for (ItemStack stack : loot) {
            if (!stack.isEmpty()) {
                any = true;
                break;
            }
        }
        if (!any || !spendUBMRU(player, TAU_COST)) {
            return false;
        }
        for (ItemStack stack : loot) {
            if (!stack.isEmpty()) {
                stack.setCount(Math.max(stack.getCount(), Math.min(stack.getMaxStackSize(), stack.getCount() + random.nextInt(3))));
            }
        }
        return true;
    }
}
