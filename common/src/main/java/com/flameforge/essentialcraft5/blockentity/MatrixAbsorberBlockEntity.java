package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.ambience.MachineAmbience;
import com.flameforge.essentialcraft5.ambience.MachineAmbiences;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.SoulStoneItem;
import com.flameforge.essentialcraft5.menu.MatrixAbsorberMenu;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.UUID;

// 0 号槽只收灵魂石，原作什么都能放，漏斗会往里塞杂物；原作 RequestImmediateSync 去掉，玩家数据下一个 tick 本来就同步。
// 原作的粒子和低鸣声两端判断写反了，从来没出现过；这里服务端每 5 tick 发粒子包，声音音量 0.01 不移植。
public class MatrixAbsorberBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ForgeConfigSpec.IntValue maxMRU;
        public static ForgeConfigSpec.DoubleValue balance;
        public static ForgeConfigSpec.IntValue mruGenerated;
        public static ForgeConfigSpec.IntValue ubmruUsage;

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.push("matrix_absorber");
            // 原作 ApiCore.GENERATOR_MAX_MRU_GENERIC / 10
            maxMRU = builder.defineInRange("max_mru", ECConfig.GENERATOR_MAX_MRU / 10, 1, Integer.MAX_VALUE);
            balance = builder.defineInRange("balance", 1D, 0D, 2D);
            mruGenerated = builder.comment("MRU produced per conversion (one conversion per tick).",
                            "每次转换（每 tick 一次）产出多少 MRU")
                    .defineInRange("mru_generated", 1, 0, Integer.MAX_VALUE);
            ubmruUsage = builder.comment("UBMRU taken from the Soul Stone's owner per conversion.",
                            "每次转换从灵魂石主人身上扣多少 UBMRU")
                    .defineInRange("ubmru_usage", 10, 0, Integer.MAX_VALUE);
            builder.pop();
        }
    }

    public static final int SLOT_SOUL_STONE = 0;

    // 原作 REDSTONE 粒子参数 (1, 0, 1)
    private static final DustParticleOptions PARTICLE = new DustParticleOptions(new Vector3f(1F, 0F, 1F), 1F);
    private static final int PARTICLE_INTERVAL = 5;

    private boolean absorbedThisTick;

    public MatrixAbsorberBlockEntity(BlockPos pos, BlockState state) {
        super(ECBootstrap.MATRIX_ABSORBER_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), 1);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return stack.getItem() instanceof SoulStoneItem;
    }

    @Override
    protected boolean hasBoundGemSlot() {
        return false;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    @Override
    protected boolean isOutputSlot(int slot) {
        return slot == SLOT_SOUL_STONE;
    }

    /** 主人不限维度，他的 UBMRU 那边的线程可能同时在改 */
    @Override
    protected boolean deferTick() {
        return SoulStoneItem.getOwner(inventory.getStackInSlot(SLOT_SOUL_STONE)) != null;
    }

    @Override
    protected void serverTick() {
        mru.setBalance((float) ECConfig.get(Config.balance));
        absorbedThisTick = false;
        if (level == null || level.getServer() == null || neighborPowered()) {
            return;
        }
        UUID owner = SoulStoneItem.getOwner(inventory.getStackInSlot(SLOT_SOUL_STONE));
        if (owner == null) {
            return;
        }
        // 同原作，查整个服务器的玩家列表，不限维度
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        IPlayerData data = player == null ? null : PlayerDataEvents.get(player);
        absorbedThisTick = data != null && absorb(data);
        if (absorbedThisTick && level.getGameTime() % PARTICLE_INTERVAL == 0 && level instanceof ServerLevel server) {
            // 原作每 tick 在方块中心 0.25~0.7 格高处画 10 个；这里服务端每 5 tick 发 5 个，散布范围差不多
            server.sendParticles(PARTICLE, worldPosition.getX() + 0.5D, worldPosition.getY() + 0.5D, worldPosition.getZ() + 0.5D,
                    5, 0.12D, 0.12D, 0.12D, 0D);
        }
    }

    // 单独抽出来给 GameTest 用假的玩家数据测比例，测试环境里造不出在线的玩家
    public boolean absorb(IPlayerData owner) {
        if (mru.getMRU() >= mru.getMaxMRU()) {
            return false;
        }
        int usage = ECConfig.get(Config.ubmruUsage);
        int current = owner.getUBMRU();
        if (current < usage) {
            return false;
        }
        owner.setUBMRU(current - usage);
        mru.addMRU(ECConfig.get(Config.mruGenerated), true);
        return true;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new MatrixAbsorberMenu(id, inventory, this);
    }

    @Override
    protected boolean ambientWorking() {
        return absorbedThisTick;
    }

    @Override
    protected MachineAmbience.Profile ambience() {
        return MachineAmbiences.MATRIX_ABSORBER;
    }
}
