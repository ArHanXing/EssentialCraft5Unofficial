package com.flameforge.essentialcraft5.espe;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IESPEHandler;
import com.flameforge.essentialcraft5.util.ECLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

// 对应原作 TileMithrilineFurnace.update 里遍历 possiblePowerSources 那段。只在服务端抽；源头区块没完全加载就跳过，不触发加载。
// 查 capability 时带源头朝向抽取方的那一面，按面规则才生效；原作一律传 null，谁都能从米斯莱熔炉里抽 ESPE。
// 自己写的源头方块实体要在 ESPEStorage.onChanged 里调 level.blockEntityChanged，
// 不然源头区块已加载但不 tick 时扣减不存盘，重进世界 ESPE 又回来了。
public final class ESPETransfer {

    private ESPETransfer() {
    }

    public static double pullFromAround(Level level, BlockPos self, IESPEHandler into, Vec3i... offsets) {
        return pullFromAround(level, self, into, Arrays.asList(offsets));
    }

    public static double pullFromAround(Level level, BlockPos self, IESPEHandler into, Iterable<? extends Vec3i> offsets) {
        if (level.isClientSide) {
            return 0D;
        }
        double total = 0D;
        for (Vec3i offset : offsets) {
            if (!hasSpace(into)) {
                break;
            }
            total += pull(level, self, into, self.offset(offset));
        }
        return total;
    }

    public static double pull(Level level, BlockPos self, IESPEHandler into, BlockPos source) {
        if (level.isClientSide || source.equals(self)) {
            return 0D;
        }
        double space = into.getMaxESPE() - into.getESPE();
        if (!(space > 0)) {
            return 0D;
        }
        IESPEHandler handler = loadedHandler(level, source, sideFacing(source, self));
        if (handler == null || handler == into) {
            return 0D;
        }
        double extracted = handler.extractESPE(space, true);
        if (!(extracted > 0)) {
            return 0D;
        }
        double leftover = into.addESPE(extracted, true);
        if (leftover > 0) {
            // 按 space 取的，正常不会放不下；into 不是 ESPEStorage（别的实现）时防一手，多的还回去，不凭空消失
            handler.addESPE(leftover, true);
            return extracted - leftover;
        }
        return extracted;
    }

    // side 为 null 表示不指定面（原作的调用方式），机器的按面规则同样会处理 null
    @Nullable
    public static IESPEHandler loadedHandler(Level level, BlockPos pos, @Nullable Direction side) {
        BlockEntity blockEntity = ECLevels.loadedBlockEntity(level, pos);
        return blockEntity == null ? null : blockEntity.getCapability(ECCapabilities.ESPE, side).orElse(null);
    }

    // 斜着的取分量最大的轴；原作同层四个斜角两轴一样大，结果是固定的某一面，源头各面规则一致就无所谓
    public static Direction sideFacing(BlockPos source, BlockPos target) {
        return Direction.getNearest(target.getX() - source.getX(), target.getY() - source.getY(), target.getZ() - source.getZ());
    }

    private static boolean hasSpace(IESPEHandler handler) {
        return handler.getMaxESPE() - handler.getESPE() > 0;
    }
}
