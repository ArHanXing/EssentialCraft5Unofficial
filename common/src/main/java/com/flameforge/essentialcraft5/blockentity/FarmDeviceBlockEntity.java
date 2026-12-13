package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.IntSupplier;

// 原作有信号期间任何邻居更新都扫一遍 25³，每次 new 一个 FakePlayer，不看领地、不看是谁的动物；这里只在红石上升沿做。
// 截断之前先去掉这次注定做不成的，否则离机器近的一堆无关实体会把真正要处理的挤出表外。
// 最后才用主人的身份探测要动的格子；UNKNOWN 留到下一刻续做，续做只处理候选表、不再查实体。
// 候选表、做成次数、测试用的半径覆盖都不存盘：区块卸载就当这次脉冲做完了，同 PulseGate 的续做。
public abstract class FarmDeviceBlockEntity extends MRUBlockEntity implements RedstonePulseReceiver {

    // 原作 grow(12, 12, 12)，写死的常量，不做配置
    public static final int RANGE = 12;
    // 免得一地掉落物攒出几千个候选
    public static final int CANDIDATE_FACTOR = 4;

    private final PulseGate gate;
    // 做完后保留到下一次脉冲，给 GameTest 断言用
    private int done;
    private int rangeOverride = -1;

    protected FarmDeviceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, IntSupplier interval) {
        super(type, pos, state, () -> 0, 0);
        this.gate = new PulseGate(interval);
    }

    protected abstract int maxPerPulse();

    protected abstract void collect(ServerLevel level);

    protected abstract boolean process(ServerLevel level);

    protected abstract void clearCandidates();

    @Override
    public PulseGate pulseGate() {
        return gate;
    }

    @Override
    public final boolean onRedstonePulse(ServerLevel level, BlockState state) {
        clearCandidates();
        done = 0;
        if (!mayWork()) {
            return false;
        }
        collect(level);
        return work(level);
    }

    @Override
    public final boolean continuePulse(ServerLevel level, BlockState state) {
        if (!mayWork()) {
            clearCandidates();
            return false;
        }
        return work(level);
    }

    private boolean work(ServerLevel level) {
        boolean unresolved = process(level);
        if (!unresolved || full()) {
            clearCandidates();
            return false;
        }
        return true;
    }

    // 没有主人（/setblock、别的模组放的）的在多人服不干
    protected boolean mayWork() {
        return switch (ECProtection.ownerState(this)) {
            case ONLINE -> true;
            case OFFLINE -> !ECProtection.Config.requireOwnerOnline();
            case NONE -> false;
        };
    }

    public int doneThisPulse() {
        return done;
    }

    protected void markDone() {
        done++;
    }

    protected boolean full() {
        return done >= maxPerPulse();
    }

    protected int candidateLimit() {
        return Math.max(1, maxPerPulse()) * CANDIDATE_FACTOR;
    }

    protected ECProtection.Verdict check(BlockPos cell) {
        return ECProtection.checkAsOwner(this, cell);
    }

    @Nullable
    protected UUID machineOwner() {
        return ECProtection.actingOwner(this);
    }

    public int range() {
        return rangeOverride >= 0 ? rangeOverride : RANGE;
    }

    // 按实例覆盖、不动全局状态：测试区之间只隔 5 格，25³ 会碰到隔壁测试的动物和掉落物
    public void setRangeForTest(int radius) {
        rangeOverride = radius;
    }

    protected AABB scanArea(double extra) {
        return new AABB(worldPosition).inflate(range() + extra);
    }

    protected <T extends Entity> List<T> nearestFirst(List<T> entities) {
        Vec3 center = Vec3.atCenterOf(worldPosition);
        entities.sort(Comparator.comparingDouble(e -> e.distanceToSqr(center)));
        int limit = candidateLimit();
        if (entities.size() > limit) {
            entities.subList(limit, entities.size()).clear();
        }
        return entities;
    }

    @Override
    protected boolean hasBoundGemSlot() {
        return false;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        gate.save(tag, "pulse");
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        gate.load(tag, "pulse");
    }
}
