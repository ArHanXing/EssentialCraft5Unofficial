package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.EnderGeneratorMenu;
import com.flameforge.essentialcraft5.registry.ECSolar;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

// 照原作：每打中一次产 500 MRU，满了也照打；末影人有 10 刻无敌帧，同一只每 10 刻最多打中一次。平衡值放下时随机一次并存盘。
// 大范围每 SCAN_INTERVAL 刻查一次，每刻对列表里的照原作顺序逐个拉回再打，产量不变，新走进范围的最多晚 3 刻发现。
// 叠放时每只每刻最多被一台拉（PULLED，只在服务端线程读写）：原作每刻被每一台各传送一次，100 台 × 50 只就是 5 000 次位置包。
// 起了名字、拴着绳的不拉不打，范围会伸进邻居的领地。去掉了 Hardcore Ender Expansion 联动，原版 EnderMan 的子类照样算。
public class EnderGeneratorBlockEntity extends RandomBalanceBlockEntity {

    public static final class Config {
        public static ForgeConfigSpec.IntValue maxMRU;
        public static ForgeConfigSpec.DoubleValue balance;
        public static ForgeConfigSpec.IntValue mruGenerated;
        public static ForgeConfigSpec.IntValue radius;

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.push("ender_generator");
            maxMRU = builder.defineInRange("max_mru", ECConfig.GENERATOR_MAX_MRU, 1, Integer.MAX_VALUE);
            balance = builder.comment("Balance of the MRU produced. -1 = random in [0, 2), rolled once when the generator is placed.",
                            "产出 MRU 的平衡值。-1 表示放下时在 [0, 2) 里随机一次")
                    .defineInRange("balance", RANDOM, -1D, 2D);
            mruGenerated = builder.comment("MRU per successful hit on an Enderman.", "每打中末影人一次的产量")
                    .defineInRange("mru_generated", 500, 0, 1_000_000);
            radius = builder.comment("Endermen within this many blocks are pulled on top of the generator.",
                            "多少格内的末影人会被拉到产能器头顶")
                    .defineInRange("radius", 8, 0, 32);
            builder.pop();
        }
    }

    public static final int SCAN_INTERVAL = 4;
    // 原作 AABB(pos-2, pos+2)
    private static final int ATTACK_RANGE = 2;
    private static final float ATTACK_DAMAGE = 1F;

    // 弱引用，末影人没了自动清掉；Entity 的 equals / hashCode 按实体 id，不会认错
    private static final Map<EnderMan, Long> PULLED = Collections.synchronizedMap(new WeakHashMap<>());

    private final List<EnderMan> tracked = new ArrayList<>();
    private int scanCooldown;
    private int teleports;

    public EnderGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ECSolar.ENDER_GENERATOR_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), 0);
    }

    @Override
    protected boolean hasBoundGemSlot() {
        return false;
    }

    @Override
    protected void serverTick() {
        applyBalance(ECConfig.get(Config.balance));
        if (level == null || neighborPowered()) {
            tracked.clear();
            scanCooldown = 0;
            return;
        }
        if (scanCooldown > 0 && tracked.isEmpty()) {
            scanCooldown--;
            return;
        }
        int x = worldPosition.getX();
        int y = worldPosition.getY();
        int z = worldPosition.getZ();
        int r = ECConfig.get(Config.radius);
        AABB catchBox = new AABB(x - r, y - r, z - r, x + r + 1, y + r + 1, z + r + 1);
        AABB attackBox = new AABB(x - ATTACK_RANGE, y - ATTACK_RANGE, z - ATTACK_RANGE,
                x + ATTACK_RANGE, y + ATTACK_RANGE, z + ATTACK_RANGE);
        if (scanCooldown-- <= 0) {
            scanCooldown = SCAN_INTERVAL - 1;
            tracked.clear();
            // 半径配得小于 2 时打的范围比拉的范围大，两个一起查
            tracked.addAll(level.getEntitiesOfClass(EnderMan.class, catchBox.minmax(attackBox)));
        }
        if (tracked.isEmpty()) {
            return;
        }
        double tx = x + 0.5D;
        double ty = y + 1D;
        double tz = z + 0.5D;
        long now = level.getGameTime();
        for (EnderMan enderman : tracked) {
            // 这刻已经被别的产能器认领的不再拉：叠放时每只每刻最多传送一次
            if (isValid(enderman) && enderman.getBoundingBox().intersects(catchBox) && claim(enderman, now)
                    && enderman.distanceToSqr(tx, ty, tz) > 1.0E-4D) {
                enderman.teleportTo(tx, ty, tz);
                teleports++;
            }
        }
        int generated = ECConfig.get(Config.mruGenerated);
        for (EnderMan enderman : tracked) {
            if (isValid(enderman) && enderman.getBoundingBox().intersects(attackBox)
                    && enderman.hurt(level.damageSources().magic(), ATTACK_DAMAGE)) {
                mru.addMRU(generated, true);
            }
        }
    }

    // 只在服务端线程调
    public static boolean claim(EnderMan enderman, long gameTime) {
        Long last = PULLED.get(enderman);
        if (last != null && last == gameTime) {
            return false;
        }
        PULLED.put(enderman, gameTime);
        return true;
    }

    public int getTeleportCount() {
        return teleports;
    }

    // 8 格的范围会伸进邻居的领地，别人特意留着的末影人不该被拉走
    private boolean isValid(EnderMan enderman) {
        return enderman.isAlive() && enderman.level() == level && !ECEntityRules.isSpared(enderman);
    }

    public boolean handles(EnderMan enderman) {
        return isValid(enderman);
    }

    // 同原作 GuiMRUGenerated 的 enderGenerator 分支
    public int getGeneration() {
        return ECConfig.get(Config.mruGenerated);
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new EnderGeneratorMenu(id, inventory, this);
    }
}
