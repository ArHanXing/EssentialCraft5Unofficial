package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.registry.ECStaffs;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

// 只拉看得见的、不是别人丢的、自己能动的那格里的：隔墙水道、别人仓库漏出来的、别人领地里刷怪塔的产出都不拉。
// 原作经验球用 1.12 的 AxisAlignedBB.expand，只往正方向扩，只拉一个卦限里的；现在和掉落物一样对称。
public class MagnetizingStaffItem extends MRUStaffItem {

    /** 每几刻一次（原作 count % 8 == 0） */
    public static final int INTERVAL = 8;
    /** 每次的花费（原作 playerUseMRU(…, 50)） */
    public static final int COST = 50;
    /** 原作玩家脚下 1×1×1 的框 grow(12, 6, 12)：水平 ±12.5（以玩家为中心），竖直从脚下 −6 到 +7 */
    public static final double RANGE_H = 12D;
    public static final double RANGE_DOWN = 6D;
    public static final double RANGE_UP = 7D;
    /** 原作每次推的速度 */
    private static final double PULL = 0.1D;
    private static final double LIFT = 0.5D;
    /** 按住的时长上限（原作 Integer.MAX_VALUE；72000 刻 = 1 小时，是 INTERVAL 的整数倍） */
    private static final int USE_DURATION = 72000;

    public MagnetizingStaffItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (level.isClientSide || !isPulseTick(getUseDuration(stack, entity) - remainingUseDuration)) {
            return;
        }
        if (!(entity instanceof Player player) || !ECProtection.isRealPlayer(player)) {
            return;
        }
        if (!MRUDrain.playerUseMRU(player, stack, COST)) {
            tellNoMRU(player, COST);
            return;
        }
        pulse(level, player);
    }

    // 原作 count % 8 == 0，count 从 Integer.MAX_VALUE 往下数，所以是第 7、15、23…… 刻
    public static boolean isPulseTick(int elapsed) {
        return elapsed % INTERVAL == INTERVAL - 1;
    }

    public record Pulse(int items, int orbs) {
    }

    public static Pulse pulse(Level level, Player player) {
        return pulse(level, player, RANGE_H);
    }

    // GameTest 用小范围，免得推到旁边别的测试的掉落物
    public static Pulse pulse(Level level, Player player, double rangeH) {
        return pulse(level, player, rangeH, item -> true);
    }

    // 吸附模块只吸没人扔的，靠 extra 过滤；extra 在查实体时就筛掉，不占每次的件数名额，经验球不受它影响
    public static Pulse pulse(Level level, Player player, double rangeH, Predicate<ItemEntity> extra) {
        // 原作：玩家脚下 1×1×1 的框 grow(12, 6, 12) → 水平 ±12.5、竖直 −6 ~ +7
        double half = 0.5D + rangeH;
        AABB box = new AABB(player.getX() - half, player.getY() - RANGE_DOWN, player.getZ() - half,
                player.getX() + half, player.getY() + RANGE_UP, player.getZ() + half);
        Vec3 eye = player.getEyePosition();
        Comparator<Entity> nearest = Comparator.comparingDouble(e -> e.distanceToSqr(player));

        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, box,
                item -> item.isAlive() && mayPull(item, player) && extra.test(item));
        items.sort(nearest);
        int pulledItems = pullVisible(level, player, eye, items, ECStaffs.Config.magnetMaxItems(), item -> mayPullFrom(level, player, item));

        List<ExperienceOrb> orbs = level.getEntitiesOfClass(ExperienceOrb.class, box, Entity::isAlive);
        orbs.sort(nearest);
        int pulledOrbs = pullVisible(level, player, eye, orbs, ECStaffs.Config.magnetMaxOrbs(), orb -> mayPullFrom(level, player, orb));
        return new Pulse(pulledItems, pulledOrbs);
    }

    private static <T extends Entity> int pullVisible(Level level, Player player, Vec3 eye, List<T> sorted, int max, Predicate<T> allowed) {
        int pulled = 0;
        for (int i = 0; i < sorted.size() && i < max; i++) {
            T entity = sorted.get(i);
            Vec3 center = entity.position().add(0D, entity.getBbHeight() / 2D, 0D);
            if (level.clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) {
                continue;
            }
            if (!allowed.test(entity)) {
                continue;
            }
            push(entity, player);
            pulled++;
        }
        return pulled;
    }

    // 预算用完、区块没加载（UNKNOWN）的这一下先不拉，下一下再问；看得见之后才问，看不见的不发探测
    public static boolean mayPullFrom(Level level, Player player, Entity entity) {
        return ECProtection.check(player, level, entity.blockPosition(), player) == ECProtection.Verdict.ALLOW;
    }

    private static void push(Entity entity, Player player) {
        double dx = player.getX() < entity.getX() ? -PULL : PULL;
        double dy = player.getY() < entity.getY() ? -PULL : LIFT;
        double dz = player.getZ() < entity.getZ() ? -PULL : PULL;
        entity.setDeltaMovement(entity.getDeltaMovement().add(dx, dy, dz));
        entity.hasImpulse = true;
    }

    public static boolean mayPull(ItemEntity item, Player player) {
        UUID self = player.getUUID();
        UUID thrower = ECItemEntities.thrower(item);
        if (thrower != null && !thrower.equals(self)) {
            return false;
        }
        return ECItemEntities.pickableBy(item, self);
    }

    @Override
    protected void addUsage(ItemStack stack, List<Component> tooltip) {
        tooltip.add(usage("tooltip.essentialcraft5.magnetizing_staff.use", COST));
    }
}
