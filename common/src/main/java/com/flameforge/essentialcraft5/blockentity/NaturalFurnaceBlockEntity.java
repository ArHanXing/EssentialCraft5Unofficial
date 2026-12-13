package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.ambience.AmbienceParticles;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.NaturalFurnaceMenu;
import com.flameforge.essentialcraft5.registry.ECGenerators;
import com.flameforge.essentialcraft5.registry.ECTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

// 机器不自动挖方块、放方块，所以不再烧周围的植物，改烧放进格子里的植物物品；几类都对得上时同原作以最后一类为准（草 > 树苗 > 花）。
// 不碰世界方块，机器主人那一套也拿掉了：旧存档里的授权表 grants 读档时忽略，下次存盘自然消失。
// 旧存档里正在烧场景植物的 burning 读档时作废：那株植物从来没被消耗，还在原地。
// 某一类燃烧时间配成 0 时那一类放不进来：原作 0 刻是烧 1 刻就完，没有意义。
public class NaturalFurnaceBlockEntity extends RandomBalanceBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.DoubleValue balance;
        public static ModConfigSpec.IntValue mruGenerated;
        public static ModConfigSpec.IntValue flowerBurnTime;
        public static ModConfigSpec.IntValue saplingBurnTime;
        public static ModConfigSpec.IntValue grassBurnTime;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("natural_furnace");
            maxMRU = builder.defineInRange("max_mru", ECConfig.GENERATOR_MAX_MRU, 1, Integer.MAX_VALUE);
            balance = builder.comment("Balance of the MRU produced. -1 = random in [0, 2), rolled once when the furnace is placed.",
                            "产出 MRU 的平衡值。-1 表示放下时在 [0, 2) 里随机一次（冰冻、混沌 MRU 的来源，别轻易改）")
                    .defineInRange("balance", RANDOM, -1D, 2D);
            mruGenerated = builder.comment("MRU per tick while burning a plant.", "烧植物时每 tick 的产量")
                    .defineInRange("mru_generated", 10, 0, 1_000_000);
            flowerBurnTime = builder.comment("Ticks one flower burns. 0 = flowers are not accepted.",
                            "一朵花烧多少 tick；0 表示不收花")
                    .defineInRange("ticks_flower", 600, 0, 1_000_000);
            saplingBurnTime = builder.comment("Ticks one sapling burns. 0 = saplings are not accepted.",
                            "一株树苗烧多少 tick；0 表示不收树苗")
                    .defineInRange("ticks_sapling", 900, 0, 1_000_000);
            grassBurnTime = builder.comment("Ticks one grass/fern burns. 0 = grass is not accepted.",
                            "一丛草（蕨）烧多少 tick；0 表示不收草")
                    .defineInRange("ticks_grass", 150, 0, 1_000_000);
            builder.pop();
        }
    }

    public static final TagKey<Block> FLOWERS = ECTags.modBlock("natural_furnace_flowers");
    public static final TagKey<Block> SAPLINGS = ECTags.modBlock("natural_furnace_saplings");
    public static final TagKey<Block> GRASS = ECTags.modBlock("natural_furnace_grass");

    public static final int SLOT_PLANT = 0;

    private static final String TAG_BURN = "burn";
    private static final String TAG_BURN_MAX = "burn_max";
    private static final String TAG_BURN_ITEM = "burn_item";
    // 旧存档里正在烧的场景植物坐标，读档时认出来作废
    public static final String LEGACY_TAG_BURNING = "burning";
    // 旧存档里的授权表，读档时忽略
    public static final String LEGACY_TAG_GRANTS = "grants";

    private int burnTime;
    private int maxBurnTime;
    private Item burningItem = Items.AIR;
    private boolean syncedBurning;

    public NaturalFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(ECGenerators.NATURAL_FURNACE_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), 1);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return slot == SLOT_PLANT && burnTicks(stack) > 0;
    }

    // 判断顺序同原作：花、树苗、草依次判断，后面的覆盖前面的
    public static int burnTicks(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        Block block = Block.byItem(stack.getItem());
        if (block == Blocks.AIR) {
            return 0;
        }
        BlockState state = block.defaultBlockState();
        int ticks = 0;
        if (state.is(FLOWERS)) {
            ticks = ECConfig.get(Config.flowerBurnTime);
        }
        if (state.is(SAPLINGS)) {
            ticks = ECConfig.get(Config.saplingBurnTime);
        }
        if (state.is(GRASS)) {
            ticks = ECConfig.get(Config.grassBurnTime);
        }
        return Math.max(0, ticks);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    /** 唯一的格子放植物，不是绑定宝石槽（产能器不拉 MRU） */
    @Override
    protected boolean hasBoundGemSlot() {
        return false;
    }

    // 渲染用不到格子里的植物，物品栏只走菜单同步给开着界面的人，燃烧状态单独发
    @Override
    protected boolean syncInventoryToClient() {
        return false;
    }

    @Override
    protected void serverTick() {
        applyBalance(ECConfig.get(Config.balance));
        if (level == null) {
            return;
        }
        if (!neighborPowered()) {
            if (burnTime > 0) {
                burnTime--;
                mru.addMRU(ECConfig.get(Config.mruGenerated), true);
                if (burnTime == 0) {
                    burningItem = Items.AIR;
                }
                level.blockEntityChanged(worldPosition);
            }
            if (burnTime == 0 && mru.getMRU() < mru.getMaxMRU()) {
                ItemStack plant = inventory.getStackInSlot(SLOT_PLANT);
                int ticks = burnTicks(plant);
                if (ticks > 0) {
                    burningItem = plant.getItem();
                    burnTime = ticks;
                    maxBurnTime = ticks;
                    inventory.extractItem(SLOT_PLANT, 1, false);
                    level.blockEntityChanged(worldPosition);
                }
            }
        }
        boolean burning = burnTime > 0;
        if (burning != syncedBurning) {
            syncedBurning = burning;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public int getBurnTime() {
        return burnTime;
    }

    public int getMaxBurnTime() {
        return maxBurnTime;
    }

    public int getBurningItemId() {
        return Item.getId(burningItem);
    }

    public Item getBurningItem() {
        return burningItem;
    }

    // 原作每 tick 机器上两团火十团烟、植物处两百团烟，这里换成原版粒子并大幅减量；
    // 植物现在在机器里烧，那团火挪到机器顶上。
    @Override
    protected void clientTick() {
        if (level == null) {
            return;
        }
        RandomSource random = level.random;
        double x = worldPosition.getX() + 0.5;
        double y = worldPosition.getY();
        double z = worldPosition.getZ() + 0.5;
        AmbienceParticles.add(level, ParticleTypes.FLAME, x + (random.nextFloat() - random.nextFloat()) * 0.4, y + 0.1,
                z + (random.nextFloat() - random.nextFloat()) * 0.4, 0, 0.01, 0);
        if (random.nextInt(3) == 0) {
            AmbienceParticles.add(level, ParticleTypes.SMOKE, x + (random.nextFloat() - random.nextFloat()) * 0.1, y + 0.6,
                    z + (random.nextFloat() - random.nextFloat()) * 0.1, 0, 0, 0);
        }
        if (burnTime > 0 && !neighborPowered()) {
            AmbienceParticles.add(level, ParticleTypes.FLAME, x + (random.nextFloat() - random.nextFloat()) * 0.2,
                    y + 0.4 + random.nextFloat() * 0.3, z + (random.nextFloat() - random.nextFloat()) * 0.2, 0, 0.01, 0);
            if (random.nextInt(2) == 0) {
                AmbienceParticles.add(level, ParticleTypes.SMOKE, x + (random.nextFloat() - random.nextFloat()) * 0.2,
                        y + 0.7, z + (random.nextFloat() - random.nextFloat()) * 0.2, 0, 0.02, 0);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(TAG_BURN, burnTime);
        tag.putInt(TAG_BURN_MAX, maxBurnTime);
        if (burningItem != Items.AIR) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(burningItem);
            if (id != null) {
                tag.putString(TAG_BURN_ITEM, id.toString());
            }
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // 授权表（LEGACY_TAG_GRANTS）不再读：存盘时整份重写，旧键自然消失
        if (tag.contains(LEGACY_TAG_BURNING, Tag.TAG_COMPOUND)) {
            // 旧存档正烧着场景里的某株植物：那株植物没被消耗、还在原地，这次燃烧作废（不白给剩下的 MRU）
            burnTime = 0;
            maxBurnTime = 0;
            burningItem = Items.AIR;
            return;
        }
        burnTime = Math.max(0, tag.getInt(TAG_BURN));
        maxBurnTime = Math.max(0, tag.getInt(TAG_BURN_MAX));
        Item item = Items.AIR;
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(TAG_BURN_ITEM));
        if (burnTime > 0 && id != null) {
            Item found = BuiltInRegistries.ITEM.get(id);
            if (found != null) {
                item = found;
            }
        }
        burningItem = item;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new NaturalFurnaceMenu(id, inventory, this);
    }
}
