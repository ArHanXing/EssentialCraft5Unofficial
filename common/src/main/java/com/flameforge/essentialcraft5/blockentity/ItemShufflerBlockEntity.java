package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.registry.ECFarmDevices;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import com.flameforge.essentialcraft5.util.ECLevels;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

// 放不下不挪：原作不查碰撞，会把东西挪进方块里。挪完设 hasImpulse：掉落物位置默认 20 刻才同步一次，不设客户端最多 1 秒后才看到它动。
// 红石上升沿加最小间隔（原作有信号期间每次邻居更新都挪一遍全部），每次挪的个数有上限。
public class ItemShufflerBlockEntity extends FarmDeviceBlockEntity {

    public static final class Config {
        public static ForgeConfigSpec.IntValue maxPerPulse;
        public static ForgeConfigSpec.IntValue pulseInterval;

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.push("item_shuffler");
            maxPerPulse = builder.comment("At most this many dropped items are moved per redstone pulse.",
                            "每次红石脉冲最多挪几个掉落物")
                    .defineInRange("max_per_pulse", 128, 1, 512);
            pulseInterval = builder.comment("Minimum ticks between two redstone pulses (a pulse inside the interval waits for it to end).",
                            "Not below 10: every pulse queries all items in a 25x25x25 area.",
                            "两次红石脉冲之间至少隔几刻（间隔内来的脉冲等间隔结束再做）；每次脉冲都要查 25×25×25 的掉落物，所以不低于 10")
                    .defineInRange("pulse_interval", 20, 10, 1200);
            builder.pop();
        }
    }

    // 分几刻续做时沿用这次抽到的偏移，不重抽
    private record Move(ItemEntity item, double dx, double dz) {
    }

    private final List<Move> candidates = new ArrayList<>();

    public ItemShufflerBlockEntity(BlockPos pos, BlockState state) {
        super(ECFarmDevices.ITEM_SHUFFLER_BE.get(), pos, state, () -> ECConfig.get(Config.pulseInterval));
    }

    @Override
    protected int maxPerPulse() {
        return ECConfig.get(Config.maxPerPulse);
    }

    private static boolean eligible(ItemEntity item, @Nullable UUID owner) {
        return item.isAlive() && !item.getItem().isEmpty() && !ECItemEntities.neverPickUp(item) && ECItemEntities.pickableBy(item, owner);
    }

    @Override
    protected void collect(ServerLevel level) {
        UUID owner = machineOwner();
        List<ItemEntity> items = nearestFirst(level.getEntitiesOfClass(ItemEntity.class, scanArea(0D), item -> eligible(item, owner)));
        RandomSource random = level.getRandom();
        for (ItemEntity item : items) {
            // 同原作 DummyCore MathUtils.randomDouble，(-1, 1) 的三角分布
            candidates.add(new Move(item, random.nextDouble() - random.nextDouble(), random.nextDouble() - random.nextDouble()));
        }
    }

    @Override
    protected boolean process(ServerLevel level) {
        UUID owner = machineOwner();
        AABB area = scanArea(0D);
        boolean unresolved = false;
        for (Iterator<Move> it = candidates.iterator(); it.hasNext() && !full(); ) {
            Move move = it.next();
            ItemEntity item = move.item();
            if (!eligible(item, owner) || !item.getBoundingBox().intersects(area)) {
                it.remove();
                continue;
            }
            AABB moved = item.getBoundingBox().move(move.dx(), 0D, move.dz());
            if (!level.noCollision(item, moved)) {
                it.remove();
                continue;
            }
            BlockPos from = item.blockPosition();
            BlockPos to = BlockPos.containing(item.getX() + move.dx(), item.getY(), item.getZ() + move.dz());
            // 主人离线且关了在线要求时 checkAsOwner 直接放行、不看区块，没加载完的区块得自己挡
            if (!ECLevels.isFullyLoaded(level, to)) {
                it.remove();
                continue;
            }
            ECProtection.Verdict verdict = check(from);
            if (verdict == ECProtection.Verdict.ALLOW && !to.equals(from)) {
                verdict = check(to);
            }
            if (verdict == ECProtection.Verdict.UNKNOWN) {
                unresolved = true;
                continue;
            }
            it.remove();
            if (verdict == ECProtection.Verdict.ALLOW) {
                item.setPos(item.getX() + move.dx(), item.getY(), item.getZ() + move.dz());
                item.hasImpulse = true;
                markDone();
            }
        }
        return unresolved;
    }

    @Override
    protected void clearCandidates() {
        candidates.clear();
    }
}
