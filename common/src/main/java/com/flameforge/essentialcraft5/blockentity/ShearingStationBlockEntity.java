package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.VanillaStackData;
import com.flameforge.essentialcraft5.registry.ECFarmDevices;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.IShearable;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

// 不剪 shearing_station_blacklist 里的：哞菇剪了变普通牛，雪傀儡会被摘掉南瓜头；服主可以用数据包往里加。
// 起了名字、拴着绳的不剪，驯服的只剪主人是机器主人的；生物所在格要主人能动。
// 剪的人传 null，同 NeoForge 的发射器剪羊；时运照原作给 2，原版的羊其实不看时运。
public class ShearingStationBlockEntity extends FarmDeviceBlockEntity {

    /** 剪刀的时运等级（原作 {@code onSheared(…, 2)}） */
    public static final int FORTUNE = 2;

    public static final class Config {
        public static ModConfigSpec.IntValue maxPerPulse;
        public static ModConfigSpec.IntValue pulseInterval;

        public static void define(ModConfigSpec.Builder builder) {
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

    // 不看有没有毛：isShearable 放在实体查询之外另判
    public static boolean canShear(LivingEntity entity, @Nullable UUID owner) {
        return entity.isAlive() && entity instanceof IShearable && !entity.getType().is(ECFarmDevices.SHEARING_STATION_BLACKLIST)
                && !ECEntityRules.belongsToOther(entity, owner);
    }

    @Override
    protected void collect(ServerLevel level) {
        UUID owner = machineOwner();
        candidates.addAll(level.getEntitiesOfClass(LivingEntity.class, scanArea(0D), entity -> canShear(entity, owner)));
        // 先去掉没毛可剪的再按距离截断，否则离机器近的光羊会把远处有毛的挤出表外。
        // isShearable 放在查询之外做，不在实体分区的遍历里调别的模组的代码
        ItemStack shears = shears(level);
        candidates.removeIf(entity -> !((IShearable) entity).isShearable(null, shears, level, entity.blockPosition()));
        nearestFirst(candidates);
    }

    @Override
    protected boolean process(ServerLevel level) {
        UUID owner = machineOwner();
        ItemStack shears = shears(level);
        RandomSource random = level.getRandom();
        boolean unresolved = false;
        for (Iterator<LivingEntity> it = candidates.iterator(); it.hasNext() && !full(); ) {
            LivingEntity entity = it.next();
            if (!canShear(entity, owner) || !(entity instanceof IShearable shearable)) {
                it.remove();
                continue;
            }
            BlockPos pos = entity.blockPosition();
            if (!shearable.isShearable(null, shears, level, pos)) {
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
            List<ItemStack> drops = shearable.onSheared(null, shears, level, pos);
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

    /** 新版 onSheared 不再收时运参数，可剪生物自己看剪刀上的附魔，所以时运直接附在剪刀上 */
    private static ItemStack shears(ServerLevel level) {
        ItemStack shears = new ItemStack(Items.SHEARS);
        VanillaStackData.addEnchantment(shears,
                level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), FORTUNE);
        return shears;
    }

    @Override
    protected void clearCandidates() {
        candidates.clear();
    }
}
