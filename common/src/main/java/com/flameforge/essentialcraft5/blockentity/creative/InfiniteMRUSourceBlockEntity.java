package com.flameforge.essentialcraft5.blockentity.creative;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandler;
import com.flameforge.essentialcraft5.blockentity.MRUBlockEntity;
import com.flameforge.essentialcraft5.mru.MRUStorage;
import com.flameforge.essentialcraft5.registry.ECCreative;
import com.flameforge.essentialcraft5.registry.ECItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

// 存量和上限都是 Integer.MAX_VALUE，绑定宝石连上时机器每刻都能拉满，不受原作创造 MRU 源 100 万的量限。
// 产能器不补：0 号槽放燃料、植物，灌满 MRU 会让它停下不烧，测产量时反而碍事；富集仓接收器连着仓时补的是整座仓。
public class InfiniteMRUSourceBlockEntity extends MRUBlockEntity {

    /** 补给半径（三个轴各自），和绑定宝石默认距离 16 的一半 */
    public static final int RADIUS = 8;
    public static final int INTERVAL = 20;
    public static final int MAX_FILLED = 32;
    public static final int MAX_EXAMINED = 512;

    private final InfiniteMRUHandler infinite = new InfiniteMRUHandler(mru);
    private LazyOptional<IMRUHandler> infiniteCap = LazyOptional.of(() -> infinite);
    private final CreativeScan.Cursor cursor = new CreativeScan.Cursor();
    private int cooldown = INTERVAL;
    private int lastFilled;

    public InfiniteMRUSourceBlockEntity(BlockPos pos, BlockState state) {
        super(ECCreative.INFINITE_MRU_SOURCE_BE.get(), pos, state, () -> Integer.MAX_VALUE, 0);
    }

    @Override
    protected boolean hasBoundGemSlot() {
        return false;
    }

    @Override
    protected void serverTick() {
        // 自己的存储只用来存平衡值、给读 getMRUStorage() 的地方（界面、展示）看；值不变时 setMRU 什么都不做
        mru.setMRU(Integer.MAX_VALUE);
        if (--cooldown <= 0) {
            cooldown = INTERVAL;
            lastFilled = refillAround();
        }
    }

    @Override
    protected void clientTick() {
        if (level != null && innerRotation % 16 == 0) {
            level.addParticle(ParticleTypes.END_ROD,
                    worldPosition.getX() + 0.2D + level.random.nextDouble() * 0.6D, worldPosition.getY() + 1.05D,
                    worldPosition.getZ() + 0.2D + level.random.nextDouble() * 0.6D, 0D, 0.03D, 0D);
        }
    }

    public int refillAround() {
        if (level == null || level.isClientSide) {
            return 0;
        }
        ItemStack gem = new ItemStack(ECItems.BOUND_GEM.get());
        ItemStack notGem = new ItemStack(Items.STICK);
        var targets = CreativeScan.collect(level, worldPosition, RADIUS, MAX_EXAMINED,
                blockEntity -> isLinkedConsumer(blockEntity, gem, notGem) ? (MRUBlockEntity) blockEntity : null);
        return cursor.serve(targets, MAX_FILLED, machine -> machine.getMRUStorage().pullFrom(infinite) > 0);
    }

    private static boolean isLinkedConsumer(BlockEntity blockEntity, ItemStack gem, ItemStack notGem) {
        return blockEntity instanceof MRUBlockEntity machine
                && !(machine instanceof InfiniteMRUSourceBlockEntity)
                && !machine.isRemoved()
                && machine.getInventory().getSlots() > 0
                && machine.isItemValid(0, gem)
                && !machine.isItemValid(0, notGem);
    }

    public int getLastFilled() {
        return lastFilled;
    }

    public IMRUHandler infiniteHandler() {
        return infinite;
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ECCapabilities.MRU && !isRemoved()) {
            return infiniteCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        infiniteCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        infiniteCap = LazyOptional.of(() -> infinite);
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return null;
    }

    public static final class InfiniteMRUHandler implements IMRUHandler {
        private final MRUStorage balanceHolder;

        InfiniteMRUHandler(MRUStorage balanceHolder) {
            this.balanceHolder = balanceHolder;
        }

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
            // 满了，放不下的原样退回；amount ≤ 0 时同样原样返回（接口约定）
            return amount;
        }

        @Override
        public int extractMRU(int amount, boolean doExtract) {
            return Math.max(0, amount);
        }

        @Override
        public float getBalance() {
            return balanceHolder.getBalance();
        }

        @Override
        public void setBalance(float balance) {
            balanceHolder.setBalance(balance);
        }
    }
}
