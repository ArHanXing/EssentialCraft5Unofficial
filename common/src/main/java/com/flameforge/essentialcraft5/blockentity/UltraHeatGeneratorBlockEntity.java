package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.ambience.AmbienceParticles;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.UltraHeatGeneratorMenu;
import com.flameforge.essentialcraft5.registry.ECMaterials;
import com.flameforge.essentialcraft5.registry.ECUltraGenerators;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.CommonHooks;
import org.jetbrains.annotations.Nullable;

/**
 * 终极热力产能器。对应原作 TileUltraHeatGenerator（方块 BlockUltraHeatGenerator，注册名 ultraHeatGen；界面数值见原作 GuiMRUGenerated 的
 * "ultraHeatGenerator" 分支）。
 * <p>
 * 像热力产能器一样烧原版燃料，但多了一个只升不降的<b>温度</b>：燃烧期间每刻
 * <ol>
 *   <li>按东南西北相隔一格的四个方块算热源系数 mf（规则和热力产能器同一份：{@link HeatGeneratorBlockEntity#heatFactor}）；</li>
 *   <li>按当前温度算升温倍率 s 和这一刻烧掉的燃烧时间（{@link #step}）：
 *       温度 &lt; 1000 时 s = 0.1 + 0.0009 × 温度、烧掉 25 + (s − 0.1) × 80 / 3；1000 ~ 10000 时 s = 1、烧掉 1；
 *       &gt; 10000 时 s = 0.001 + 9990 / 温度、烧掉 1；</li>
 *   <li>温度 += mf × s；</li>
 *   <li>按升温后的温度出 MRU：&lt; 1000 时 温度 × 0.01，1000 ~ 10000 时 2 + 温度 × 0.008，&gt; 10000 时 72 + 温度 × 0.001，
 *       不到 1 不出、取整（产量里没有 mf：热源只管升温快慢，热起来以后四周拆空了也照样产，只是不再升温）。</li>
 * </ol>
 * 刚点火的一段时间几乎不出 MRU、燃料烧得很快（四面岩浆烧煤：第 876 刻开始出 1 MRU/t，约 65 块煤热到 1000 度）。
 * 温度存在方块实体里，拆掉就归零。每开始烧一个燃料，副产物槽多 1 个魔力炉渣（满了就不出，燃料照烧）；
 * 存满了不再点新燃料，正在烧的照常烧完（温度照升，多出来的 MRU 丢掉）；有红石信号时整台停住（温度、燃烧时间都不变，也不冒火）。
 * <p>
 * 温度照原作不封顶（原作研究书把「热度没有上限」当卖点写出来了）；配置 {@code max_heat} 大于 0 时按它封顶
 * （只截参与计算的温度，见 {@link #getEffectiveHeat}，存着的不削，上限调回去温度原样回来）。
 * 只读四格方块状态、只在自己格子里烧燃料，不碰世界里的任何东西，所以不用主人规则。
 * <p>
 * 与原作不同之处：
 * <ul>
 *   <li>燃烧时间扣成负数时（原作 int 截断后可能小于 0，界面火苗溢出）归 0，再按原作的条件续燃料。</li>
 *   <li>岩浆桶这类有容器的燃料还一个空桶（原作判断写在扣数量之前、永远不成立，桶直接没了）；燃料槽只收能烧的东西，
 *       剩在里面的空桶对外算输出槽（同热力产能器）。</li>
 *   <li>容量 10 万做成真生效的配置（原作构造器写死通用产能器的 10 倍，配置项 MaxMRU 读了没用）；平衡值范围 [−1, 2]
 *       （原作把 setMaxValue 笔误成第二次 setMinValue）；平衡值放下时随机一次并存盘（见 {@link RandomBalanceBlockEntity}）。</li>
 *   <li>读档时温度不是有限数（NaN、无穷）或小于 0 的归 0（原作不校验：小于 −1041 时燃料越烧越多，NaN 时卡死；只有改 NBT 才会出现）。</li>
 *   <li>界面上的产量和温度由服务端算好随菜单同步（原作界面自己按另一套式子算：中段按温度 ÷ 124 少报约 2，高段按 80 + 温度 ÷ 1000 多报 8，
 *       还每帧读四格方块）。</li>
 *   <li>粒子只在燃烧时冒、换成原版粒子、每刻 1~2 团（原作不管烧不烧每刻 13 团）。</li>
 * </ul>
 */
