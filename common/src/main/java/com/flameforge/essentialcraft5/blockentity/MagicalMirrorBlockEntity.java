package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.LegacyPos;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.util.ECLevels;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 不吞物品：开始和结束都模拟取 1 件、整个目标放不放得下，真放时没放下的先回源容器，再掉在镜子上方，绝不销毁。
// 链接只在控制棒那一下查权限（镜子、源容器、目标三格），之后不再查，也不要主人在线；镜子不改方块、不碰实体。
// 链接记下镜子当时的位置，挪了地方就断开，免得挪到别人箱子上方接着抽；运行时再按 max_distance 核距离。
// 目标方块实体没了就清掉链接，目标区块没加载就等、不加载区块；空闲时按游标分批扫，传送中不发包。
public class MagicalMirrorBlockEntity extends MRUBlockEntity {

    public static final int MAX_SYNC_SAMPLE_BYTES = 1024;

    public static final String TARGET_KEY = "target";
    public static final String LINK_ORIGIN_KEY = "link_origin";
    public static final String TRANSFERRING_KEY = "transferring";
    public static final String SOURCE_SLOT_KEY = "source_slot";
    public static final String SAMPLE_KEY = "sample";
    public static final String START_KEY = "start_tick";
    public static final String DURATION_KEY = "duration";
    public static final String CURSOR_KEY = "scan_cursor";

    public static final class Config {
        public static ModConfigSpec.IntValue maxDistance;
        public static ModConfigSpec.IntValue transferTicks;
        public static ModConfigSpec.IntValue idleCheckTicks;
        public static ModConfigSpec.IntValue scanSlots;
        public static ModConfigSpec.IntValue insertChecks;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("magical_mirror");
            maxDistance = builder.comment("How far (straight-line blocks) the linked container may be from the mirror.",
                            "链接的目标容器离魔力镜最远多少格（直线距离）")
                    .defineInRange("max_distance", 8, 1, 16);
            transferTicks = builder.comment("Ticks one item takes to travel from the mirror to the target.",
                            "送一件东西要多少刻")
                    .defineInRange("transfer_ticks", 60, 20, 1200);
            idleCheckTicks = builder.comment("While idle, ticks between two looks for something to send.",
                            "空闲时隔多少刻看一次有没有能送的东西")
                    .defineInRange("idle_check_ticks", 20, 5, 200);
            scanSlots = builder.comment("At most this many slots of the container below are looked at per look (a cursor continues next time).",
                            "每次最多看下面容器的几格（下次从停下的地方接着看）")
                    .defineInRange("scan_slots", 64, 1, 1024);
            insertChecks = builder.comment("At most this many different items are test-inserted into the target per look.",
                            "Each test goes over every slot of the target, so this keeps huge target inventories cheap.",
                            "每次最多拿几种不同的东西去试目标放不放得下（每试一次要把目标每一格看一遍，目标物品栏很大时靠它压住开销）")
                    .defineInRange("insert_checks", 8, 1, 64);
            builder.pop();
        }

        public static int maxDistance() {
            return maxDistance == null ? 8 : ECConfig.get(maxDistance);
        }

        public static int transferTicks() {
            return transferTicks == null ? 60 : ECConfig.get(transferTicks);
        }

        public static int idleCheckTicks() {
            return idleCheckTicks == null ? 20 : ECConfig.get(idleCheckTicks);
        }

        public static int scanSlots() {
            return scanSlots == null ? 64 : ECConfig.get(scanSlots);
        }

