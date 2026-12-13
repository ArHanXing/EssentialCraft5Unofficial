package com.flameforge.essentialcraft5.item.creative;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.mru.MRUBalance;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class InfiniteMRUCrystalItem extends Item {

    public static final String MRU_KEY = "tooltip.essentialcraft5.creative.infinite_mru_crystal.mru";
    public static final String USAGE_KEY = "tooltip.essentialcraft5.creative.infinite_mru_crystal";

    // 和贴图的彩虹同一个节奏：32 帧 × 2 刻 = 3.2 秒
    private static final long BAR_CYCLE_MS = 3200L;

    public InfiniteMRUCrystalItem(Properties properties) {
        super(properties);
    }

    @Override
    public @Nullable ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new InfiniteMRUItemStorage();
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(MRU_KEY).withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable(USAGE_KEY).withStyle(ChatFormatting.GRAY));
        if (CuriosCompat.isDisabled(stack)) {
            tooltip.add(CuriosCompat.disabledTooltip());
        }
        tooltip.add(CreativeOnly.tooltipLine());
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return 13;
    }

    @Override
    public int getBarColor(ItemStack stack) {
        float hue = (Util.getMillis() % BAR_CYCLE_MS) / (float) BAR_CYCLE_MS;
        return Mth.hsvToRgb(hue, 0.55F, 1F);
    }

    public static final class InfiniteMRUItemStorage implements IMRUHandlerItem, ICapabilityProvider {
        private final LazyOptional<IMRUHandlerItem> holder = LazyOptional.of(() -> this);

        @Override
        public int getMaxMRU() {
            return Integer.MAX_VALUE;
        }

        @Override
        public int getMRU() {
            return Integer.MAX_VALUE;
        }

        @Override
        public void setMRU(int amount) {
        }

        @Override
        public int addMRU(int amount, boolean doAdd) {
            return amount;
        }

        @Override
        public int extractMRU(int amount, boolean doExtract) {
            return Math.max(0, amount);
        }

        @Override
        public float getBalance() {
            return MRUBalance.PURE;
        }

        @Override
        public void setBalance(float balance) {
        }

        @Override
        public boolean isStorage() {
            return true;
        }

        @Override
        public void setStorage(boolean storage) {
        }

        @Override
        public boolean isInfinite() {
            return true;
        }

        @Override
        public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
            return ECCapabilities.MRU_ITEM.orEmpty(cap, holder);
        }
    }
}
