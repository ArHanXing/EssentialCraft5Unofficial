package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.MRUPresenceEntity;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 原作扫描循环末尾有个无条件的 break，只查了第一段；这里 20 段都查，只做一次覆盖全部 20 段的实体查询、再按段筛选。
// 不把「正在使用」写进 NBT（原作每 tick 改 NBT 会不停同步物品栏），贴图看物品属性；移动只在服务端做，原作两端都移动。
// 原作能把一大团聚集体推进出生点：非管理员不能从外面挪进出生点保护范围、挪出世界边界，本来在里面的只能往外挪。
// 聚集体当前格和目的格都要使用者自己能动，假玩家一律挪不动；被拒不动、不扣耐久。
public class MRUMoverItem extends Item {

    /** 正在使用时为 1（原作 active=true 的贴图） */
    public static final ResourceLocation ACTIVE_PREDICATE = EssentialCraft5.id("active");

    private static final int SEGMENTS = 20;
    /** 每 tick 移动的距离（原作 lookVec / 10） */
    private static final double STEP = 0.1D;

    public MRUMoverItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remainingUseDuration) {
        MRUPresenceEntity target = findTarget(level, user);
        if (target == null) {
            return;
        }
        if (level.isClientSide) {
            // 原作：从玩家位置往聚集体方向放传送门粒子
            level.addParticle(ParticleTypes.PORTAL, user.getX(), user.getY(), user.getZ(),
                    target.getX() - user.getX(), target.getY() - user.getY() - 1D, target.getZ() - user.getZ());
            return;
        }
        Vec3 from = target.position();
        Vec3 destination = from.add(user.getLookAngle().scale(user.isShiftKeyDown() ? STEP : -STEP));
        // 原作能把一大团聚集体推进出生点，新玩家一出生就吃矩阵损伤；这一步不动，也不扣耐久。
        // 先查 canMoveTo 再查 mayMove，前者不花探测预算
        if (!canMoveTo(level, user, from, destination)) {
            return;
        }
        if (!mayMove(level, user, from, destination)) {
            // 按住使用键时每刻都会走到这里：提示每秒最多一次
            if (user instanceof Player player && ECProtection.isRealPlayer(player) && remainingUseDuration % 20 == 0) {
                player.displayClientMessage(Component.translatable("message.essentialcraft5.no_permission").withStyle(ChatFormatting.RED), true);
            }
            return;
        }
        target.setPos(destination.x, destination.y, destination.z);
        if (stack.isDamageableItem() && remainingUseDuration % 20 == 0) {
            stack.hurtAndBreak(1, user, LivingEntity.getSlotForHand(user.getUsedItemHand()));
        }
    }

    // 只看出生点和世界边界这层几何规则，不花探测预算；假玩家、别的实体由 mayMove 拦。
    // 两处都在保护范围内时只放行不靠近出生点的一步：能挪出来、推不进中心；只看目的地的话，这种聚集体一步都挪不动。
    public static boolean canMoveTo(Level level, LivingEntity user, Vec3 from, Vec3 destination) {
        if (!(user instanceof Player player)) {
            return true;
        }
        BlockPos to = BlockPos.containing(destination);
        if (!level.getWorldBorder().isWithinBounds(to)) {
            return false;
        }
        if (level.mayInteract(player, to)) {
            return true;
        }
        BlockPos start = BlockPos.containing(from);
        if (level.mayInteract(player, start) || !level.getWorldBorder().isWithinBounds(start)) {
            return false;
        }
        return notCloserToSpawn(level.getSharedSpawnPos(), from, destination);
    }

    // 聚集体每 10 刻才跨一格，canEdit 按玩家、格子缓存 200 刻，正常拉拽几乎都命中缓存。
    // canEdit 里的 mayInteract 也管出生点和世界边界，所以对真玩家比 canMoveTo 更严，保护范围里的聚集体交给管理员。
    public static boolean mayMove(Level level, LivingEntity user, Vec3 from, Vec3 destination) {
        if (!ECProtection.isRealPlayer(user)) {
            return false;
        }
        Player player = (Player) user;
        BlockPos start = BlockPos.containing(from);
        BlockPos to = BlockPos.containing(destination);
        return ECProtection.canEdit(player, level, start) && (to.equals(start) || ECProtection.canEdit(player, level, to));
    }

    // 按出生点保护的量法：x、z 两轴离出生点方块中心的距离取大的，不看高度（同 DedicatedServer.isUnderSpawnProtection）
    public static boolean notCloserToSpawn(BlockPos spawn, Vec3 from, Vec3 destination) {
        Vec3 center = Vec3.atBottomCenterOf(spawn);
        return spawnDistance(destination, center) >= spawnDistance(from, center);
    }

    private static double spawnDistance(Vec3 pos, Vec3 spawnCenter) {
        return Math.max(Math.abs(pos.x - spawnCenter.x), Math.abs(pos.z - spawnCenter.z));
    }

    @Nullable
    public static MRUPresenceEntity findTarget(Level level, LivingEntity user) {
        Vec3 origin = user.position();
        Vec3 look = user.getLookAngle();
        // 各段盒子是同一个盒子沿直线平移，所有段的外包盒就是首尾两段的外包盒
        AABB sweep = segment(origin, look, 0).minmax(segment(origin, look, SEGMENTS - 1));
        List<MRUPresenceEntity> all = level.getEntitiesOfClass(MRUPresenceEntity.class, sweep);
        if (all.isEmpty()) {
            return null;
        }
        List<MRUPresenceEntity> hits = new ArrayList<>();
        for (int i = 0; i < SEGMENTS; ++i) {
            AABB box = segment(origin, look, i);
            for (MRUPresenceEntity presence : all) {
                if (presence.getBoundingBox().intersects(box)) {
                    hits.add(presence);
                }
            }
            if (!hits.isEmpty()) {
                return hits.get(level.random.nextInt(hits.size()));
            }
        }
        return null;
    }

    // 原作 lookVec + lookVec × i
    private static AABB segment(Vec3 origin, Vec3 look, int index) {
        Vec3 center = origin.add(look.scale(index + 1));
        return new AABB(center.x - 1D, center.y - 2D, center.z - 1D, center.x + 1D, center.y + 2D, center.z + 1D);
    }

    // 原作只在换物品或 active 变化时触发
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.essentialcraft5.mru_mover.usage").withStyle(ChatFormatting.GRAY));
    }
}
