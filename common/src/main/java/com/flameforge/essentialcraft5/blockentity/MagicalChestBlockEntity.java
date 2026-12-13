package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.block.MagicalChestBlock;
import com.flameforge.essentialcraft5.menu.MagicalChestMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

// 物品栏只走菜单同步；开合用原版 ContainerOpenersCounter、只在人数变了时发方块事件（原作 % 20 * 4 优先级写错，每 20 tick 给附近所有人发一次）。
// 原作客户端发 ID 7 包要整份 NBT、服务端不校验坐标，能远程看任何魔力箱，不移植
public class MagicalChestBlockEntity extends BlockEntity implements MenuProvider, LidBlockEntity, Clearable {

    public static final int EVENT_OPEN_COUNT = 1;
    private static final String INVENTORY_KEY = "inventory";
    private static final String OPEN_KEY = "open";

    private final ItemStackHandler inventory;
    private LazyOptional<IItemHandler> inventoryCap;
    private final ChestLidController lid = new ChestLidController();

    private final ContainerOpenersCounter openers = new ContainerOpenersCounter() {
        @Override
        protected void onOpen(Level level, BlockPos pos, BlockState state) {
            playSound(level, pos, SoundEvents.CHEST_OPEN);
        }

        @Override
        protected void onClose(Level level, BlockPos pos, BlockState state) {
            playSound(level, pos, SoundEvents.CHEST_CLOSE);
        }

        @Override
        protected void openerCountChanged(Level level, BlockPos pos, BlockState state, int oldCount, int newCount) {
            // 原版每次复核都发（人数没变也发），这里只在变了时发
            if (oldCount != newCount) {
                level.blockEvent(pos, state.getBlock(), EVENT_OPEN_COUNT, newCount);
            }
        }

        @Override
        protected boolean isOwnContainer(Player player) {
            return player.containerMenu instanceof MagicalChestMenu menu && menu.chest() == MagicalChestBlockEntity.this;
        }
    };

    public MagicalChestBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        int slots = state.getBlock() instanceof MagicalChestBlock chest ? chest.layout().slots() : MagicalChestBlock.Layout.MAGICAL.slots();
        this.inventory = new ItemStackHandler(slots) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };
        this.inventoryCap = LazyOptional.of(() -> inventory);
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public MagicalChestBlock.Layout layout() {
        return getBlockState().getBlock() instanceof MagicalChestBlock chest ? chest.layout() : MagicalChestBlock.Layout.MAGICAL;
    }

    public void startOpen(Player player) {
        if (!remove && level != null && !player.isSpectator()) {
            openers.incrementOpeners(player, level, worldPosition, getBlockState());
        }
    }

    public void stopOpen(Player player) {
        if (!remove && level != null && !player.isSpectator()) {
            openers.decrementOpeners(player, level, worldPosition, getBlockState());
        }
    }

    public void recheckOpen() {
        if (!remove && level != null) {
            openers.recheckOpeners(level, worldPosition, getBlockState());
        }
    }

    public int getOpenerCount() {
        return openers.getOpenerCount();
    }

    private static void playSound(Level level, BlockPos pos, SoundEvent sound) {
        // 同原作：音量 0.5、音高 0.9~1.0，和原版箱子一样
        level.playSound(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, sound, SoundSource.BLOCKS,
                0.5F, level.random.nextFloat() * 0.1F + 0.9F);
    }

    @Override
    public boolean triggerEvent(int id, int param) {
        if (id == EVENT_OPEN_COUNT) {
            lid.shouldBeOpen(param > 0);
            return true;
        }
        return super.triggerEvent(id, param);
    }

    public static void lidAnimateTick(Level level, BlockPos pos, BlockState state, MagicalChestBlockEntity chest) {
        chest.lid.tickLid();
    }

    @Override
    public float getOpenNess(float partialTick) {
        return lid.getOpenness(partialTick);
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        if (!(getBlockState().getBlock() instanceof MagicalChestBlock block)) {
            return null;
        }
        return new MagicalChestMenu(block.menuType(), containerId, playerInventory, block.layout(), inventory, this);
    }

    // 交出槽里那一堆本身，不掉副本：还开着界面的人能从旧方块实体里再拿一份
    public void dropContents() {
        if (level == null) {
            return;
        }
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
            }
        }
    }

    // 清空后接下来的 onRemove 就没东西可撒；只标记存盘、不发包，方块马上要被换掉
    @Override
    public void clearContent() {
        for (int i = 0; i < inventory.getSlots(); i++) {
            if (!inventory.getStackInSlot(i).isEmpty()) {
                inventory.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(INVENTORY_KEY, inventory.serializeNBT());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains(INVENTORY_KEY, Tag.TAG_COMPOUND)) {
            // 以代码的格数为准：ItemStackHandler.deserializeNBT 会按存档里的 Size 重建列表，存档被改过时菜单的格子会对不上
            CompoundTag saved = tag.getCompound(INVENTORY_KEY).copy();
            saved.putInt("Size", inventory.getSlots());
            inventory.deserializeNBT(saved);
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        if (openers.getOpenerCount() > 0) {
            tag.putBoolean(OPEN_KEY, true);
        }
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        lid.shouldBeOpen(tag.getBoolean(OPEN_KEY));
    }

    /** 盖子打开时会伸出方块上沿（约 1.45 格高），渲染范围照原版箱子放宽 */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition.offset(-1, 0, -1), worldPosition.offset(2, 2, 2));
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER && !remove) {
            return inventoryCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        inventoryCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        inventoryCap = LazyOptional.of(() -> inventory);
    }
}
