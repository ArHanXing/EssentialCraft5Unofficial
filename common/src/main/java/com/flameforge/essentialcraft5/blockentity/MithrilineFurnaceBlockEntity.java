package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.ambience.AmbienceParticles;
import com.flameforge.essentialcraft5.ambience.MachineAmbience;
import com.flameforge.essentialcraft5.ambience.MachineAmbiences;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.espe.ESPEAccess;
import com.flameforge.essentialcraft5.espe.ESPEStorage;
import com.flameforge.essentialcraft5.espe.ESPETransfer;
import com.flameforge.essentialcraft5.menu.MachineData;
import com.flameforge.essentialcraft5.menu.MithrilineFurnaceMenu;
import com.flameforge.essentialcraft5.recipe.MithrilineFurnaceRecipe;
import com.flameforge.essentialcraft5.registry.ECMithriline;
import com.flameforge.essentialcraft5.structure.StructureCache;
import com.flameforge.essentialcraft5.structure.StructurePattern;
import com.flameforge.essentialcraft5.structure.StructureResult;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

// 换了配方进度清零：原作进度不记配方，界面里对调一下就带到新配方上；ESPE 对外只收不给，原作谁都能抽走。
// 结构至多每 20 tick 重算一次，区块没加载时保留上次的结果；ESPE 源也每 20 tick 重找，平时只查这几格。
// 漏斗只能塞对得上配方的东西：原作什么都收，转化不了的会把输入格堵住。
public class MithrilineFurnaceBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.DoubleValue maxESPE;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("mithriline_furnace");
            // 上限按界面同步能表示的范围（MachineData 的 ESPE 是 ×100 定点放进 int，约 2147 万）；再大界面上的数字和 ESPE 球都会算错
            maxESPE = builder.defineInRange("max_espe", 10000D, 1D, MachineData.MAX_SYNCED_ESPE);
            builder.pop();
        }
    }

    // 字色：红色要玩家处理，黄色是暂时条件不够，绿色在做，白色没事做
    public enum Status {
        INCOMPLETE(0xFF0000),
        UNLOADED(0xFFFF00),
        IDLE(0xFFFFFF),
        NO_RECIPE(0xFFFFFF),
        NEED_MORE(0xFFFF00),
        OUTPUT_FULL(0xFF0000),
        NO_ESPE(0xFFFF00),
        WORKING(0x00FF00);

        private static final Status[] VALUES = values();

        public final int color;

        Status(int color) {
            this.color = color;
        }

        public MutableComponent label() {
            return Component.translatable("gui.essentialcraft5.mithriline_furnace." + name().toLowerCase(Locale.ROOT));
        }

        public static Status byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : IDLE;
        }
    }

    public static final int SLOT_INPUT = 0;
    public static final int SLOT_OUTPUT = 1;
    public static final int SLOTS = 2;

    public static final String TAG_PROGRESS = "progress";
    public static final String TAG_RECIPE = "recipe";

    public static final int ESPE_TIER = 0;

    // 原作 possiblePowerSources，顺序照抄，抽的时候按这个顺序；和 FURNACE_PILLAR 是同一组格子，GameTest 核对
    public static final List<Vec3i> SOURCES = List.of(
            new Vec3i(0, 1, 0),
            new Vec3i(1, 0, 1), new Vec3i(-1, 0, 1), new Vec3i(1, 0, -1), new Vec3i(-1, 0, -1),
            new Vec3i(2, 1, 0), new Vec3i(-2, 1, 0), new Vec3i(0, 1, 2), new Vec3i(0, 1, -2),
            new Vec3i(2, 2, 2), new Vec3i(-2, 2, 2), new Vec3i(2, 2, -2), new Vec3i(-2, 2, -2));

    public static final int SOURCE_REFRESH_INTERVAL = StructureCache.MIN_INTERVAL;
    public static final double AWARD_RADIUS = 16D;
    public static final ResourceLocation ADVANCEMENT = EssentialCraft5.id("main/mithriline_furnace");
    // 进度 JSON 里的条件是 minecraft:impossible，只能由这里发
    public static final String ADVANCEMENT_CRITERION = "formed";

    /** 浮点累加的容差：进度差这么一点也算够了（免得 59.99999999 再等一 tick） */
    private static final double EPSILON = 1.0E-6D;
    /** 粒子颜色：原作水晶柱上的 REDSTONE 粒子传了 (-1, 1, 0)，就是纯绿 */
    private static final DustParticleOptions GREEN_DUST = new DustParticleOptions(new Vector3f(0.1F, 1F, 0.1F), 1F);

    private final StructureCache structure = new StructureCache(ECMithriline.FURNACE_STRUCTURE);

    private double progress;
    @Nullable
    private ResourceLocation progressRecipe;

    private Status status = Status.IDLE;
    @Nullable
    private RecipeHolder<MithrilineFurnaceRecipe> displayRecipe;

    private final List<BlockPos> sources = new ArrayList<>();
    private int sourceRefresh;

    @Nullable
    private RecipeManager seenRecipes;
    private ItemStack seenStack = ItemStack.EMPTY;
    @Nullable
    private Object seenTag;
    private boolean seenEmpty = true;
    @Nullable
    private RecipeHolder<MithrilineFurnaceRecipe> cachedRecipe;

    public MithrilineFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(ECMithriline.MITHRILINE_FURNACE_BE.get(), pos, state, () -> 0, SLOTS, () -> ECConfig.get(Config.maxESPE), ESPE_TIER);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return slot == SLOT_INPUT;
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
        return slot == SLOT_OUTPUT;
    }

    // 输入格堵满以后漏斗每 tick 都重试（塞不进不进冷却），所以先做便宜的判断：
    // 已有东西时不是同一种或已经堆满就直接拒绝，同一种用缓存的配方，只有输入格空着时才查全表
    @Override
    protected boolean canAutomationInsert(int slot, ItemStack stack) {
        if (slot != SLOT_INPUT || level == null) {
            return false;
        }
        ItemStack current = inventory.getStackInSlot(SLOT_INPUT);
        if (!current.isEmpty()) {
            if (!ItemStack.isSameItemSameComponents(current, stack)
                    || current.getCount() >= Math.min(current.getMaxStackSize(), inventory.getSlotLimit(SLOT_INPUT))) {
                return false;
            }
            return refreshRecipe() != null;
        }
        return findHolder(level.getRecipeManager(), stack) != null;
    }

    @Override
    protected ESPEAccess espeAccess(@Nullable Direction side) {
        return ESPEAccess.INSERT;
    }

    public StructureCache structure() {
        return structure;
    }

    // 原作按注册顺序取第一条；配方表没有稳定顺序，几条都对得上时按配方 ID 取第一条，至少每次结果一样
    @Nullable
    public static RecipeHolder<MithrilineFurnaceRecipe> findHolder(RecipeManager recipes, ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        return recipes.getAllRecipesFor(ECMithriline.MITHRILINE_FURNACE_TYPE.get()).stream()
                .filter(holder -> holder.value().getInput().test(stack))
                .min(Comparator.comparing(RecipeHolder::id))
                .orElse(null);
    }

    @Override
    protected void serverTick() {
        if (level == null) {
            return;
        }
        boolean wasFormed = structure.formed();
        structure.check(level, worldPosition, Direction.NORTH);
        boolean formed = structure.formed();
        if (formed != wasFormed) {
            // 客户端靠这个冒粒子（getUpdateTag 里带着结构结果）
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            sourceRefresh = 0;
            if (formed) {
                awardNearby();
            }
        }
        RecipeHolder<MithrilineFurnaceRecipe> recipe = refreshRecipe();
        displayRecipe = recipe;
        if (!formed) {
            status = structure.lastKnown() == StructureResult.MISMATCH ? Status.INCOMPLETE : Status.UNLOADED;
            return;
        }
        pullESPE();
        process(recipe);
    }

    private void pullESPE() {
        if (--sourceRefresh <= 0) {
            sourceRefresh = SOURCE_REFRESH_INTERVAL;
            sources.clear();
            for (Vec3i offset : SOURCES) {
                BlockPos pos = worldPosition.offset(offset);
                if (ESPETransfer.loadedHandler(level, pos, ESPETransfer.sideFacing(pos, worldPosition)) != null) {
                    sources.add(pos);
                }
            }
        }
        ESPEStorage storage = getESPEStorage();
        for (BlockPos source : sources) {
            if (storage.getESPE() >= storage.getMaxESPE()) {
                break;
            }
            ESPETransfer.pull(level, worldPosition, storage, source);
        }
    }

    private void process(@Nullable RecipeHolder<MithrilineFurnaceRecipe> holder) {
        ItemStack input = inventory.getStackInSlot(SLOT_INPUT);
        if (input.isEmpty() || holder == null) {
            setProgress(0D, null);
            status = input.isEmpty() ? Status.IDLE : Status.NO_RECIPE;
            return;
        }
        MithrilineFurnaceRecipe recipe = holder.value();
        // 原作：数量不够时进度清零
        if (input.getCount() < recipe.getCount()) {
            setProgress(0D, null);
            status = Status.NEED_MORE;
            return;
        }
        if (!holder.id().equals(progressRecipe)) {
            // 修原作 bug：换了配方，旧配方的进度不能带过去
            setProgress(0D, holder.id());
        }
        if (!canOutput(recipe.getResult())) {
            status = Status.OUTPUT_FULL;
            return;
        }
        double required = recipe.getEspe();
        double got = required - progress > 0 ? getESPEStorage().extractESPE(required - progress, true) : 0D;
        double next = progress + got;
        if (next >= required - EPSILON) {
            craft(recipe);
            setProgress(0D, null);
            status = Status.WORKING;
        } else {
            setProgress(next, holder.id());
            status = got > 0 ? Status.WORKING : Status.NO_ESPE;
        }
    }

    @Nullable
    private RecipeHolder<MithrilineFurnaceRecipe> refreshRecipe() {
        RecipeManager recipes = level.getRecipeManager();
        ItemStack stack = inventory.getStackInSlot(SLOT_INPUT);
        // 引用变了是换了一堆；NBT 引用变了是物品被改了；原地 shrink 到 0 引用不变，要单独看是否为空
        if (recipes != seenRecipes || stack != seenStack || StackData.identity(stack) != seenTag || stack.isEmpty() != seenEmpty) {
            seenRecipes = recipes;
            seenStack = stack;
            seenTag = StackData.identity(stack);
            seenEmpty = stack.isEmpty();
            cachedRecipe = findHolder(recipes, stack);
        }
        return cachedRecipe;
    }

    private boolean canOutput(ItemStack result) {
        if (result.isEmpty()) {
            return false;
        }
        int limit = Math.min(inventory.getSlotLimit(SLOT_OUTPUT), result.getMaxStackSize());
        ItemStack out = inventory.getStackInSlot(SLOT_OUTPUT);
        if (out.isEmpty()) {
            return result.getCount() <= limit;
        }
        return ItemStack.isSameItemSameComponents(out, result) && out.getCount() + result.getCount() <= limit;
    }

    private void craft(MithrilineFurnaceRecipe recipe) {
        ItemStack input = inventory.getStackInSlot(SLOT_INPUT);
        ItemStack result = recipe.assemble(new SimpleContainer(input), level.registryAccess());
        ItemStack out = inventory.getStackInSlot(SLOT_OUTPUT);
        // 用 setStackInSlot 写回（不原地 grow），ItemStackHandler 才知道变了：存盘、客户端同步都靠它
        inventory.setStackInSlot(SLOT_OUTPUT, out.isEmpty() ? result : out.copyWithCount(out.getCount() + result.getCount()));
        inventory.extractItem(SLOT_INPUT, recipe.getCount(), false);
    }

    private void setProgress(double value, @Nullable ResourceLocation recipe) {
        if (value != progress || (recipe == null ? progressRecipe != null : !recipe.equals(progressRecipe))) {
            progress = value;
            progressRecipe = recipe;
            level.blockEntityChanged(worldPosition);
        }
    }

    private void awardNearby() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        Vec3 center = Vec3.atCenterOf(worldPosition);
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(center) <= AWARD_RADIUS * AWARD_RADIUS) {
                award(player);
            }
        }
    }

    /** 发进度（进度文件不存在时什么都不做，整合包删了它也不报错） */
    public static void award(ServerPlayer player) {
        AdvancementHolder advancement = player.server.getAdvancements().get(ADVANCEMENT);
        if (advancement != null) {
            player.getAdvancements().award(advancement, ADVANCEMENT_CRITERION);
        }
    }

    @Override
    protected void clientTick() {
        if (level == null || !structure.formed()) {
            return;
        }
        RandomSource random = level.random;
        for (int i = 0; i < 2; i++) {
            AmbienceParticles.add(level, GREEN_DUST,
                    worldPosition.getX() + 0.5D + (random.nextDouble() - 0.5D) * 0.8D,
                    worldPosition.getY() + 0.2D + random.nextDouble() * 0.6D,
                    worldPosition.getZ() + 0.5D + (random.nextDouble() - 0.5D) * 0.8D,
                    0D, 0.01D, 0D);
        }
        if (innerRotation % 5 != 0) {
            return;
        }
        long movement = level.getGameTime() % 60;
        double bob = (movement > 30 ? 60 - movement : movement) / 30D;
        for (Vec3i offset : SOURCES) {
            BlockPos pos = worldPosition.offset(offset);
            if (level.getBlockEntity(pos) instanceof MithrilineCrystalPillarBlockEntity) {
                AmbienceParticles.add(level, GREEN_DUST, pos.getX() + 0.5D, pos.getY() + bob, pos.getZ() + 0.5D, 0D, 0D, 0D);
                AmbienceParticles.add(level, GREEN_DUST, pos.getX() + 0.5D, pos.getY() + 2D + bob, pos.getZ() + 0.5D, 0D, 0D, 0D);
            }
        }
    }

    public double getProgress() {
        return progress;
    }

    @Nullable
    public ResourceLocation getProgressRecipe() {
        return progressRecipe;
    }

    // 只配它所属的配方：换了原料以后存着的还是旧配方的进度
    public double getDisplayProgress() {
        return displayRecipe != null && displayRecipe.id().equals(progressRecipe) ? progress : 0D;
    }

    public double getDisplayRequired() {
        return displayRecipe == null ? 0D : displayRecipe.value().getEspe();
    }

    public int getDisplayCount() {
        return displayRecipe == null ? 0 : displayRecipe.value().getCount();
    }

    @Nullable
    public MithrilineFurnaceRecipe getDisplayRecipe() {
        return displayRecipe == null ? null : displayRecipe.value();
    }

    public Status getStatus() {
        return status;
    }

    public int getSourceCount() {
        return sources.size();
    }

    @Nullable
    public BlockPos getMismatchOffset() {
        StructurePattern.Mismatch mismatch = structure.mismatch();
        return mismatch == null ? null : mismatch.offset();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        structure.save(tag);
        if (progressRecipe != null && progress > 0) {
            tag.putDouble(TAG_PROGRESS, progress);
            tag.putString(TAG_RECIPE, progressRecipe.toString());
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        structure.load(tag);
        // 配方 ID 读回来先不解析：第一次 tick 选出的配方还是它，进度就接着算；换了（数据包删改）就清零
        ResourceLocation recipe = tag.contains(TAG_RECIPE, Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString(TAG_RECIPE)) : null;
        double value = tag.getDouble(TAG_PROGRESS);
        progress = recipe != null && Double.isFinite(value) && value > 0 ? value : 0D;
        progressRecipe = progress > 0 ? recipe : null;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        // 结构完整时打开界面也发进度：结构成形那一刻玩家可能不在附近
        if (structure.formed() && player instanceof ServerPlayer serverPlayer) {
            award(serverPlayer);
        }
        return new MithrilineFurnaceMenu(id, inventory, this);
    }

    @Override
    protected boolean ambientWorking() {
        return status == Status.WORKING;
    }

    @Override
    protected MachineAmbience.Profile ambience() {
        return MachineAmbiences.MITHRILINE;
    }
}
