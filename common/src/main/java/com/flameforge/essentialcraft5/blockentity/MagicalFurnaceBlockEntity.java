package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.advancement.StructureFormedTrigger;
import com.flameforge.essentialcraft5.ambience.MachineAmbience;
import com.flameforge.essentialcraft5.ambience.MachineAmbiences;
import com.flameforge.essentialcraft5.block.RedstonePulse;
import com.flameforge.essentialcraft5.client.render.SpellFx;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.item.BoundGemItem;
import com.flameforge.essentialcraft5.menu.MagicalFurnaceMenu;
import com.flameforge.essentialcraft5.registry.ECMaterials;
import com.flameforge.essentialcraft5.registry.ECVoidMachines;
import com.flameforge.essentialcraft5.structure.StructureCache;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// 不碰指定了别人拾取的、永远捡不起来的掉落物；MRU 半路不够进度冻结、不清零；出口堆满就暂停，不悄悄不出。
// NO_BONUS 标签里的不多出产物：湿海绵 ↔ 海绵、锭 → 粉 → 锭这类一圈能凭空多 30% 的循环。
// 谁都能往别人的熔炉顶上扔东西，配方查询要限额；带自定义数据组件的物品不进共用缓存，按掉落物记查过、没有。
public class MagicalFurnaceBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.IntValue mruUsage;
        public static ModConfigSpec.IntValue ticksRequired;
        public static ModConfigSpec.DoubleValue doubleOutputChance;
        public static ModConfigSpec.DoubleValue doubleSlagChance;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("magical_furnace");
            maxMRU = builder.comment("MRU capacity.", "MRU 容量")
                    .defineInRange("max_mru", ECConfig.DEVICE_MAX_MRU * 10, 1, Integer.MAX_VALUE);
            mruUsage = builder.comment("MRU used per tick while smelting.", "熔炼时每刻用多少 MRU")
                    .defineInRange("mru_usage", 25, 0, Integer.MAX_VALUE);
            ticksRequired = builder.comment("Ticks to smelt one item.", "熔一件要多少刻")
                    .defineInRange("ticks_required", 20, 1, 72_000);
            doubleOutputChance = builder.comment("Chance of one extra result (inputs tagged essentialcraft5:magical_furnace_no_bonus never get it).",
                            "多出一份产物的几率（物品标签 essentialcraft5:magical_furnace_no_bonus 里的输入不会多出）")
                    .defineInRange("double_output_chance", 0.3D, 0D, 1D);
            doubleSlagChance = builder.comment("Chance of one extra magical slag.", "多出一个魔力炉渣的几率")
                    .defineInRange("double_slag_chance", 0.1D, 0D, 1D);
            builder.pop();
        }
    }

    // 按序号同步，只往后加
    public enum Status {
        IDLE(0xFFFFFF),
        INCOMPLETE(0xFF0000),
        POWERED(0xFFFF00),
        NO_MRU(0xFFFF00),
        SMELTING(0x00FF00),
        OUTPUT_FULL(0xFF0000);

        private static final Status[] VALUES = values();

        public final int color;

        Status(int color) {
            this.color = color;
        }

        public MutableComponent label() {
            return Component.translatable("gui.essentialcraft5.magical_furnace." + name().toLowerCase(Locale.ROOT));
        }

        public static Status byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : IDLE;
        }
    }

    public static final int SLOTS = 1;
    public static final int OUTPUT_LIMIT = 8;
    public static final int OUTPUT_RECHECK = 20;
    public static final int MAX_LOOKUPS_PER_TICK = 4;
    private static final int NO_RECIPE_LIMIT = 256;

    // 同原作 x/z ±2、y +2，正好是四台热力产能器的顶上
    public static final BlockPos PRODUCT = new BlockPos(2, 2, 2);
    public static final BlockPos BONUS_PRODUCT = new BlockPos(-2, 2, -2);
    public static final BlockPos SLAG = new BlockPos(2, 2, -2);
    public static final BlockPos BONUS_SLAG = new BlockPos(-2, 2, 2);
    // 同原作 pos.y + 2.15，落在热力产能器顶面稍上
    private static final double DROP_HEIGHT = 0.15D;

    private static final String TAG_PROGRESS = "progress";
    private static final String TAG_SMELTING = "smelting";
    private static final String TAG_FORMED = "formed";

    private final StructureCache structure = new StructureCache(ECVoidMachines.FURNACE_STRUCTURE);

    private int progress;
    private ItemStack smelting = ItemStack.EMPTY;
    private Status status = Status.IDLE;
    private long nextOutputCheck = Long.MIN_VALUE;

    // 各台共用，条目数不超过物品注册数；RecipeManager 换了一个就整张作废
    private static final Map<Item, Optional<SmeltingRecipe>> RECIPE_CACHE = new ConcurrentHashMap<>();
    @Nullable
    private static volatile RecipeManager cacheManager;

    // 合并、setItem 都会换对象，换了就重查
    private final Map<UUID, ItemStack> noRecipe = new HashMap<>();
    @Nullable
    private RecipeManager noRecipeManager;
    private int scanOffset;
    private long lookupTick = Long.MIN_VALUE;
    private int lookupsThisTick;
    private long lookups;

    private boolean formed;

    @Nullable
    private Double testDoubleOutput;
    @Nullable
    private Double testDoubleSlag;
    @Nullable
    private SmeltingRecipe testRecipe;

    public MagicalFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(ECVoidMachines.MAGICAL_FURNACE_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), SLOTS);
    }

    public int mruUsage() {
        return ECConfig.get(Config.mruUsage);
    }

    public int ticksRequired() {
        return ECConfig.get(Config.ticksRequired);
    }

    public double doubleOutputChance() {
        return testDoubleOutput != null ? testDoubleOutput : ECConfig.get(Config.doubleOutputChance);
    }

    public double doubleSlagChance() {
        return testDoubleSlag != null ? testDoubleSlag : ECConfig.get(Config.doubleSlagChance);
    }

    // 只改这一台、不碰配置文件：服务端配置自动存盘，文件监视器会冲掉测试里设的值
    public void setTestChances(@Nullable Double doubleOutput, @Nullable Double doubleSlag) {
        testDoubleOutput = doubleOutput;
        testDoubleSlag = doubleSlag;
    }

    public void setTestRecipe(@Nullable SmeltingRecipe recipe) {
        testRecipe = recipe;
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return stack.getItem() instanceof BoundGemItem;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    @Override
    protected boolean syncInventoryToClient() {
        return false;
    }

    @Override
    protected boolean syncBalanceToClient() {
        return false;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new MagicalFurnaceMenu(id, inventory, this);
    }

    @Override
    protected void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        updateStructure(server);
        if (RedstonePulse.isPowered(server, worldPosition)) {
            status = Status.POWERED;
            return;
        }
        if (!structure.formed()) {
            resetProgress();
            status = Status.INCOMPLETE;
            return;
        }
        ItemEntity input = findInput(server);
        if (input == null) {
            resetProgress();
            status = Status.IDLE;
            return;
        }
        ItemStack stack = input.getItem();
        if (!smelting.isEmpty() && !ItemStack.isSameItemSameComponents(smelting, stack)) {
            resetProgress();
        }
        if (smelting.isEmpty()) {
            smelting = stack.copyWithCount(1);
            markSaveDirty();
        }
        int ticks = ticksRequired();
        if (progress < ticks) {
            int usage = mruUsage();
            if (mru.getMRU() < usage) {
                status = Status.NO_MRU;
                return;
            }
            mru.extractMRU(usage, true);
            if (progress == 0) {
                server.playSound(null, worldPosition, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 1F, 1F);
            }
            progress++;
            markSaveDirty();
            status = Status.SMELTING;
            if (progress < ticks) {
                return;
            }
        }
        finish(server, input);
    }

    private void finish(ServerLevel server, ItemEntity input) {
        long now = server.getGameTime();
        if (status == Status.OUTPUT_FULL && now < nextOutputCheck) {
            return;
        }
        // 这里不受每刻查询次数限制（一刻最多一次）：被限额挡掉会当成「没配方」把进度清零
        SmeltingRecipe recipe = recipeFor(server, server.getRecipeManager(), input.getItem(), input, false);
        if (recipe == null) {
            resetProgress();
            status = Status.IDLE;
            return;
        }
        ItemStack one = input.getItem().copyWithCount(1);
        ItemStack result = recipe.assemble(new SingleRecipeInput(one), server.registryAccess());
        boolean mayBonusProduct = !result.isEmpty() && !one.is(ECVoidMachines.NO_BONUS) && doubleOutputChance() > 0D;
        boolean mayBonusSlag = doubleSlagChance() > 0D;

        // 先看这件东西可能落到的每个角，再掷骰：只看掷中的角的话，多出那份要落的角堆满时暂停完重掷，没掷中就照常出，多出的那份就悄悄没了
        List<BlockPos> corners = new ArrayList<>(4);
        if (!result.isEmpty()) {
            corners.add(PRODUCT);
        }
        if (mayBonusProduct) {
            corners.add(BONUS_PRODUCT);
        }
        corners.add(SLAG);
        if (mayBonusSlag) {
            corners.add(BONUS_SLAG);
        }
        List<ItemEntity> nearby = server.getEntitiesOfClass(ItemEntity.class, outputArea(), entity -> entity.isAlive() && entity != input);
        for (BlockPos corner : corners) {
            if (countNear(nearby, dropPoint(corner)) >= OUTPUT_LIMIT) {
                status = Status.OUTPUT_FULL;
                nextOutputCheck = now + OUTPUT_RECHECK;
                return;
            }
        }
        RandomSource random = server.random;
        boolean bonusProduct = mayBonusProduct && random.nextDouble() < doubleOutputChance();
        boolean bonusSlag = mayBonusSlag && random.nextDouble() < doubleSlagChance();

        ItemStack remaining = input.getItem().copy();
        remaining.shrink(1);
        if (remaining.isEmpty()) {
            input.discard();
        } else {
            input.setItem(remaining);
        }
        server.playSound(null, worldPosition, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 1F, 1F);
        if (!result.isEmpty()) {
            drop(server, nearby, PRODUCT, result.copy());
            if (bonusProduct) {
                drop(server, nearby, BONUS_PRODUCT, result.copy());
            }
        }
        drop(server, nearby, SLAG, new ItemStack(ECMaterials.MAGICAL_SLAG.get()));
        if (bonusSlag) {
            drop(server, nearby, BONUS_SLAG, new ItemStack(ECMaterials.MAGICAL_SLAG.get()));
        }
        progress = 0;
        markSaveDirty();
        status = Status.SMELTING;
    }

    // 框照原作 AxisAlignedBB(x, y, z, x+1, y+2, z+1)；下半格是机器本身，实际吃的是顶面上那一格
    @Nullable
    private ItemEntity findInput(ServerLevel server) {
        AABB box = new AABB(worldPosition).expandTowards(0D, 1D, 0D);
        List<ItemEntity> candidates = server.getEntitiesOfClass(ItemEntity.class, box, entity -> entity.isAlive() && !entity.getItem().isEmpty());
        if (candidates.isEmpty()) {
            return null;
        }
        // 正在熔的那件还在就接着熔它（同一格里有几种东西时不来回换、进度不清零）
        if (!smelting.isEmpty()) {
            for (ItemEntity entity : candidates) {
                if (ItemStack.isSameItemSameComponents(smelting, entity.getItem()) && usable(entity)) {
                    return entity;
                }
            }
        }
        // 起点每刻轮换：真查询每刻有限额，排在后面的候选也轮得到
        RecipeManager manager = server.getRecipeManager();
        int size = candidates.size();
        int start = Math.floorMod(scanOffset++, size);
        for (int i = 0; i < size; i++) {
            ItemEntity entity = candidates.get((start + i) % size);
            if (usable(entity) && recipeFor(server, manager, entity.getItem(), entity, true) != null) {
                return entity;
            }
        }
        return null;
    }

    private boolean usable(ItemEntity entity) {
        if (ECItemEntities.neverPickUp(entity)) {
            return false;
        }
        UUID owner = ECProtection.actingOwner(this);
        return ECItemEntities.pickableBy(entity, owner);
    }

    @Nullable
    private SmeltingRecipe recipeFor(ServerLevel server, RecipeManager manager, ItemStack stack, @Nullable ItemEntity source, boolean budgeted) {
        if (testRecipe != null && testRecipe.matches(new SingleRecipeInput(stack.copyWithCount(1)), server)) {
            return testRecipe;
        }
        if (manager != cacheManager) {
            RECIPE_CACHE.clear();
            cacheManager = manager;
        }
        if (manager != noRecipeManager) {
            noRecipe.clear();
            noRecipeManager = manager;
        }
        if (StackData.isPlain(stack)) {
            Optional<SmeltingRecipe> cached = RECIPE_CACHE.get(stack.getItem());
            if (cached == null) {
                if (budgeted && !spendLookup(server)) {
                    return null;
                }
                cached = lookup(server, manager, stack);
                RECIPE_CACHE.put(stack.getItem(), cached);
            }
            return cached.orElse(null);
        }
        if (source != null && noRecipe.get(source.getUUID()) == stack) {
            return null;
        }
        if (budgeted && !spendLookup(server)) {
            return null;
        }
        Optional<SmeltingRecipe> found = lookup(server, manager, stack);
        if (found.isEmpty() && source != null) {
            if (noRecipe.size() >= NO_RECIPE_LIMIT) {
                noRecipe.clear();
            }
            noRecipe.put(source.getUUID(), stack);
        }
        return found.orElse(null);
    }

    private boolean spendLookup(ServerLevel server) {
        long now = server.getGameTime();
        if (now != lookupTick) {
            lookupTick = now;
            lookupsThisTick = 0;
        }
        if (lookupsThisTick >= MAX_LOOKUPS_PER_TICK) {
            return false;
        }
        lookupsThisTick++;
        return true;
    }

    private Optional<SmeltingRecipe> lookup(ServerLevel server, RecipeManager manager, ItemStack stack) {
        lookups++;
        return manager.getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(stack.copyWithCount(1)), server).map(RecipeHolder::value);
    }

    private AABB outputArea() {
        Vec3 a = dropPoint(BONUS_PRODUCT);
        Vec3 b = dropPoint(PRODUCT);
        return new AABB(a.x, a.y, a.z, b.x, b.y, b.z).inflate(1D);
    }

    private Vec3 dropPoint(BlockPos offset) {
        BlockPos pos = worldPosition.offset(offset);
        return new Vec3(pos.getX() + 0.5D, pos.getY() + DROP_HEIGHT, pos.getZ() + 0.5D);
    }

    private static boolean near(ItemEntity entity, Vec3 point) {
        return Math.abs(entity.getX() - point.x) <= 1D && Math.abs(entity.getY() - point.y) <= 1D && Math.abs(entity.getZ() - point.z) <= 1D;
    }

    private static int countNear(List<ItemEntity> entities, Vec3 point) {
        int count = 0;
        for (ItemEntity entity : entities) {
            if (entity.isAlive() && near(entity, point)) {
                count++;
            }
        }
        return count;
    }

    private void drop(ServerLevel server, List<ItemEntity> nearby, BlockPos offset, ItemStack stack) {
        Vec3 point = dropPoint(offset);
        int lifespan = stack.getEntityLifespan(server);
        for (ItemEntity entity : nearby) {
            if (stack.isEmpty()) {
                return;
            }
            ItemStack existing = entity.getItem();
            if (!entity.isAlive() || !near(entity, point) || !ItemStack.isSameItemSameComponents(existing, stack)
                    || ECItemEntities.neverPickUp(entity) || ECItemEntities.target(entity) != null) {
                continue;
            }
            int room = existing.getMaxStackSize() - existing.getCount();
            if (room <= 0) {
                continue;
            }
            int moved = Math.min(room, stack.getCount());
            entity.setItem(existing.copyWithCount(existing.getCount() + moved));
            stack.shrink(moved);
            // 原版合并取两者里较小的年龄；这里只改那一堆，就把它的寿命延长到「并进去的东西能放满一次正常寿命」，
            // 不然一直往同一堆里并，最早那份到 6000 刻时会连着后来并进去的一起消失。年龄 -32768 是永不消失，不动
            if (entity.getAge() != Short.MIN_VALUE) {
                entity.lifespan = Math.max(entity.lifespan, entity.getAge() + lifespan);
            }
        }
        while (!stack.isEmpty()) {
            ItemStack part = stack.split(stack.getMaxStackSize());
            ItemEntity entity = new ItemEntity(server, point.x, point.y, point.z, part, 0D, 0D, 0D);
            server.addFreshEntity(entity);
            nearby.add(entity);
        }
    }

    // 进度变了只标记区块存盘，不像 setChanged 那样每刻通知比较器
    private void markSaveDirty() {
        if (level != null) {
            level.blockEntityChanged(worldPosition);
        }
    }

    private void resetProgress() {
        if (progress != 0 || !smelting.isEmpty()) {
            progress = 0;
            smelting = ItemStack.EMPTY;
            markSaveDirty();
        }
    }

    private void updateStructure(ServerLevel server) {
        boolean was = structure.formed();
        structure.check(server, worldPosition, Direction.NORTH);
        boolean now = structure.formed();
        if (!was && now) {
            StructureFormedTrigger.triggerNearby(server, worldPosition, ECVoidMachines.FURNACE_STRUCTURE_ID, 0);
        }
        if (formed != now) {
            formed = now;
            markClientDirty();
        }
    }

    // 原作每刻一团，这里每 4 刻；离镜头 32 格以外不放
    @Override
    protected void clientTick() {
        if (level == null || !formed || innerRotation % 4 != 0) {
            return;
        }
        double cx = worldPosition.getX() + 0.5D;
        double cy = worldPosition.getY();
        double cz = worldPosition.getZ() + 0.5D;
        if (!SpellFx.nearCamera(cx, cy, cz, MagicalTeleporterBlockEntity.PARTICLE_RANGE)) {
            return;
        }
        RandomSource random = level.random;
        SpellFx.spawn(level, cx + (random.nextFloat() - random.nextFloat()) * 3F, cy, cz + (random.nextFloat() - random.nextFloat()) * 3F, 0D, 2D, 0D);
    }

    public StructureCache structure() {
        return structure;
    }

    public boolean isFormed() {
        return formed;
    }

    public int progress() {
        return progress;
    }

    public Status status() {
        return status;
    }

    @Nullable
    public BlockPos mismatchOffset() {
        return structure.mismatch() == null ? null : structure.mismatch().offset();
    }

    public long recipeLookupsForTest() {
        return lookups;
    }

    @Nullable
    public SmeltingRecipe recipeForTest(ServerLevel server, RecipeManager manager, ItemStack stack) {
        return recipeFor(server, manager, stack, null, false);
    }

    public BlockPos dropCell(BlockPos offset) {
        return worldPosition.offset(offset);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        structure.save(tag);
        if (progress > 0) {
            tag.putInt(TAG_PROGRESS, progress);
        }
        if (!smelting.isEmpty()) {
            tag.put(TAG_SMELTING, StackData.save(smelting, registries));
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        structure.load(tag);
        progress = Math.max(0, tag.getInt(TAG_PROGRESS));
        smelting = tag.contains(TAG_SMELTING, Tag.TAG_COMPOUND) ? StackData.load(tag.getCompound(TAG_SMELTING), registries) : ItemStack.EMPTY;
        // 只在更新包里（客户端）；存档里没有
        if (tag.contains(TAG_FORMED, Tag.TAG_BYTE)) {
            formed = tag.getBoolean(TAG_FORMED);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        // 进度、正在熔的东西只有界面要（走菜单同步），附近的人用不到
        tag.remove(TAG_PROGRESS);
        tag.remove(TAG_SMELTING);
        tag.putBoolean(TAG_FORMED, formed);
        return tag;
    }

    @Override
    protected boolean ambientWorking() {
        return status == Status.SMELTING;
    }

    @Override
    protected MachineAmbience.Profile ambience() {
        return MachineAmbiences.MAGICAL_FURNACE;
    }
}
