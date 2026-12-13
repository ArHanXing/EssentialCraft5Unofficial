package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.network.S2CBoardFlyingPacket;
import com.flameforge.essentialcraft5.registry.ECComputer;
import com.flameforge.essentialcraft5.util.ECFlight;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

// 原作客户端单方面把飞行速度改成 0.2、摘下时不管别的来源一律关飞行；这里只撤本模组给的，创造、旁观和别的来源给的不碰。
// 速度默认 0.1：原作 0.2 按创造飞行估约 44 米每秒、疾飞约 87，比鞘翅加烟花还快，多人服生成新区块的压力太大。
public class ComputerBoardItem extends Item implements ICurioItem {

    public static final ResourceLocation FLIGHT_SOURCE = EssentialCraft5.id("computer_board");

    // 按玩家对象弱引用，只在服务端线程读写
    private static final Set<ServerPlayer> FLYING_SENT = Collections.newSetFromMap(new WeakHashMap<>());

    public ComputerBoardItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean canEquip(SlotContext slotContext, ItemStack stack) {
        return CuriosCompat.onlyOneEquipped(slotContext, stack);
    }

    @Override
    public void onEquip(SlotContext slotContext, ItemStack prevStack, ItemStack stack) {
        if (slotContext.entity() instanceof ServerPlayer player && !slotContext.cosmetic()) {
            CuriosCompat.invalidate(player);
            refresh(player);
        }
    }

    @Override
    public void onUnequip(SlotContext slotContext, ItemStack newStack, ItemStack stack) {
        if (slotContext.entity() instanceof ServerPlayer player) {
            // 这时槽里已经是新的东西了：让缓存作废再看身上还有没有别的板子
            CuriosCompat.invalidate(player);
            refresh(player);
        }
    }

    @Override
    public void curioTick(SlotContext slotContext, ItemStack stack) {
        if (slotContext.entity() instanceof ServerPlayer player && player.tickCount % ComputerArmorEvents.CHECK_INTERVAL == 0) {
            refresh(player);
        }
    }

    public static void refresh(ServerPlayer player) {
        if (CuriosCompat.has(player, ECComputer.COMPUTER_BOARD.get())) {
            ECFlight.grant(player, FLIGHT_SOURCE, flySpeed());
        } else {
            ECFlight.revoke(player, FLIGHT_SOURCE);
        }
    }

    // 兜底：别的模组绕过 Curios 拿走板子、禁用配置热改，都不会走 onUnequip
    public static void refreshIfGranted(ServerPlayer player) {
        if (ECFlight.isGranted(player, FLIGHT_SOURCE)) {
            refresh(player);
        }
    }

    // 创造模式戴着板子飞也算，要和客户端看本地玩家的判断一致
    public static boolean isFlyingOnBoard(ServerPlayer player) {
        return player.getAbilities().flying && !player.isSpectator() && ECFlight.isGranted(player, FLIGHT_SOURCE);
    }

    public static boolean syncFlying(ServerPlayer player) {
        boolean flying = isFlyingOnBoard(player);
        if (!flying && FLYING_SENT.isEmpty()) {
            return false;
        }
        if (flying == FLYING_SENT.contains(player)) {
            return false;
        }
        if (flying) {
            FLYING_SENT.add(player);
        } else {
            FLYING_SENT.remove(player);
        }
        S2CBoardFlyingPacket.sendToTrackers(player, flying);
        return true;
    }

    // 不管真假都发：tracker 的客户端可能还记着上次离开视野时的「在飞」
    public static void sendFlyingState(ServerPlayer tracker, ServerPlayer target) {
        S2CBoardFlyingPacket.sendTo(tracker, target, isFlyingOnBoard(target));
    }

    public static void clearFlyingState() {
        FLYING_SENT.clear();
    }

    public static float flySpeed() {
        return (float) ECComputer.Config.values().boardFlySpeed();
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.essentialcraft5.computer_board").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(CuriosCompat.onlyOneTooltip());
        if (CuriosCompat.isDisabled(stack)) {
            tooltip.add(CuriosCompat.disabledTooltip());
        }
    }
}
