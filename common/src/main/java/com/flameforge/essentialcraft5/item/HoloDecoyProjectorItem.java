package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.blockentity.PlayerPentacleBlockEntity;
import com.flameforge.essentialcraft5.entity.HoloDecoyEntity;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.mru.MRUItemStorage;
import com.flameforge.essentialcraft5.registry.ECHoloDecoy;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 只认真玩家：假玩家配无尽 MRU 晶体就成了一台不用人的引怪机；诱饵生成了才扣，被取消、被移除时不扣、不进冷却。
// 原版物品冷却不存盘，到期刻另记进 PlayerPersisted，登录、从末地回来时补回物品冷却；死亡清零，同 θ 腰带。
// 不探测领地：投出来的只是几秒就消失的实体，不改方块、不碰别的玩家。
public class HoloDecoyProjectorItem extends MRUStaffItem {

    /** 自带的 MRU（同轨道打击遥控器、二分枪） */
    public static final int CAPACITY = 20000;
    public static final String MSG_NO_SPOT = "message.essentialcraft5.holo_decoy.no_spot";
    public static final String MSG_FAILED = "message.essentialcraft5.holo_decoy.failed";
    public static final String READY_KEY = "essentialcraft5:holo_decoy_ready";

    public HoloDecoyProjectorItem(Properties properties) {
        super(properties);
    }

    @Override
    public @Nullable ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new MRUItemStorage(stack, CAPACITY);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (coolingDown(player)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide && !ECProtection.isRealPlayer(player)) {
            return InteractionResultHolder.fail(stack);
        }
        ECHoloDecoy.Config.Values config = ECHoloDecoy.Config.values();
        Vec3 spot = HoloDecoyEntity.findSpot(level, player, config.maxRange());
        if (spot == null) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable(MSG_NO_SPOT, config.maxRange()).withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (!MRUDrain.canAfford(player, stack, config.mruPerUse())) {
            if (!level.isClientSide) {
                tellNoMRU(player, config.mruPerUse());
            }
            return InteractionResultHolder.fail(stack);
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.success(stack);
        }
        return project(serverLevel, player, stack, spot, config) ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
    }

    // 同一刻里没有别的东西动 MRU，一定扣得到；万一扣不到就撤掉刚生成的诱饵，主人原来的不受影响
    private boolean project(ServerLevel level, Player player, ItemStack stack, Vec3 spot, ECHoloDecoy.Config.Values config) {
        HoloDecoyEntity decoy = HoloDecoyEntity.spawn(level, player, spot, config);
        if (decoy == null) {
            player.displayClientMessage(Component.translatable(MSG_FAILED).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!MRUDrain.playerUseMRU(player, stack, config.mruPerUse())) {
            decoy.discard();
            return false;
        }
        decoy.activate();
        if (config.cooldownTicks() > 0) {
            player.getCooldowns().addCooldown(this, config.cooldownTicks());
            setReadyAt(player, level.getGameTime() + config.cooldownTicks());
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        if (player instanceof ServerPlayer serverPlayer) {
            PlayerPentacleBlockEntity.award(serverPlayer, ECHoloDecoy.ADVANCEMENT_DECOY, ECHoloDecoy.ADVANCEMENT_DECOY_CRITERION);
        }
        return true;
    }

    // 客户端只看得到物品冷却
    public static boolean coolingDown(Player player) {
        return player.getCooldowns().isOnCooldown(ECHoloDecoy.HOLO_DECOY_PROJECTOR.get()) || remainingTicks(player) > 0L;
    }

    public static long remainingTicks(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(READY_KEY)) {
            return 0L;
        }
        return Math.max(0L, persisted.getLong(READY_KEY) - player.level().getGameTime());
    }

    public static void setReadyAt(Player player, long gameTime) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putLong(READY_KEY, gameTime);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    public static void clearReady(Player player) {
        CompoundTag root = player.getPersistentData();
        if (root.contains(Player.PERSISTED_NBT_TAG)) {
            root.getCompound(Player.PERSISTED_NBT_TAG).remove(READY_KEY);
        }
    }

    // 客户端靠物品冷却画遮罩
    public static void restoreCooldown(Player player) {
        if (player.level().isClientSide || !player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(READY_KEY)) {
            return;
        }
        long remaining = remainingTicks(player);
        if (remaining > 0L) {
            player.getCooldowns().addCooldown(ECHoloDecoy.HOLO_DECOY_PROJECTOR.get(), (int) Math.min(Integer.MAX_VALUE, remaining));
        } else {
            clearReady(player);
        }
    }

    @Override
    protected void addUsage(ItemStack stack, List<Component> tooltip) {
        ECHoloDecoy.Config.Values config = ECHoloDecoy.Config.values();
        tooltip.add(usage("tooltip.essentialcraft5.holo_decoy_projector.use", config.maxRange(), config.mruPerUse()));
        tooltip.add(usage("tooltip.essentialcraft5.holo_decoy_projector.lure", config.radius(), seconds(config.lifetimeTicks())));
        tooltip.add(usage("tooltip.essentialcraft5.holo_decoy_projector.only_hostile"));
        if (config.cooldownTicks() > 0) {
            tooltip.add(usage("tooltip.essentialcraft5.holo_decoy_projector.cooldown", seconds(config.cooldownTicks())));
        }
    }

    static String seconds(int ticks) {
        double value = ticks / 20D;
        if (value == Math.rint(value)) {
            return Long.toString((long) value);
        }
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }
}
