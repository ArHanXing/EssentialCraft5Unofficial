package com.flameforge.essentialcraft5.item.creative;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECCreative;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import java.util.List;

// 补之前先记下原来的 UBMRU：护符一离身就退回到不超过这个数，被人击杀时对方最多拿走这个数，补出来的那份不会流到别人手里。
// 身上已有的腐化效果不动，要清用 /ec5 player … corruption 或灵魂五芒星。
public class CreativeWardItem extends Item implements ICurioItem {

    public static final int WARD_UBMRU = 1_000_000_000;
    public static final int TOP_UP_INTERVAL = 20;

    public static final String USAGE_KEY = "tooltip.essentialcraft5.creative.creative_ward";

    // 存在 PERSISTED_NBT_TAG 下：死亡重生、从末地回主世界都会新建玩家对象，Forge 只复制这个子标签，顶层的键会丢；
    // UBMRU 本身随玩家数据整份复制，记录丢了就退不回去了。
    public static final String BASE_KEY = "essentialcraft5:ward_ubmru_base";

    public CreativeWardItem(Properties properties) {
        super(properties);
    }

    public static boolean protects(@Nullable Player player) {
        if (player == null || player instanceof FakePlayer || !ECCreative.CREATIVE_WARD.isPresent()) {
            return false;
        }
        Item ward = ECCreative.CREATIVE_WARD.get();
        if (CuriosCompat.isDisabled(ward)) {
            return false;
        }
        // 背包、盔甲、副手逐格看：Inventory.hasAnyMatching 被 Curios 接到饰品栏上，还不受饰品封禁场的压制，
        // 戴在饰品栏里的只认 CuriosCompat（被压制时它当不存在）
        return CuriosCompat.has(player, ward) || inVanillaInventory(player, ward);
    }

    private static boolean inVanillaInventory(Player player, Item ward) {
        for (List<ItemStack> compartment : List.of(player.getInventory().items, player.getInventory().armor, player.getInventory().offhand)) {
            for (ItemStack stack : compartment) {
                if (stack.is(ward)) {
                    return true;
                }
            }
        }
        return false;
    }

    // 不管这次补没补都先记下：原来就有 10 亿以上的人摘下护符时也照原样退回
    public static boolean topUp(Player player) {
        if (!protects(player)) {
            return false;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            return false;
        }
        rememberBase(player, data.getUBMRU());
        if (data.getUBMRU() >= WARD_UBMRU) {
            return false;
        }
        data.setUBMRU(WARD_UBMRU);
        return true;
    }

    public static void settle(Player player) {
        if (protects(player)) {
            topUp(player);
            return;
        }
        int base = recordedBase(player);
        if (base < 0) {
            return;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        if (data != null) {
            data.setUBMRU(Math.min(data.getUBMRU(), base));
            clearBase(player);
        }
    }

    public static int recordedBase(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        return persisted.contains(BASE_KEY, Tag.TAG_INT) ? Math.max(0, persisted.getInt(BASE_KEY)) : -1;
    }

    public static void clearBase(Player player) {
        CompoundTag data = player.getPersistentData();
        if (data.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) {
            data.getCompound(Player.PERSISTED_NBT_TAG).remove(BASE_KEY);
        }
    }

    private static void rememberBase(Player player, int ubmru) {
        CompoundTag data = player.getPersistentData();
        // getCompound 在没有这个子标签时返回一个新的空标签，没挂在 data 上，改完要 put 回去
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(BASE_KEY, Tag.TAG_INT)) {
            persisted.putInt(BASE_KEY, Math.max(0, ubmru));
            data.put(Player.PERSISTED_NBT_TAG, persisted);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(USAGE_KEY).withStyle(ChatFormatting.GRAY));
        if (CuriosCompat.isDisabled(stack)) {
            tooltip.add(CuriosCompat.disabledTooltip());
        }
        tooltip.add(CreativeOnly.tooltipLine());
    }

    // 多戴没有额外效果，省得占槽
    @Override
    public boolean canEquip(SlotContext slotContext, ItemStack stack) {
        return CuriosCompat.onlyOneEquipped(slotContext, stack);
    }

    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class CreativeWardEvents {

        private CreativeWardEvents() {
        }

        @SubscribeEvent
        public static void onCreativeWardPlayerTick(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || event.side != LogicalSide.SERVER
                    || event.player.tickCount % TOP_UP_INTERVAL != 0) {
                return;
            }
            settle(event.player);
        }
    }
}
