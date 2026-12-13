package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.ambience.MachineAmbience;
import com.flameforge.essentialcraft5.ambience.MachineAmbiences;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.MagicalRepairerMenu;
import com.flameforge.essentialcraft5.mru.ECCorruption;
import com.flameforge.essentialcraft5.registry.ECDevices;
import com.flameforge.essentialcraft5.registry.ECTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

// 不可修理、但在 essentialcraft5:mru_repairable 里的也修：能同调的四套盔甲不可修理是为了挡住工作台修理配方、砂轮合并吞掉同调数据，这里原地修、不动数据。
// 漏斗只能取走修好或修不了的（原作会把修到一半的工具抽走）；往里只收要修的东西，免得修不了的来回倒腾。
public class MagicalRepairerBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.IntValue mruUsage;
        public static ModConfigSpec.BooleanValue generatesCorruption;
        public static ModConfigSpec.IntValue maxCorruptionGen;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("magical_repairer");
            maxMRU = builder.defineInRange("max_mru", ECConfig.DEVICE_MAX_MRU, 1, Integer.MAX_VALUE);
            mruUsage = builder.comment("MRU used per point of durability repaired (one point per tick).",
                            "每修 1 点耐久消耗的 MRU（每 tick 修 1 点）")
                    .defineInRange("mru_usage", 500, 70, 1_000_000);
            generatesCorruption = builder.comment("Whether the repairer leaks MRU into nearby MRUCUs while working.",
                            "工作时是否向周围泄漏 MRU")
                    .define("generate_corruption", true);
            maxCorruptionGen = builder.comment("Max MRU leaked per working tick (a random amount from 0 to this).",
                            "工作时每 tick 最多泄漏多少 MRU（在 0 到这个值之间随机）")
                    .defineInRange("max_corruption_gen", 3, 0, 10000);
            builder.pop();
        }
    }

    public static final int SLOT_GEM = 0;
    public static final int SLOT_ITEM = 1;
    public static final int SLOTS = 2;

    public static final int STATUS_NOTHING = 0;
    public static final int STATUS_CANNOT = 1;
    public static final int STATUS_DONE = 2;
    public static final int STATUS_NO_MRU = 3;
    public static final int STATUS_WORKING = 4;
    public static final int STATUS_REDSTONE = 5;

    // 停下要隔一阵才告诉客户端，免得 MRU 时有时无时来回发包
    private static final int WORKING_GRACE = 10;
    private static final String TAG_WORKING = "working";

    private int status = STATUS_NOTHING;
    private int workingGrace;
    private boolean working;

    public MagicalRepairerBlockEntity(BlockPos pos, BlockState state) {
        super(ECDevices.MAGICAL_REPAIRER_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), SLOTS);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return defaultSlotRule(slot, stack);
    }

    public static boolean needsRepair(ItemStack stack) {
        return !stack.isEmpty() && canRepair(stack) && stack.isDamaged();
    }

    public static boolean canRepair(ItemStack stack) {
        return stack.isDamageableItem() && (stack.isRepairable() || stack.is(ECTags.MRU_REPAIRABLE));
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    @Override
    protected boolean canAutomationInsert(int slot, ItemStack stack) {
        if (slot == SLOT_ITEM) {
            return needsRepair(stack);
        }
        return super.canAutomationInsert(slot, stack);
    }

    @Override
    protected boolean isOutputSlot(int slot) {
        return slot == SLOT_ITEM && !needsRepair(inventory.getStackInSlot(SLOT_ITEM));
    }

    @Override
    protected void serverTick() {
        if (level == null) {
            return;
        }
        boolean repaired = false;
        ItemStack stack = inventory.getStackInSlot(SLOT_ITEM);
        int usage = ECConfig.get(Config.mruUsage);
        if (stack.isEmpty()) {
            status = STATUS_NOTHING;
        } else if (!canRepair(stack)) {
            status = STATUS_CANNOT;
        } else if (!stack.isDamaged()) {
            status = STATUS_DONE;
        } else if (neighborPowered()) {
            status = STATUS_REDSTONE;
        } else if (mru.getMRU() < usage) {
            status = STATUS_NO_MRU;
        } else {
            status = STATUS_WORKING;
            mru.extractMRU(usage, true);
            stack.setDamageValue(stack.getDamageValue() - 1);
            // 改的是槽里物品自身，ItemStackHandler 不知道：只标记存盘；界面的耐久条由菜单的槽位同步负责
            level.blockEntityChanged(worldPosition);
            if (ECConfig.get(Config.generatesCorruption)) {
                ECCorruption.randomIncreaseAt(level, worldPosition, level.random, ECConfig.get(Config.maxCorruptionGen));
            }
            repaired = true;
        }
        if (repaired) {
            workingGrace = WORKING_GRACE;
        } else if (workingGrace > 0) {
            workingGrace--;
        }
        boolean nowWorking = workingGrace > 0;
        if (nowWorking != working) {
            working = nowWorking;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    // 同原作 spawnParticles：修的时候冒紫色红石粒子
    @Override
    protected void clientTick() {
        if (level == null || !working) {
            return;
        }
        DustParticleOptions dust = new DustParticleOptions(new Vector3f(1F, 0F, 1F), 1F);
        for (int i = 0; i < 10; i++) {
            level.addParticle(dust,
                    worldPosition.getX() + 0.25D + level.random.nextDouble() / 2.2D,
                    worldPosition.getY() + 0.25D + i / 20D,
                    worldPosition.getZ() + 0.25D + level.random.nextDouble() / 2.2D,
                    0D, 0D, 0D);
        }
    }

    public int statusCode() {
        return status;
    }

    public boolean isWorking() {
        return working;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putBoolean(TAG_WORKING, working);
        return tag;
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // 只有发给客户端的更新包里有这个键（存档里没有）
        if (tag.contains(TAG_WORKING)) {
            working = tag.getBoolean(TAG_WORKING);
        }
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new MagicalRepairerMenu(id, inventory, this);
    }

    @Override
    protected boolean ambientWorking() {
        return working;
    }

    @Override
    protected MachineAmbience.Profile ambience() {
        return MachineAmbiences.REPAIRER;
    }
}
