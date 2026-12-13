package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.ambience.AmbienceParticles;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.UltraNaturalFurnaceMenu;
import com.flameforge.essentialcraft5.registry.ECTags;
import com.flameforge.essentialcraft5.registry.ECUltraGenerators;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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

import java.util.EnumMap;
import java.util.Map;

// 默认数值照原作：花 600 刻 × 60、树叶 300 × 70、草 100 × 20、原木 2400 × 100；几类都对得上时同原作以最后一类为准，高花在原作就落在草档。
// 机器不自动挖方块、放方块，所以不再烧周围 ±16 格的林子、不种树苗，只烧放进格子里的物品。
// 原作四类数值写死、配置读了不用；这里配置真生效，刻数或产量配成 0 时那一类放不进来。每刻产量在点燃时记下。
// 容量 1 万：原作注册时 setupConfig 把静态的 10 万覆盖成了通用产能器容量。
public class UltraNaturalFurnaceBlockEntity extends RandomBalanceBlockEntity {

    public static final TagKey<Block> FLOWERS = ECTags.modBlock("ultra_natural_furnace_flowers");
    public static final TagKey<Block> LEAVES = ECTags.modBlock("ultra_natural_furnace_leaves");
    public static final TagKey<Block> GRASS = ECTags.modBlock("ultra_natural_furnace_grass");
    public static final TagKey<Block> LOGS = ECTags.modBlock("ultra_natural_furnace_logs");

    // 声明顺序就是原作的判断顺序，后面的覆盖前面的
    public enum Category {
        FLOWER,
        LEAVES,
        GRASS,
        LOG;

        public TagKey<Block> tag() {
            return switch (this) {
                case FLOWER -> FLOWERS;
                case LEAVES -> UltraNaturalFurnaceBlockEntity.LEAVES;
                case GRASS -> UltraNaturalFurnaceBlockEntity.GRASS;
                case LOG -> LOGS;
            };
        }

        public int ticks() {
            int[] override = TEST_OVERRIDES.get(this);
            if (override != null) {
                return override[0];
            }
            return ECConfig.get(switch (this) {
                case FLOWER -> Config.flowerTicks;
                case LEAVES -> Config.leavesTicks;
                case GRASS -> Config.grassTicks;
                case LOG -> Config.logTicks;
            });
        }

        public int mruPerTick() {
            int[] override = TEST_OVERRIDES.get(this);
            if (override != null) {
                return override[1];
            }
            return ECConfig.get(switch (this) {
                case FLOWER -> Config.flowerMRU;
                case LEAVES -> Config.leavesMRU;
                case GRASS -> Config.grassMRU;
                case LOG -> Config.logMRU;
            });
        }