        public static int insertChecks() {
            return insertChecks == null ? 8 : ECConfig.get(insertChecks);
        }
    }

    public enum Status {
        UNLINKED,
        NO_SOURCE,
        TOO_FAR,
        TARGET_UNLOADED,
        TARGET_NOT_CONTAINER,
        SOURCE_EMPTY,
        TARGET_FULL,
        LINKED
    }

    @Nullable
    private BlockPos target;
    @Nullable
    private BlockPos linkOrigin;
    private boolean transferring;
    private int sourceSlot;
    private ItemStack sample = ItemStack.EMPTY;
    private long startTick;
    private int duration;
    private int scanCursor;
    private long nextCheck;
    @Nullable
    private Status idleReason;
    private int emptyRun;
    private int syncRequests;

    public MagicalMirrorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, () -> 0, 0);
    }

    @Override
    protected boolean hasBoundGemSlot() {
        return false;
    }

    @Override
    protected boolean syncInventoryToClient() {
        return false;
    }

    @Override
    protected boolean syncBalanceToClient() {
        return false;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return null;
    }

    @Nullable
    public BlockPos getTarget() {
        return target;
    }

    public boolean isTransferring() {
        return transferring;
    }

    public ItemStack getSample() {
        return sample;
    }

    public long getStartTick() {
        return startTick;
    }

    public int getDuration() {
        return duration;
    }

    public int syncRequests() {
        return syncRequests;
    }

    public void link(BlockPos target) {
        this.target = target.immutable();
        this.linkOrigin = worldPosition.immutable();
        resetTransfer();
        nextCheck = 0L;
        scanCursor = 0;
        clearIdleReason();
        changed();
        requestSync();
    }

    public void unlink() {
        if (target == null && !transferring) {
            return;
        }
        target = null;
        linkOrigin = null;
        resetTransfer();
        clearIdleReason();
        changed();
        requestSync();
    }

    @Override
    protected void serverTick() {
        if (level == null) {
            return;
        }
        long now = level.getGameTime();
        if (transferring) {
            if (now < startTick) {
                // 游戏时间倒回去了（拷来的存档之类）：从现在重新计时
                startTick = now;
            }
            if (now - startTick < duration) {
                return;
            }
            finishTransfer();
            // 送完的同一刻接着找下一件：节奏和原作一样每 transfer_ticks 刻 1 件
            nextCheck = 0L;
        }
        if (now < nextCheck) {
            return;
        }
        nextCheck = now + Config.idleCheckTicks();
        tryStartTransfer();
    }

    public boolean tryStartTransfer() {
        if (!(level instanceof ServerLevel) || transferring) {
            return false;
        }
        IItemHandler destination = targetHandler();
        if (destination == null) {
            return false;
        }
        IItemHandler source = sourceHandler();
        if (source == null) {
            return false;
        }
        int size = source.getSlots();
        if (size <= 0) {
            idleReason = Status.SOURCE_EMPTY;
            return false;
        }
        int limit = Math.min(size, Config.scanSlots());
        int tries = Config.insertChecks();
        int start = Math.floorMod(scanCursor, size);
        List<ItemStack> refused = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            int slot = (start + i) % size;
            ItemStack one = source.extractItem(slot, 1, true);
            if (one.isEmpty() || contains(refused, one)) {
                continue;
            }
            if (tries <= 0) {
                // 这次试够了，下次从这一格接着看（不这样的话，前面几格堆着放不下的东西时，后面能送的永远轮不到）
                scanCursor = slot;
                // 试过的那几种目标都不收（剩下的下次接着试，送得出去就会开始）
                idleReason = Status.TARGET_FULL;
                emptyRun = 0;
                return false;
            }
            tries--;
            if (ItemHandlerHelper.insertItemStacked(destination, one, true).isEmpty()) {
                begin(slot, one);
                // 下次还从这一格看：同一格的东西一件件送完再往后（原作总是送第一个能送的格子）
                scanCursor = slot;
                return true;
            }
            refused.add(one);
        }
        scanCursor = (start + limit) % size;
        if (!refused.isEmpty()) {
            idleReason = Status.TARGET_FULL;
            emptyRun = 0;
        } else {
            emptyRun = Math.min(size, emptyRun + limit);
            if (emptyRun >= size) {
                idleReason = Status.SOURCE_EMPTY;
            }
        }
        return false;
    }

    // 到点再模拟一次，源格还是同一种东西、目标还放得下才真取真放
    public boolean finishTransfer() {
        if (!(level instanceof ServerLevel) || !transferring) {
            return false;
        }
        boolean moved = false;
        IItemHandler destination = targetHandler();
        IItemHandler source = sourceHandler();
        if (transferring && destination != null && source != null && sourceSlot >= 0 && sourceSlot < source.getSlots()) {
            ItemStack simulated = source.extractItem(sourceSlot, 1, true);
            if (!simulated.isEmpty() && ItemStack.isSameItemSameComponents(simulated, sample)
                    && ItemHandlerHelper.insertItemStacked(destination, simulated, true).isEmpty()) {
                ItemStack real = source.extractItem(sourceSlot, 1, false);
                if (!real.isEmpty()) {
                    ItemStack rest = ItemHandlerHelper.insertItemStacked(destination, real, false);
                    if (rest.isEmpty()) {
                        moved = true;
                    } else {
                        giveBack(source, rest);
                    }
                }
            }
        }
        resetTransfer();
        changed();
        requestSync();
        return moved;
    }

    // 绝不销毁：先回源容器原来那格，再回任意格，还不行掉在镜子上方
    private void giveBack(IItemHandler source, ItemStack rest) {
        if (sourceSlot >= 0 && sourceSlot < source.getSlots()) {
            rest = source.insertItem(sourceSlot, rest, false);
        }
        if (!rest.isEmpty()) {
            rest = ItemHandlerHelper.insertItemStacked(source, rest, false);
        }
        if (!rest.isEmpty() && level != null) {
            Containers.dropItemStack(level, worldPosition.getX() + 0.5D, worldPosition.getY() + 1.1D, worldPosition.getZ() + 0.5D, rest);
        }
    }

    private void begin(int slot, ItemStack one) {
        transferring = true;
        sourceSlot = slot;
        sample = one.copyWithCount(1);
        startTick = level == null ? 0L : level.getGameTime();
        duration = Config.transferTicks();
        clearIdleReason();
        changed();
        requestSync();
    }

    private void resetTransfer() {
        transferring = false;
        sourceSlot = 0;
        sample = ItemStack.EMPTY;
        startTick = 0L;
        duration = 0;
    }

    private void clearIdleReason() {
        idleReason = null;
        emptyRun = 0;
    }

    private static boolean contains(List<ItemStack> list, ItemStack stack) {
        for (ItemStack other : list) {
            if (ItemStack.isSameItemSameComponents(other, stack)) {
                return true;
            }
        }
        return false;
    }

    // 和镜子同一个区块，镜子在 tick 说明区块已加载
    @Nullable
    private IItemHandler sourceHandler() {
        if (level == null) {
            return null;
        }
        BlockPos below = worldPosition.below();
        if (level.isOutsideBuildHeight(below)) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(below);
        if (be == null || be.isRemoved()) {
            return null;
        }
        return ECCapabilities.items(be, Direction.UP).orElse(null);
    }

    @Nullable
    private IItemHandler targetHandler() {
        if (level == null || target == null) {
            return null;
        }
        if (!worldPosition.equals(linkOrigin)) {
            unlink();
            return null;
        }
        if (!withinRange(worldPosition, target)) {
            return null;
        }
        BlockEntity be = ECLevels.loadedBlockEntity(level, target);
        if (be == null || be.isRemoved()) {
            if (ECLevels.isFullyLoaded(level, target)) {
                unlink();
            }
            return null;
        }
        return ECCapabilities.items(be, Direction.UP).orElse(null);
    }

    // 原作按两个方块坐标算；控制棒链接时也用它
    public static boolean withinRange(BlockPos mirror, BlockPos target) {
        int max = Config.maxDistance();
        return mirror.distSqr(target) <= (double) max * max;
    }

    public Status status() {
        if (level == null || target == null || !worldPosition.equals(linkOrigin)) {
            return Status.UNLINKED;
        }
        if (sourceHandler() == null) {
            return Status.NO_SOURCE;
        }
        if (!withinRange(worldPosition, target)) {
            return Status.TOO_FAR;
        }
        BlockEntity be = ECLevels.loadedBlockEntity(level, target);
        if (be == null) {
            return ECLevels.isFullyLoaded(level, target) ? Status.UNLINKED : Status.TARGET_UNLOADED;
        }
        if (!ECCapabilities.items(be, Direction.UP).isPresent()) {
            return Status.TARGET_NOT_CONTAINER;
        }
        if (!transferring && idleReason != null) {
            return idleReason;
        }
        return Status.LINKED;
    }

    public Component statusMessage() {
        Status status = status();
        if (status == Status.UNLINKED) {
            return Component.translatable("message.essentialcraft5.magical_mirror.unlinked").withStyle(ChatFormatting.GOLD);
        }
        BlockPos pos = target;
        Object x = pos.getX();
        Object y = pos.getY();
        Object z = pos.getZ();
        return switch (status) {
            case NO_SOURCE -> Component.translatable("message.essentialcraft5.magical_mirror.no_source", x, y, z).withStyle(ChatFormatting.GOLD);
            case TOO_FAR -> Component.translatable("message.essentialcraft5.magical_mirror.too_far", x, y, z, Config.maxDistance())
                    .withStyle(ChatFormatting.RED);
            case TARGET_UNLOADED -> Component.translatable("message.essentialcraft5.magical_mirror.target_unloaded", x, y, z)
                    .withStyle(ChatFormatting.GOLD);
            case TARGET_NOT_CONTAINER -> Component.translatable("message.essentialcraft5.magical_mirror.target_not_container", x, y, z)
                    .withStyle(ChatFormatting.RED);
            case SOURCE_EMPTY -> Component.translatable("message.essentialcraft5.magical_mirror.source_empty", x, y, z)
                    .withStyle(ChatFormatting.GOLD);
            case TARGET_FULL -> Component.translatable("message.essentialcraft5.magical_mirror.target_full", x, y, z)
                    .withStyle(ChatFormatting.GOLD);
            default -> Component.translatable("message.essentialcraft5.magical_mirror.linked", x, y, z);
        };
    }

    private void changed() {
        if (level != null && !level.isClientSide) {
            level.blockEntityChanged(worldPosition);
        }
    }

    private void requestSync() {
        syncRequests++;
        markClientDirty();
    }

    // 原作每 5 刻一颗 ECUtils.spawnItemFX 物品粒子，EC5 没有这种粒子，用原版附魔符文代替
    @Override
    protected void clientTick() {
        if (level == null || !transferring || target == null || level.getGameTime() % 5 != 0) {
            return;
        }
        long elapsed = level.getGameTime() - startTick;
        Vec3 mirror = Vec3.atCenterOf(worldPosition);
        Vec3 from;
        Vec3 to;
        if (elapsed < Math.max(1, duration) / 3) {
            from = mirror.subtract(0D, 1D, 0D);
            to = mirror;
        } else {
            from = mirror;
            to = Vec3.atCenterOf(target);
        }
        RandomSource random = level.random;
        // 附魔符文粒子从「出生点 + 速度」飞回出生点下方 1.2 格：出生点抬高 1.2，终点正好落在 to
        double x = to.x + (random.nextDouble() - 0.5D) / 3D;
        double y = to.y + 1.2D + (random.nextDouble() - 0.5D) / 3D;
        double z = to.z + (random.nextDouble() - 0.5D) / 3D;
        level.addParticle(ParticleTypes.ENCHANT, x, y, z, from.x - x, from.y - y, from.z - z);
    }

    public AABB getRenderBoundingBox() {
        AABB box = new AABB(worldPosition).inflate(1D);
        if (target != null) {
            box = box.minmax(new AABB(target).inflate(1D));
        }
        return box;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (target != null) {
            tag.put(TARGET_KEY, NbtUtils.writeBlockPos(target));
        }
        if (linkOrigin != null) {
            tag.put(LINK_ORIGIN_KEY, NbtUtils.writeBlockPos(linkOrigin));
        }
        if (transferring) {
            tag.putBoolean(TRANSFERRING_KEY, true);
            tag.putInt(SOURCE_SLOT_KEY, sourceSlot);
            tag.put(SAMPLE_KEY, StackData.save(sample, registries));
            tag.putLong(START_KEY, startTick);
            tag.putInt(DURATION_KEY, duration);
        }
        tag.putInt(CURSOR_KEY, scanCursor);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        target = LegacyPos.read(tag, TARGET_KEY).orElse(null);
        linkOrigin = LegacyPos.read(tag, LINK_ORIGIN_KEY).orElse(null);
        transferring = tag.getBoolean(TRANSFERRING_KEY);
        if (transferring) {
            sourceSlot = Math.max(0, tag.getInt(SOURCE_SLOT_KEY));
            sample = StackData.load(tag.getCompound(SAMPLE_KEY), registries);
            startTick = tag.getLong(START_KEY);
            duration = Mth.clamp(tag.getInt(DURATION_KEY), 1, 1200);
            if (sample.isEmpty()) {
                resetTransfer();
            }
        } else {
            resetTransfer();
        }
        scanCursor = Math.max(0, tag.getInt(CURSOR_KEY));
    }

    // transferring 不管真假都写，保证标签永远不空：NeoForge 默认的 onDataPacket 见空标签就不调 load，
    // 客户端会一直留着旧目标
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (target != null) {
            tag.put(TARGET_KEY, NbtUtils.writeBlockPos(target));
        }
        tag.putBoolean(TRANSFERRING_KEY, transferring);
        if (transferring) {
            tag.putLong(START_KEY, startTick);
            tag.putInt(DURATION_KEY, duration);
            tag.put(SAMPLE_KEY, syncedSample(sample, registries));
        }
        return tag;
    }

    public static CompoundTag syncedSample(ItemStack stack, HolderLookup.Provider registries) {
        CompoundTag full = StackData.save(stack, registries);
        if (StackData.isPlain(stack) || full.sizeInBytes() <= MAX_SYNC_SAMPLE_BYTES) {
            return full;
        }
        return StackData.save(new ItemStack(stack.getItem(), stack.getCount()), registries);
    }
}
