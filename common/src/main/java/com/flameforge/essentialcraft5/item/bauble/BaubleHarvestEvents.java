package com.flameforge.essentialcraft5.item.bauble;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.GlowSquid;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

// π 由原作 ×3 改 ×2（新版多了幽匿块，×3 再加 χ 就是六倍）；π、ρ 默认只认 #c:ores，幽匿块能无限刷；π 的 5% 只在挖下来掉的不是方块自己时掷，不然放回去再挖能无限掷。
// χ 改成捡的时候另给 50%：经验球会合并，翻倍会越捡越多。HIGH 记下球的数值，LOWEST（收已取消的）确认球真被捡走才给，球还在的不给，不然下一 tick 再碰就是无限经验。
// π、ρ 用 LOW：有的工具模组在 LOWEST 记下经验值、之后自己按记下的值掉；LOW 又在 Curios 重算经验（HIGHEST）和领地（NORMAL）之后。权限探测、法杖代挖、触及距离外、创造模式都不算。
// φ 原作先扣剪刀耐久再看剪不剪得出（右键猪也掉 32 耐久），这里剪得出才扣；原作靠没在挥手限频，这里改成每人 phi_cooldown_ticks 刻冷却。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class BaubleHarvestEvents {

    public static final float PI_BONUS_CHANCE = 0.05F;

    private static final Map<Player, Long> LAST_SHEAR = new WeakHashMap<>();

    private BaubleHarvestEvents() {
    }

    // LOW 不用 LOWEST：有的模组在 LOWEST 记经验值，见类注释
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onBaubleBlockBreak(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof Player player) || player.level().isClientSide || ECProtection.isProbing() || ECProtection.isGuardedBreak() || player.isCreative()
                || !SpecialBaubleItem.isWearer(player) || !BaubleEffects.isMiningInReach(player, event.getPos())) {
            return;
        }
        applyBreakExperience(player, event);
    }

    public static boolean countsForMiningXp(BlockState state) {
        return !ECBaubles.Limits.miningXpOresOnly() || state.is(Tags.Blocks.ORES);
    }

    // 先 π 再 ρ，同原作同一个处理器里的顺序
    public static void applyBreakExperience(Player player, BlockDropsEvent event) {
        if (!countsForMiningXp(event.getState())) {
            return;
        }
        if (BaubleEffects.has(player, ECBaubles.PI_BELT.get())) {
            int xp = ECBaubles.Limits.roundRandomly(event.getDroppedExperience() * ECBaubles.Limits.piXpMultiplier(), player.getRandom());
            // 先掷骰再看掉落：只有掷中的那 5% 才去算一次掉落表
            if (xp <= 0 && piRoll(player) < PI_BONUS_CHANCE && piBonusEligible(player, event)) {
                xp = 1;
            }
            event.setDroppedExperience(Math.max(0, xp));
        }
        if (BaubleEffects.has(player, ECBaubles.RHO_RING.get())) {
            int xp = event.getDroppedExperience();
            if (xp > 0) {
                BaubleEffects.addUBMRU(player, (long) xp * ECBaubles.Limits.rhoUbmruPerXp());
                event.setDroppedExperience(0);
            }
        }
    }

    // 挖下来就是方块自己的（精准采集、远古残骸）放回去再挖等于无限掷骰，不算。
    // 不传玩家：ο 的修改器看挖的人，传了会在这里多扣一次 UBMRU；只在掷中以后调，每 20 次挖掘才算一次掉落表。
    public static boolean piBonusEligible(Player player, BlockDropsEvent event) {
        BlockState state = event.getState();
        ServerLevel level = event.getLevel();
        if (!player.hasCorrectToolForDrops(state, level, event.getPos())) {
            return false;
        }
        Item self = state.getBlock().asItem();
        List<ItemStack> drops = Block.getDrops(state, level, event.getPos(), level.getBlockEntity(event.getPos()), null, player.getMainHandItem());
        return !drops.isEmpty() && drops.stream().noneMatch(stack -> stack.is(self));
    }

    @Nullable
    private static volatile Float testPiRoll;

    private static float piRoll(Player player) {
        Float forced = testPiRoll;
        return forced != null ? forced : player.getRandom().nextFloat();
    }

    // 只在同一段同步代码里设、测、还原
    public static void setPiRollForTest(@Nullable Float roll) {
        testPiRoll = roll;
    }

    // LOW、不收已取消的：领地模组在更高优先级取消的交互（别人领地里的牛羊）不剪。
    // 混合端插件在发 Forge 事件之前就拦，这里收不到。
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onBaubleEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || !isShears(event.getItemStack()) || !BaubleEffects.has(player, ECBaubles.PHI_RING.get())) {
            return;
        }
        shear(player, event.getHand(), event.getItemStack(), event.getTarget());
    }

    public static boolean isShears(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof ShearsItem || stack.is(Tags.Items.TOOLS_SHEAR));
    }

    public static boolean shear(Player player, InteractionHand hand, ItemStack shears, Entity target) {
        Level level = player.level();
        if (level.isClientSide || !target.isAlive()) {
            return false;
        }
        long now = level.getGameTime();
        Long last = LAST_SHEAR.get(player);
        if (last != null && now >= last && now - last < ECBaubles.Limits.phiCooldown()) {
            return false;
        }
        ItemStack product = shearProduct(target, player.getRandom());
        if (product.isEmpty() || !BaubleEffects.spendUBMRU(player, BaubleEffects.PHI_COST)) {
            return false;
        }
        LAST_SHEAR.put(player, now);
        shears.hurtAndBreak(BaubleEffects.PHI_SHEARS_DAMAGE, player, LivingEntity.getSlotForHand(hand));
        ItemEntity drop = new ItemEntity(level, target.getX(), target.getY(), target.getZ(), product);
        RandomSource random = level.getRandom();
        // 原作：竖直 +0~0.05，水平 ±0.1
        drop.setDeltaMovement(drop.getDeltaMovement().add((random.nextFloat() - random.nextFloat()) * 0.1F, random.nextFloat() * 0.05F,
                (random.nextFloat() - random.nextFloat()) * 0.1F));
        level.addFreshEntity(drop);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1F, 1F);
        player.swing(hand, true);
        return true;
    }

    // 子类跟着父类走（哞菇算牛、尸壳算僵尸）；岩浆怪是史莱姆的子类，要先判断
    public static ItemStack shearProduct(Entity entity, RandomSource random) {
        int count = 1 + random.nextInt(3);
        if (entity instanceof Cow) {
            return new ItemStack(Items.LEATHER, count);
        }
        if (entity instanceof Chicken) {
            return new ItemStack(Items.FEATHER, count);
        }
        if (entity instanceof Squid squid) {
            return new ItemStack(squid instanceof GlowSquid ? Items.GLOW_INK_SAC : Items.INK_SAC, count);
        }
        if (entity instanceof Spider) {
            return new ItemStack(Items.STRING, count);
        }
        if (entity instanceof Creeper) {
            return new ItemStack(Items.GUNPOWDER, count);
        }
        if (entity instanceof Skeleton) {
            return new ItemStack(Items.BONE_MEAL, count);
        }
        if (entity instanceof MagmaCube) {
            return new ItemStack(Items.MAGMA_CREAM, count);
        }
        if (entity instanceof Slime) {
            return new ItemStack(Items.SLIME_BALL, count);
        }
        if (entity instanceof Zombie) {
            return new ItemStack(Items.ROTTEN_FLESH, count);
        }
        if (entity instanceof SnowGolem) {
            // 1.12 Blocks.SNOW 是雪块
            return new ItemStack(Items.SNOW_BLOCK, count);
        }
        return ItemStack.EMPTY;
    }

    // 只在服务端线程读写，LOWEST 用完就清
    @Nullable
    private static PlayerXpEvent.PickupXp chiPending;
    private static int chiPendingValue;

    // 要赶在 Curios（NORMAL）改球的数值之前记下
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBaublePickupXpBefore(PlayerXpEvent.PickupXp event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || !BaubleEffects.has(player, ECBaubles.CHI_RING.get())) {
            return;
        }
        chiPending = event;
        chiPendingValue = event.getOrb().value;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onBaublePickupXp(PlayerXpEvent.PickupXp event) {
        if (chiPending != event) {
            return;
        }
        int value = chiPendingValue;
        chiPending = null;
        chiPendingValue = 0;
        if (event.isCanceled() && !event.getOrb().isRemoved()) {
            return;
        }
        int bonus = chiBonus(value, event.getEntity().getRandom());
        if (bonus > 0) {
            event.getEntity().giveExperiencePoints(bonus);
        }
    }

    public static int chiBonus(int orbValue, RandomSource random) {
        return orbValue <= 0 ? 0 : ECBaubles.Limits.roundRandomly(orbValue * ECBaubles.Limits.chiXpBonus(), random);
    }

    @SubscribeEvent
    public static void onBaubleLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_SHEAR.remove(event.getEntity());
    }
}