        public boolean enabled() {
            return ticks() > 0 && mruPerTick() > 0;
        }
    }

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.DoubleValue balance;
        public static ModConfigSpec.IntValue flowerTicks;
        public static ModConfigSpec.IntValue flowerMRU;
        public static ModConfigSpec.IntValue leavesTicks;
        public static ModConfigSpec.IntValue leavesMRU;
        public static ModConfigSpec.IntValue grassTicks;
        public static ModConfigSpec.IntValue grassMRU;
        public static ModConfigSpec.IntValue logTicks;
        public static ModConfigSpec.IntValue logMRU;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("ultra_natural_furnace");
            maxMRU = builder.defineInRange("max_mru", ECConfig.GENERATOR_MAX_MRU, 1, Integer.MAX_VALUE);
            balance = builder.comment("Balance of the MRU produced. -1 = random in [0, 2), rolled once when the furnace is placed.",
                            "产出 MRU 的平衡值。-1 表示放下时在 [0, 2) 里随机一次（冰冻、混沌 MRU 的来源，别轻易改）")
                    .defineInRange("balance", RANDOM, -1D, 2D);
            flowerTicks = ticks(builder, "flower", "flower", "一朵花", 600);
            flowerMRU = mru(builder, "flower", "a flower", "花", 60);
            leavesTicks = ticks(builder, "leaves", "leaf block", "一块树叶", 300);
            leavesMRU = mru(builder, "leaves", "leaves", "树叶", 70);
            grassTicks = ticks(builder, "grass", "grass (or tall flower)", "一丛草（高花算草）", 100);
            grassMRU = mru(builder, "grass", "grass", "草", 20);
            logTicks = ticks(builder, "log", "log", "一根原木", 2400);
            logMRU = mru(builder, "log", "a log", "原木", 100);
            builder.pop();
        }

        private static ModConfigSpec.IntValue ticks(ModConfigSpec.Builder builder, String key, String en, String zh, int value) {
            return builder.comment("Ticks one " + en + " burns. 0 = not accepted.", zh + "烧多少 tick；0 表示不收这一类")
                    .defineInRange("ticks_" + key, value, 0, 1_000_000);
        }

        private static ModConfigSpec.IntValue mru(ModConfigSpec.Builder builder, String key, String en, String zh, int value) {
            return builder.comment("MRU per tick while burning " + en + ". 0 = not accepted.", "烧" + zh + "时每 tick 的产量；0 表示不收这一类")
                    .defineInRange("mru_" + key, value, 0, 1_000_000);
        }
    }

    // 只许在同一段同步代码里设、测、清掉，免得影响同时在跑的别的测试
    private static final Map<Category, int[]> TEST_OVERRIDES = new EnumMap<>(Category.class);

    public static final int SLOT_PLANT = 0;

    private static final String TAG_BURN = "burn";
    private static final String TAG_BURN_MAX = "burn_max";
    private static final String TAG_BURN_MRU = "burn_mru";
    private static final String TAG_BURN_ITEM = "burn_item";

    private int burnTime;
    private int maxBurnTime;
    private int burnMRU;
    private Item burningItem = Items.AIR;
    private boolean syncedBurning;

    public UltraNaturalFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(ECUltraGenerators.ULTRA_NATURAL_FURNACE_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), 1);
    }

    public static void setTestOverride(Category category, int ticks, int mruPerTick) {
        TEST_OVERRIDES.put(category, new int[]{ticks, mruPerTick});
    }

    public static void clearTestOverrides() {
        TEST_OVERRIDES.clear();
    }

    public static @Nullable Category resolve(boolean flower, boolean leaves, boolean grass, boolean log) {
        Category category = null;
        if (flower) {
            category = Category.FLOWER;
        }
        if (leaves) {
            category = Category.LEAVES;
        }
        if (grass) {
            category = Category.GRASS;
        }
        if (log) {
            category = Category.LOG;
        }
        return category;
    }

    public static @Nullable Category categoryOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        Block block = Block.byItem(stack.getItem());
        if (block == Blocks.AIR) {
            return null;
        }
        BlockState state = block.defaultBlockState();
        Category category = resolve(state.is(FLOWERS), state.is(LEAVES), state.is(GRASS), state.is(LOGS));
        return category != null && category.enabled() ? category : null;
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return slot == SLOT_PLANT && categoryOf(stack) != null;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    /** 唯一的格子放要烧的东西，不是绑定宝石槽（产能器不拉 MRU） */
    @Override
    protected boolean hasBoundGemSlot() {
        return false;
    }

    // 渲染用不到格子里的东西，物品栏只走菜单同步给开着界面的人，燃烧状态单独发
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
                mru.addMRU(burnMRU, true);
                if (burnTime == 0) {
                    burningItem = Items.AIR;
                    burnMRU = 0;
                }
                level.blockEntityChanged(worldPosition);
            }
            if (burnTime == 0 && mru.getMRU() < mru.getMaxMRU()) {
                ItemStack plant = inventory.getStackInSlot(SLOT_PLANT);
                Category category = categoryOf(plant);
                if (category != null) {
                    burningItem = plant.getItem();
                    burnTime = category.ticks();
                    maxBurnTime = burnTime;
                    burnMRU = category.mruPerTick();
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

    public int getBurnMRU() {
        return burnMRU;
    }

    public int getBurningItemId() {
        return Item.getId(burningItem);
    }

    public Item getBurningItem() {
        return burningItem;
    }

    // 原作每刻机器上两团火十团烟，烧完一株放 600 团烟，这里换成原版粒子并大幅减量；
    // 东西现在在机器里烧，那团火挪到机器顶上。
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
        tag.putInt(TAG_BURN_MRU, burnMRU);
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
        burnTime = Math.max(0, tag.getInt(TAG_BURN));
        maxBurnTime = Math.max(0, tag.getInt(TAG_BURN_MAX));
        burnMRU = burnTime > 0 ? Math.max(0, tag.getInt(TAG_BURN_MRU)) : 0;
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
        return new UltraNaturalFurnaceMenu(id, inventory, this);
    }
}
