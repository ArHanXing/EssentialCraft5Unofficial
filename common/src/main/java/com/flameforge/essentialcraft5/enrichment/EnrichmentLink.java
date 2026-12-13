package com.flameforge.essentialcraft5.enrichment;

import com.flameforge.essentialcraft5.blockentity.EnrichmentControllerBlockEntity;
import com.flameforge.essentialcraft5.util.ECLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

// 原作部件直接存控制器 Tile 的引用且从不清除：控制器拆了输出器还能从死对象里抽 MRU，两座仓共用一面墙时后扫描的抢走部件。
// 这里只存坐标，controller() 只在控制器已成形、部件表里有我时才返回，坐标过时也无害；一个部件同时只属于一座仓
public final class EnrichmentLink {

    public static final String NBT_KEY = "enrichment_controller";

    private final BlockEntity owner;
    @Nullable
    private BlockPos controllerPos;
    @Nullable
    private EnrichmentControllerBlockEntity cached;

    public EnrichmentLink(BlockEntity owner) {
        this.owner = owner;
    }

    @Nullable
    public BlockPos controllerPos() {
        return controllerPos;
    }

    public void bind(BlockPos controller) {
        if (!controller.equals(controllerPos)) {
            controllerPos = controller.immutable();
            cached = null;
            markSaved();
        }
    }

    // 部件可能已经被别的控制器认领了，只解除指向 controller 的连接
    public void unbind(BlockPos controller) {
        if (controller.equals(controllerPos)) {
            controllerPos = null;
            cached = null;
            markSaved();
        }
    }

    // 只在服务端有意义，客户端恒为 null
    @Nullable
    public EnrichmentControllerBlockEntity controller() {
        EnrichmentControllerBlockEntity c = resolve();
        return c != null && c.isFormed() && c.hasPart(owner.getBlockPos()) ? c : null;
    }

    public boolean isLinked() {
        return controller() != null;
    }

    public boolean ownedByOther(BlockPos me) {
        return controllerPos != null && !controllerPos.equals(me) && controller() != null;
    }

    public void onPartRemoved() {
        EnrichmentControllerBlockEntity c = resolve();
        if (c != null) {
            c.onPartRemoved(owner.getBlockPos(), owner instanceof EnrichmentPart part && part.countsAsHoldingChamber());
        }
        controllerPos = null;
        cached = null;
    }

    @Nullable
    private EnrichmentControllerBlockEntity resolve() {
        Level level = owner.getLevel();
        if (level == null || level.isClientSide || controllerPos == null) {
            return null;
        }
        EnrichmentControllerBlockEntity c = cached;
        if (c == null || c.isRemoved() || c.getLevel() != level) {
            c = ECLevels.loadedBlockEntity(level, controllerPos) instanceof EnrichmentControllerBlockEntity found ? found : null;
            cached = c;
        }
        return c;
    }

    private void markSaved() {
        Level level = owner.getLevel();
        if (level != null && !level.isClientSide) {
            level.blockEntityChanged(owner.getBlockPos());
        }
    }

    public void save(CompoundTag tag) {
        if (controllerPos != null) {
            tag.putLong(NBT_KEY, controllerPos.asLong());
        }
    }

    public void load(CompoundTag tag) {
        controllerPos = tag.contains(NBT_KEY, Tag.TAG_LONG) ? BlockPos.of(tag.getLong(NBT_KEY)) : null;
        cached = null;
    }
}
