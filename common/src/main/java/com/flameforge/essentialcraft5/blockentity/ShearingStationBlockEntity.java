package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.registry.ECFarmDevices;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.IForgeShearable;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

// 不剪 shearing_station_blacklist 里的：哞菇剪了变普通牛，雪傀儡会被摘掉南瓜头；服主可以用数据包往里加。
// 起了名字、拴着绳的不剪，驯服的只剪主人是机器主人的；生物所在格要主人能动。
// 剪的人传 null，同 Forge 的发射器剪羊；时运照原作给 2，1.20 的羊其实不看时运。
public class ShearingStationBlockEntity extends FarmDeviceBlockEntity {

    /** 剪刀的时运等级（原作 {@code onSheared(…, 2)}） */
    public static final int FORTUNE = 2;

    public static final class Config {
        public static ForgeConfigSpec.IntValue maxPerPulse;
        public static ForgeConfigSpec.IntValue pulseInterval;

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.push("shearing_station");
            maxPerPulse = builder.comment("At most this many creatures are sheared per redstone pulse.",
                            "每次红石脉冲最多剪几只")
                    .defineInRange("max_per_pulse", 32, 1, 128);
            pulseInterval = builder.comment("Minimum ticks between two redstone pulses (a pulse inside the interval waits for it to end).",
                            "Not below 10: every pulse queries all creatures in a 25x25x25 area.",
                            "两次红石脉冲之间至少隔几刻（间隔内来的脉冲等间隔结束再做）；每次脉冲都要查 25×25×25 的生物，所以不低于 10")
                    .defineInRange("pulse_interval", 20, 10, 1200);
            builder.pop();
        }
    }

    private final List<LivingEntity> candidates = new ArrayList<>();

    public ShearingStationBlockEntity(BlockPos pos, BlockState state) {
        super(ECFarmDevices.SHEARING_STATION_BE.get(), pos, state, () -> ECConfig.get(Config.pulseInterval));
    }

    @Override
    protected int maxPerPulse() {
        return ECConfig.get(Config.maxPerPulse);
    }

    public static boolean canShear(LivingEntity entity, @Nullable UUID owner) {
        return entity.isAlive() && entity instanceof IForgeShearable && !entity.getType().is(ECFarmDevices.SHEARING_STATION_BLACKLIST)
                && !ECEntityRules.belongsToOther(entity, owner);
    }

    @Override
    protected void collect(ServerLevel level) {
        UUID owner = machineOwner();
        candidates.addAll(level.getEntitiesOfClass(LivingEntity.class, scanArea(0D), entity -> canShear(entity, owner)));
        // 先去掉没毛可剪的再按距离截断，否则离机器近的光羊会把远处有毛的挤出表外。
        // isShearable 放在查询之外做，不在实体分区的遍历里调别的模组的代码
        ItemStack shears = new ItemStack(Items.SHEARS);
        candidates.removeIf(entity -> !((IForgeShearable) entity).isShearable(shears, level, entity.blockPosition()));
        nearestFirst(candidates);
    }

    @Override
    protected boolean process(ServerLevel level) {
        UUID owner = machineOwner();
        ItemStack shears = new ItemStack(Items.SHEARS);
        RandomSource random = level.getRandom();
        boolean unresolved = false;
        for (Iterator<LivingEntity> it = candidates.iterator(); it.hasNext() && !full(); ) {
            LivingEntity entity = it.next();
            if (!canShear(entity, owner) || !(entity instanceof IForgeShearable shearable)) {
                it.remove();
                continue;
            }
            BlockPos pos = entity.blockPosition();
            if (!shearable.isShearable(shears, level, pos)) {
                it.remove();
                continue;
            }
            ECProtection.Verdict verdict = check(pos);
            if (verdict == ECProtection.Verdict.UNKNOWN) {
                unresolved = true;
                continue;
            }
            it.remove();
            if (verdict == ECProtection.Verdict.DENY) {
                continue;
            }
            List<ItemStack> drops = shearable.onSheared(null, shears, level, pos, FORTUNE);
            for (ItemStack drop : drops) {
                ItemEntity dropped = entity.spawnAtLocation(drop, 1.0F);
                if (dropped != null) {
                    dropped.setDeltaMovement(dropped.getDeltaMovement().add(
                            (random.nextFloat() - random.nextFloat()) * 0.1F, random.nextFloat() * 0.05F, (random.nextFloat() - random.nextFloat()) * 0.1F));
                }
            }
            markDone();
        }
        return unresolved;
    }

    @Override
    protected void clearCandidates() {
        candidates.clear();
    }
}