public class UltraHeatGeneratorBlockEntity extends RandomBalanceBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.DoubleValue balance;
        public static ModConfigSpec.IntValue maxHeat;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("ultra_heat_generator");
            maxMRU = builder.comment("MRU capacity (the original hard-coded 10 times the generic generator capacity).",
                            "MRU 容量（原作写死通用产能器的 10 倍）")
                    .defineInRange("max_mru", ECConfig.GENERATOR_MAX_MRU * 10, 1, Integer.MAX_VALUE);
            balance = builder.comment("Balance of the MRU produced. -1 = random in [0, 2), rolled once when the generator is placed.",
                            "产出 MRU 的平衡值。-1 表示放下时在 [0, 2) 里随机一次（冰冻、混沌 MRU 的来源，别轻易改）")
                    .defineInRange("balance", RANDOM, -1D, 2D);
            maxHeat = builder.comment("Highest heat (degrees) the generator can reach. 0 = no limit, as in the original.",
                            "Lowering it caps output at once; stored heat is kept and comes back if the limit is raised.",
                            "温度上限（度）；0 表示不封顶（同原作）。调低后产量立刻按上限算，存着的温度不丢，上限调回去就恢复")
                    .defineInRange("max_heat", 0, 0, Integer.MAX_VALUE);
            builder.pop();
        }
    }

    public static final int SLOT_FUEL = 0;
    public static final int SLOT_SLAG = 1;

    private static final String TAG_BURN = "burn";
    private static final String TAG_BURN_MAX = "burn_max";
    private static final String TAG_HEAT = "heat";

    private int burnTime;
    private int maxBurnTime;
    private double heat;
    private int generation;
    private boolean syncedBurning;
    @Nullable
    private Integer maxHeatOverride;

    public UltraHeatGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ECUltraGenerators.ULTRA_HEAT_GENERATOR_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), 2);
    }

    public record Step(double heat, double burnCost, int generation) {

        /**
         * 扣掉这一刻的燃烧时间。原作写的是 int 字段的复合赋值 {@code currentBurnTime -= cost}，
         * 等于 {@code (int) (burnTime - cost)}：向零截断，带小数时实际多扣一刻（1600 − 48.976 → 1551）。
         */
        public int burnAfter(int burnTime) {
            return (int) (burnTime - burnCost);
        }
    }

    // 原作 update 里 currentBurnTime > 0 那一段，运算顺序照抄
    public static Step step(double heat, double heatFactor, double maxHeat) {
        double scale;
        double cost;
        if (heat < 1000D) {
            scale = 0.1D + heat * 0.0009D;
            cost = (scale - 0.1D) * 80 / 3 + 25;
        } else if (heat > 10000D) {
            scale = 0.001D + 9990 / heat;
            cost = 1D;
        } else {
            scale = 1D;
            cost = 1D;
        }
        double next = heat + heatFactor * scale;
        if (maxHeat > 0D && next > maxHeat) {
            next = maxHeat;
        }
        return new Step(next, cost, generation(next));
    }

    public static int generation(double heat) {
        double generated;
        if (heat < 1000D) {
            generated = heat * 0.01D;
        } else if (heat > 10000D) {
            generated = 72D + heat * 0.001D;
        } else {
            generated = 2D + heat * 0.008D;
        }
        return generated >= 1D ? (int) generated : 0;
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return slot == SLOT_FUEL && HeatGeneratorBlockEntity.isFuel(stack);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    @Override
    protected boolean hasBoundGemSlot() {
        return false;
    }

    @Override
    protected boolean isOutputSlot(int slot) {
        if (slot == SLOT_SLAG) {
            return true;
        }
        ItemStack fuel = inventory.getStackInSlot(SLOT_FUEL);
        return slot == SLOT_FUEL && !fuel.isEmpty() && !HeatGeneratorBlockEntity.isFuel(fuel);
    }

    public int maxHeat() {
        return maxHeatOverride != null ? maxHeatOverride : ECConfig.get(Config.maxHeat);
    }

    // 配置了上限时只截参与计算的温度，存着的不改：服主试配置时不会丢掉玩家烧了几天的积累
    public double getEffectiveHeat() {
        return effectiveHeat(maxHeat());
    }

    private double effectiveHeat(int cap) {
        return cap > 0 ? Math.min(heat, cap) : heat;
    }

    @Override
    protected void serverTick() {
        applyBalance(ECConfig.get(Config.balance));
        if (level == null) {
            return;
        }
        int cap = maxHeat();
        if (!neighborPowered()) {
            if (burnTime > 0) {
                // 上限调低以后存值可能高过上限：按上限算这一刻，存值不动（上限调回去温度原样回来）
                Step step = step(effectiveHeat(cap), HeatGeneratorBlockEntity.heatFactor(level, worldPosition), cap);
                if (cap <= 0 || heat <= cap) {
                    heat = step.heat();
                }
                burnTime = Math.max(0, step.burnAfter(burnTime));
                if (step.generation() >= 1) {
                    mru.addMRU(step.generation(), true);
                }
                level.blockEntityChanged(worldPosition);
            }
            ItemStack fuel = inventory.getStackInSlot(SLOT_FUEL);
            if (burnTime == 0 && !fuel.isEmpty() && mru.getMRU() < mru.getMaxMRU()) {
                int time = fuel.getBurnTime(null);
                if (time > 0) {
                    burnTime = time;
                    maxBurnTime = time;
                    addSlag();
                    consumeFuel(fuel);
                }
            }
        }
        generation = generation(effectiveHeat(cap));
        boolean burning = burnTime > 0;
        if (burning != syncedBurning) {
            syncedBurning = burning;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private void addSlag() {
        Item slag = ECMaterials.MAGICAL_SLAG.get();
        ItemStack out = inventory.getStackInSlot(SLOT_SLAG);
        if (out.isEmpty()) {
            inventory.setStackInSlot(SLOT_SLAG, new ItemStack(slag));
        } else if (out.is(slag) && out.getCount() < Math.min(out.getMaxStackSize(), inventory.getSlotLimit(SLOT_SLAG))) {
            // 不能用 insertItem：它按槽位规则判断，而 1 号槽不接受任何东西
            inventory.setStackInSlot(SLOT_SLAG, out.copyWithCount(out.getCount() + 1));
        }
    }

    private void consumeFuel(ItemStack fuel) {
        ItemStack remainder = fuel.getCraftingRemainingItem();
        inventory.extractItem(SLOT_FUEL, 1, false);
        if (remainder.isEmpty() || level == null) {
            return;
        }
        if (inventory.getStackInSlot(SLOT_FUEL).isEmpty()) {
            inventory.setStackInSlot(SLOT_FUEL, remainder);
        } else {
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, remainder);
        }
    }

    public int getBurnTime() {
        return burnTime;
    }

    public int getMaxBurnTime() {
        return maxBurnTime;
    }

    public double getHeat() {
        return heat;
    }

    public int getDisplayHeat() {
        return (int) getEffectiveHeat();
    }

    public int getGeneration() {
        return generation;
    }

    public void setHeatForTest(double value) {
        heat = sanitizeHeat(value);
        generation = generation(getEffectiveHeat());
        setChanged();
    }

    public void setMaxHeatForTest(@Nullable Integer value) {
        maxHeatOverride = value;
    }

    private static double sanitizeHeat(double value) {
        return Double.isFinite(value) && value > 0D ? value : 0D;
    }

    public boolean showsFlames() {
        return level != null && burnTime > 0 && !neighborPowered();
    }

    // 红石要在客户端自己判断：服务端有信号时冻住燃烧时间，在烧状态不翻转就不发更新。
    // 比较器供电时客户端拿不到输出强度，看不出有信号，同终极自然熔炉和原作。
    @Override
    protected void clientTick() {
        if (!showsFlames()) {
            return;
        }
        RandomSource random = level.random;
        double x = worldPosition.getX();
        double y = worldPosition.getY();
        double z = worldPosition.getZ();
        double cornerX = random.nextBoolean() ? 0.05D : 0.95D;
        double cornerZ = random.nextBoolean() ? 0.05D : 0.95D;
        AmbienceParticles.add(level, ParticleTypes.FLAME, x + cornerX, y + 1.2D, z + cornerZ, 0, 0.01D, 0);
        if (random.nextInt(4) == 0) {
            AmbienceParticles.add(level, ParticleTypes.FLAME, x + 0.5D, y + 0.5D, z + 0.5D, 0, 0.1D, 0);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(TAG_BURN, burnTime);
        tag.putInt(TAG_BURN_MAX, maxBurnTime);
        tag.putDouble(TAG_HEAT, heat);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        burnTime = Math.max(0, tag.getInt(TAG_BURN));
        maxBurnTime = Math.max(0, tag.getInt(TAG_BURN_MAX));
        // 高过上限的照原样读回，不削（只在计算时截，见 getEffectiveHeat）
        heat = sanitizeHeat(tag.getDouble(TAG_HEAT));
        generation = generation(getEffectiveHeat());
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new UltraHeatGeneratorMenu(id, inventory, this);
    }
}
