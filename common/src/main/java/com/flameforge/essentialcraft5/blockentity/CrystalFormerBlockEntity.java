package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.ambience.MachineAmbience;
import com.flameforge.essentialcraft5.ambience.MachineAmbiences;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.ElementalCrystalItem;
import com.flameforge.essentialcraft5.menu.CrystalFormerMenu;
import com.flameforge.essentialcraft5.mru.ECCorruption;
import com.flameforge.essentialcraft5.registry.ECCrystal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.Locale;

// 进度存盘：原作不存，区块卸载最多白扔 10 万 MRU。原作三个水桶格放的是同一个 ItemStack 对象，这里各放一个。
// 工作粒子改成服务端最近 20 tick 真做过才冒：客户端不知道 MRU 够不够
public class CrystalFormerBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.IntValue mruUsage;
        public static ModConfigSpec.IntValue ticksRequired;
        public static ModConfigSpec.BooleanValue generateCorruption;
        public static ModConfigSpec.IntValue maxCorruptionGen;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("crystal_former");
            maxMRU = builder.defineInRange("max_mru", ECConfig.DEVICE_MAX_MRU, 1, Integer.MAX_VALUE);
            mruUsage = builder.comment("MRU used per working tick.", "工作时每 tick 耗能")
                    .defineInRange("mru_usage", 100, 0, Integer.MAX_VALUE);
            ticksRequired = builder.comment("Working ticks needed to form one crystal.", "做一颗水晶要工作多少 tick")
                    .defineInRange("ticks_required", 1000, 1, Integer.MAX_VALUE);
            generateCorruption = builder.comment("Whether the former leaks MRU into nearby MRUCUs while working.",
                            "工作时是否向附近的 MRU 聚集体泄漏 MRU")
                    .define("generate_corruption", true);
            maxCorruptionGen = builder.comment("Max MRU leaked per working tick (a random amount from 0 to this).",
                            "每个工作 tick 最多泄漏多少 MRU（在 0 到这个值之间随机）")
                    .defineInRange("max_corruption_gen", 2, 0, 10000);
            builder.pop();
        }
    }

    public enum Status {
        IDLE(0xFFFFFF),
        WORKING(0x00FF00),
        NO_MRU(0xFFFF00),
        OUTPUT_FULL(0xFF0000),
        POWERED(0xFF0000);

        private static final Status[] VALUES = values();

        public final int color;

        Status(int color) {
            this.color = color;
        }

        public MutableComponent label() {
            return Component.translatable("gui.essentialcraft5.crystal_former." + name().toLowerCase(Locale.ROOT));
        }

        public static Status byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : IDLE;
        }
    }

    public static final int SLOT_GEM = 0;
    public static final int SLOT_OUTPUT = 1;
    public static final int SLOT_BUCKET_FIRST = 2;
    public static final int SLOT_BUCKET_LAST = 4;
    public static final int SLOT_GLASS_FIRST = 5;
    public static final int SLOT_GLASS_LAST = 6;
    public static final int SLOT_DIAMOND = 7;
    public static final int SLOTS = 8;

    public static final String TAG_PROGRESS = "progress";
    private static final String TAG_WORKING = "working";
    // 免得 MRU 供不上时做一 tick 停几 tick 来回发包
    private static final int WORKING_WINDOW = 20;
    private static final DustParticleOptions PARTICLE = new DustParticleOptions(new Vector3f(0F, 1F, 1F), 1F);

    private int progress;
    private Status status = Status.IDLE;
    private long lastWorked = Long.MIN_VALUE / 2;
    private boolean working;

    public CrystalFormerBlockEntity(BlockPos pos, BlockState state) {
        super(ECCrystal.CRYSTAL_FORMER_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), SLOTS);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return switch (slot) {
            case SLOT_GEM -> defaultSlotRule(slot, stack);
            case 2, 3, 4 -> stack.is(Items.WATER_BUCKET);
            case 5, 6 -> stack.is(Tags.Items.GLASS_BLOCKS);
            case SLOT_DIAMOND -> stack.is(Items.DIAMOND);
            default -> false;
        };
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    // 原作两格都照槽位规则收，漏斗会先把 5 号格叠满 64 块，玻璃不到 65 块时机器一直缺料。
    // 管道一次推一整叠时全进数量少的那格，分不了量
    @Override
    protected boolean canAutomationInsert(int slot, ItemStack stack) {
        if (!stack.isEmpty() && (slot == SLOT_GLASS_FIRST || slot == SLOT_GLASS_LAST)) {
            int other = SLOT_GLASS_FIRST + SLOT_GLASS_LAST - slot;
            int mine = inventory.getStackInSlot(slot).getCount();
            int theirs = inventory.getStackInSlot(other).getCount();
            // 模拟插入已经包含槽位规则、同种物品（含 NBT）、没叠满这几项
            if ((theirs < mine || (theirs == mine && other < slot))
                    && inventory.insertItem(other, stack.copyWithCount(1), true).isEmpty()) {
                return false;
            }
        }
        return super.canAutomationInsert(slot, stack);
    }

    // 水桶格只许抽空桶：原作漏斗连没用过的水桶也能抽走
    @Override
    protected boolean isOutputSlot(int slot) {
        if (slot == SLOT_OUTPUT) {
            return true;
        }
        return slot >= SLOT_BUCKET_FIRST && slot <= SLOT_BUCKET_LAST && inventory.getStackInSlot(slot).is(Items.BUCKET);
    }

    @Override
    protected void serverTick() {
        if (level == null) {
            return;
        }
        if (neighborPowered()) {
            status = Status.POWERED;
        } else if (!hasIngredients()) {
            status = Status.IDLE;
        } else if (!inventory.getStackInSlot(SLOT_OUTPUT).isEmpty()) {
            status = Status.OUTPUT_FULL;
        } else {
            int usage = ECConfig.get(Config.mruUsage);
            if (mru.getMRU() < usage) {
                status = Status.NO_MRU;
            } else {
                status = Status.WORKING;
                work(usage);
            }
        }
        boolean nowWorking = level.getGameTime() - lastWorked < WORKING_WINDOW;
        if (nowWorking != working) {
            working = nowWorking;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private void work(int usage) {
        mru.extractMRU(usage, true);
        lastWorked = level.getGameTime();
        if (ECConfig.get(Config.generateCorruption)) {
            ECCorruption.randomIncreaseAt(level, worldPosition, level.random, ECConfig.get(Config.maxCorruptionGen));
        }
        progress++;
        if (progress >= ECConfig.get(Config.ticksRequired)) {
            progress = 0;
            createCrystal();
        }
        // 耗能配成 0 时 MRU 不变、基类不会标记存盘，这里自己标
        level.blockEntityChanged(worldPosition);
    }

    public boolean hasIngredients() {
        for (int slot = SLOT_BUCKET_FIRST; slot <= SLOT_DIAMOND; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack.isEmpty() || !slotRule(slot, stack)) {
                return false;
            }
        }
        return true;
    }

    private void createCrystal() {
        for (int slot = SLOT_BUCKET_FIRST; slot <= SLOT_BUCKET_LAST; slot++) {
            inventory.setStackInSlot(slot, new ItemStack(Items.BUCKET));
        }
        for (int slot = SLOT_GLASS_FIRST; slot <= SLOT_DIAMOND; slot++) {
            inventory.extractItem(slot, 1, false);
        }
        inventory.setStackInSlot(SLOT_OUTPUT, ElementalCrystalItem.create(1D, 0D, 0D, 0D, 0D));
    }

    @Override
    protected void clientTick() {
        if (!working || level == null) {
            return;
        }
        RandomSource random = level.random;
        for (int i = 0; i < 4; i++) {
            level.addParticle(PARTICLE, worldPosition.getX() + 0.1D + random.nextDouble() / 1.1D,
                    worldPosition.getY() + random.nextDouble() * 0.9D,
                    worldPosition.getZ() + 0.1D + random.nextDouble() / 1.1D, 0D, 0D, 0D);
        }
    }

    public int getProgress() {
        return progress;
    }

    public static int required() {
        return ECConfig.get(Config.ticksRequired);
    }

    public static int costPerTick() {
        return ECConfig.get(Config.mruUsage);
    }

    public Status getStatus() {
        return status;
    }

    public boolean isWorking() {
        return working;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (progress > 0) {
            tag.putInt(TAG_PROGRESS, progress);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        progress = Math.max(0, tag.getInt(TAG_PROGRESS));
        // 存档里没有这个键（只在更新包里带），读档后按「没在工作」算
        working = tag.getBoolean(TAG_WORKING);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putBoolean(TAG_WORKING, working);
        return tag;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new CrystalFormerMenu(id, inventory, this);
    }

    @Override
    protected boolean ambientWorking() {
        return status == Status.WORKING;
    }

    @Override
    protected MachineAmbience.Profile ambience() {
        return MachineAmbiences.CRYSTAL_FORMER;
    }
}
