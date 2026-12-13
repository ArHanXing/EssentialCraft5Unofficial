package com.flameforge.essentialcraft5.item.bauble;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.blockentity.MatrixAbsorberBlockEntity;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.mru.MRUItemStorage;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 原作的 MRU 存储不算储存物品，法杖、工具扣 MRU 不从它扣；原作每 tick 1 UBMRU → 10 MRU 会压过所有产能器，改成直接读矩阵换能器的配置。
// 每 INTERVAL tick 才结算一次：每改一次 NBT，Curios 都会给周围玩家同步这一格、发 CurioChangeEvent。
public class PortableMatrixDestructorItem extends SpecialBaubleItem {

    public static final int MAX_MRU = 5000;
    public static final int INTERVAL = 20;

    public PortableMatrixDestructorItem(Properties properties) {
        super(properties, CuriosCompat.NECKLACE, Settings.of().tick(PortableMatrixDestructorItem::wornTick).detail());
    }

    @Override
    public @Nullable ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new MRUItemStorage(stack, MAX_MRU, true);
    }

    private static void wornTick(Player player, ItemStack stack) {
        if (player.tickCount % INTERVAL == 0) {
            convert(player, stack, INTERVAL);
        }
    }

    public static int convert(Player player, ItemStack stack, int conversions) {
        IPlayerData data = PlayerDataEvents.get(player);
        IMRUHandlerItem storage = stack.getCapability(ECCapabilities.MRU_ITEM).orElse(null);
        if (data == null || storage == null || conversions <= 0) {
            return 0;
        }
        int usage = MatrixAbsorberBlockEntity.Config.ubmruUsage == null ? 10 : ECConfig.get(MatrixAbsorberBlockEntity.Config.ubmruUsage);
        int generated = MatrixAbsorberBlockEntity.Config.mruGenerated == null ? 1 : ECConfig.get(MatrixAbsorberBlockEntity.Config.mruGenerated);
        if (generated <= 0) {
            return 0;
        }
        int space = storage.getMaxMRU() - storage.getMRU();
        // 最后一次可以超出一点，addMRU 会夹到上限，同矩阵换能器
        int bySpace = space <= 0 ? 0 : (space + generated - 1) / generated;
        int byUBMRU = usage <= 0 ? conversions : data.getUBMRU() / usage;
        int times = Math.min(conversions, Math.min(bySpace, byUBMRU));
        if (times <= 0) {
            return 0;
        }
        data.setUBMRU((int) Math.max(0L, data.getUBMRU() - (long) times * usage));
        storage.addMRU((int) Math.min(Integer.MAX_VALUE, (long) times * generated), true);
        return times;
    }

    @Override
    protected void appendExtraLines(ItemStack stack, List<Component> tooltip) {
        stack.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler ->
                tooltip.add(Component.translatable("tooltip.essentialcraft5.mru", handler.getMRU(), handler.getMaxMRU()).withStyle(ChatFormatting.GRAY)));
    }
}
