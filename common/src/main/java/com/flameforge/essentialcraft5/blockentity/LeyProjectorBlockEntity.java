package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.menu.LeyProjectorMenu;
import com.flameforge.essentialcraft5.mru.ECCorruption;
import com.flameforge.essentialcraft5.registry.ECLeyProjector;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.Tags;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

// 不读写世界方块、不碰实体、不发破坏放置事件、不加载区块。找表先按维度 id、再按维度类型：混合端的额外世界、用主世界类型的维度也有地脉。
// 掷表走 getRandomItemsRaw、不走 CommonHooks.modifyLoot，全局战利品修改器不该在一格都没挖时触发；产物再丢掉有燃烧时间的和 #c:ores 里的。
// 岩石不进待放、不让机器停：每种最多一格、合计最多 MAX_ROCK_SLOTS 格，放不下就丢；不然岩石占满输出格，矿也进不来。
// 每区块只数方块实体表里同主人、更早放下的；专用服上没主人的不工作，否则用假玩家放置就能绕开每人一台。
public class LeyProjectorBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.BooleanValue enabled;
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.IntValue ticksPerBlock;
        public static ModConfigSpec.IntValue mruPerBlock;
        public static ModConfigSpec.IntValue maxPerOwnerPerChunk;
        public static ModConfigSpec.BooleanValue generatesCorruption;
        public static ModConfigSpec.IntValue maxCorruptionGen;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("ley_projector");
            enabled = builder.comment("Whether ley projectors work at all.", "地脉投影仪是否工作")
                    .define("enabled", true);
            maxMRU = builder.comment("MRU capacity.", "MRU 容量")
                    .defineInRange("max_mru", ECConfig.DEVICE_MAX_MRU, 1, Integer.MAX_VALUE);
            ticksPerBlock = builder.comment("Ticks needed to project one block of rock layer (20 ticks = 1 second).",
                            "投影一格岩层要多少 tick（20 tick = 1 秒）")
                    .defineInRange("ticks_per_block", 20, 1, 1200);
            mruPerBlock = builder.comment("MRU used per projected block, taken all at once when the block starts. Values above max_mru use max_mru.",
                            "每投影一格用多少 MRU（开始投影这一格时一次扣完）；比 max_mru 大时按 max_mru 扣")
                    .defineInRange("mru_per_block", 60, 0, 1_000_000);
            maxPerOwnerPerChunk = builder.comment("How many projectors of the same owner work in one chunk (the earliest placed ones; the rest wait).",
                            "同一区块里同一个主人有几台投影仪能工作（按放下的先后取最早的几台，其余的等着）")
                    .defineInRange("max_per_owner_per_chunk", 1, 1, 64);
            generatesCorruption = builder.comment("Whether the projector leaks MRU into nearby MRUCUs while working.",
                            "工作时是否向周围泄漏 MRU")
                    .define("generate_corruption", true);
            maxCorruptionGen = builder.comment("Max MRU leaked per projected block (a random amount from 0 to this). The original config comment said per tick, which was wrong.",
                            "每投影一格最多泄漏多少 MRU（在 0 到这个值之间随机；原作配置注释写「每 tick」是错的）")
                    .defineInRange("max_corruption_gen", 2, 0, 10000);
            builder.pop();
        }
    }

    // 同步给界面用 ordinal，只许在末尾追加
    public enum Status {
        WORKING(0x00FF00),
        DISABLED(0xFF0000),
        NO_OWNER(0xFF0000),
        NO_LEY(0xFF0000),
        DUPLICATE(0xFFAA00),
        POWERED(0xFFAA00),
        OUTPUT_FULL(0xFFFF00),
        NO_MRU(0xFFFF00);

        private static final Status[] VALUES = values();

        public final int color;

        Status(int color) {
            this.color = color;
        }

        public static Status byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : NO_MRU;
        }
    }

    public static final int SLOT_GEM = 0;
    public static final int SLOT_LENS = 1;
    public static final int FIRST_OUTPUT = 2;
    public static final int OUTPUT_SLOTS = 9;
    public static final int SLOTS = FIRST_OUTPUT + OUTPUT_SLOTS;

    // 正常一格最多一两堆，这是给数据包写出一次掷很多的表兜底
    public static final int MAX_PENDING = 27;
    public static final int MAX_ROCK_SLOTS = 2;
    // 岩石表正常 2 种，这是给数据包写很多种时兜底；超出的新种类照样按岩石放，只是不记
    public static final int MAX_ROCK_KINDS = 32;
    public static final int DUPLICATE_RECHECK = 100;
    public static final int STATIC_RECHECK = 100;
    public static final int IDLE_RECHECK = 10;
    public static final int BEAM_LENGTH = 16;

    public static final String ORES_DIR = "ley_projector/ores/";
    public static final String ROCK_DIR = "ley_projector/rock/";

    public static final String TAG_PLACED = "placed_tick";
    public static final String TAG_PROGRESS = "progress";
    public static final String TAG_KEEP_ROCK = "keep_rock";
    public static final String TAG_PENDING = "pending";
    public static final String TAG_ROCK_KINDS = "rock_kinds";
    // 只在更新包里，存档里没有
    private static final String TAG_WORKING = "working";

    // 只读：投影表里只有 apply_bonus / fortune_scaled_count 读 TOOL 的附魔
    @Nullable
    private static ItemStack plainTool;

    private long placedTick = -1L;
    private int progress;
    private boolean keepRock;
    private final List<ItemStack> pending = new ArrayList<>();
    private final Set<Item> rockKinds = new LinkedHashSet<>();

    private Status status = Status.NO_MRU;
    private long nextEval;
    @Nullable
    private BlockPos blocker;
    private boolean working;
    private boolean warnedFiltered;
    private boolean warnedPending;
    private int projected;

    // GameTest 并行跑，不能用静态覆盖
    @Nullable
    private Function<LootParams, List<ItemStack>> rollerForTest;
    @Nullable
    private Function<LootParams, List<ItemStack>> rockRollerForTest;
    @Nullable
    private ResourceLocation tableForTest;

    public LeyProjectorBlockEntity(BlockPos pos, BlockState state) {
        super(ECLeyProjector.LEY_PROJECTOR_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), SLOTS);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        if (slot == SLOT_GEM) {
            return defaultSlotRule(slot, stack);
        }
        return slot == SLOT_LENS && stack.is(ECLeyProjector.LENSES);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    @Override
    protected boolean canAutomationInsert(int slot, ItemStack stack) {
        return slot == SLOT_GEM && super.canAutomationInsert(slot, stack);
    }

    @Override
    protected boolean isOutputSlot(int slot) {
        return slot >= FIRST_OUTPUT && slot < SLOTS;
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
    protected void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        long now = server.getGameTime();
        if (placedTick < 0) {
            placedTick = now;
            server.blockEntityChanged(worldPosition);
        }
        if (!pending.isEmpty()) {
            flushPending(server);
        }
        if (progress == 0) {
            if (now < nextEval) {
                updateWorking();
                return;
            }
            status = evaluate(server);
            if (status != Status.WORKING) {
                nextEval = now + switch (status) {
                    case DUPLICATE -> DUPLICATE_RECHECK;
                    case DISABLED, NO_OWNER, NO_LEY -> STATIC_RECHECK;
                    default -> IDLE_RECHECK;
                };
                updateWorking();
                return;
            }
            int cost = cost();
            if (cost > 0) {
                mru.extractMRU(cost, true);
            }
        } else if (!ECConfig.get(Config.enabled)) {
            status = Status.DISABLED;
            updateWorking();
            return;
        } else if (server.hasNeighborSignal(worldPosition)) {
            status = Status.POWERED;
            updateWorking();
            return;
        } else {
            status = Status.WORKING;
        }
        progress++;
        if (progress >= ticksPerBlock()) {
            progress = 0;
            project(server);
        }
        // 进度每 tick 都变：只标记区块要存盘，不像 setChanged 那样通知比较器
        server.blockEntityChanged(worldPosition);
        updateWorking();
    }

    private Status evaluate(ServerLevel server) {
        blocker = null;
        if (!ECConfig.get(Config.enabled)) {
            return Status.DISABLED;
        }
        UUID owner = ECProtection.actingOwner(this);
        if (owner == null) {
            return Status.NO_OWNER;
        }
        if (findTable(server, ORES_DIR) == null) {
            return Status.NO_LEY;
        }
        blocker = findBlocker(server, owner);
        if (blocker != null) {
            return Status.DUPLICATE;
        }
        if (server.hasNeighborSignal(worldPosition)) {
            return Status.POWERED;
        }
        if (!pending.isEmpty()) {
            return Status.OUTPUT_FULL;
        }
        if (mru.getMRU() < cost()) {
            return Status.NO_MRU;
        }
        return Status.WORKING;
    }

    // 所在区块正在 tick，一定已加载；不扫描方块、不建全局表
    @Nullable
    private BlockPos findBlocker(ServerLevel server, UUID owner) {
        int limit = ECConfig.get(Config.maxPerOwnerPerChunk);
        int older = 0;
        LeyProjectorBlockEntity oldest = null;
        for (BlockEntity other : server.getChunkAt(worldPosition).getBlockEntities().values()) {
            if (other == this || !(other instanceof LeyProjectorBlockEntity projector) || projector.isRemoved()) {
                continue;
            }
            if (!placedBefore(projector, this) || !owner.equals(ECProtection.actingOwner(projector))) {
                continue;
            }
            older++;
            if (oldest == null || placedBefore(projector, oldest)) {
                oldest = projector;
            }
        }
        return older >= limit && oldest != null ? oldest.getBlockPos() : null;
    }

    static boolean placedBefore(LeyProjectorBlockEntity a, LeyProjectorBlockEntity b) {
        long ta = a.placedTick < 0 ? Long.MAX_VALUE : a.placedTick;
        long tb = b.placedTick < 0 ? Long.MAX_VALUE : b.placedTick;
        if (ta != tb) {
            return ta < tb;
        }
        return a.worldPosition.asLong() < b.worldPosition.asLong();
    }

    private void project(ServerLevel server) {
        boolean lens = !inventory.getStackInSlot(SLOT_LENS).isEmpty();
        LootParams params = params(server, Vec3.atCenterOf(worldPosition), lens);
        List<ItemStack> rolled;
        ResourceLocation source;
        if (rollerForTest != null) {
            rolled = rollerForTest.apply(params);
            source = EssentialCraft5.id("test_roller");
        } else {
            Found ores = findTable(server, ORES_DIR);
            if (ores == null) {
                // 这一格开始以后数据包被重载、表没了：这一格作废（MRU 已扣），下一格开头会判成「没有地脉」
                status = Status.NO_LEY;
                return;
            }
            rolled = roll(ores.table(), params);
            source = ores.id();
        }
        List<ItemStack> outputs = filter(rolled, source);
        if (!outputs.isEmpty()) {
            store(outputs);
        } else if (keepRock) {
            storeRocks(rollRocks(server, params));
        }
        projected++;
        if (ECConfig.get(Config.generatesCorruption)) {
            ECCorruption.randomIncreaseAt(server, worldPosition, server.random, ECConfig.get(Config.maxCorruptionGen));
        }
    }

    private record Found(ResourceLocation id, LootTable table) {
    }

    @Nullable
    private Found findTable(ServerLevel server, String dir) {
        if (tableForTest != null && ORES_DIR.equals(dir)) {
            return lootTable(server, tableForTest).map(table -> new Found(tableForTest, table)).orElse(null);
        }
        return findDimensionTable(server, dir);
    }

    public static boolean hasLey(ServerLevel server) {
        return findDimensionTable(server, ORES_DIR) != null;
    }

    @Nullable
    private static Found findDimensionTable(ServerLevel server, String dir) {
        ResourceLocation byDimension = tableId(dir, server.dimension().location());
        Optional<LootTable> table = lootTable(server, byDimension);
        if (table.isPresent()) {
            return new Found(byDimension, table.get());
        }
        Optional<ResourceKey<DimensionType>> type = server.dimensionTypeRegistration().unwrapKey();
        if (type.isEmpty()) {
            return null;
        }
        ResourceLocation byType = tableId(dir, type.get().location());
        return lootTable(server, byType).map(found -> new Found(byType, found)).orElse(null);
    }

    // 不用 getLootTable：找不到时它给空表，分不出没表和空表
    private static Optional<LootTable> lootTable(ServerLevel server, ResourceLocation id) {
        return server.getServer().reloadableRegistries().lookup()
                .get(Registries.LOOT_TABLE, ResourceKey.create(Registries.LOOT_TABLE, id))
                .map(Holder::value);
    }

    public static ResourceLocation tableId(String dir, ResourceLocation dimension) {
        return EssentialCraft5.id(dir + dimension.getNamespace() + "/" + dimension.getPath());
    }

    public static LootParams params(ServerLevel level, Vec3 origin, boolean lens) {
        return new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, origin)
                .withParameter(LootContextParams.TOOL, tool(level, lens))
                .create(LootContextParamSets.FISHING);
    }

    private static ItemStack tool(ServerLevel level, boolean fortune) {
        if (fortune) {
            // 附魔持有者跟着世界的注册表走，换存档后旧的不能再用，不缓存
            ItemStack enchanted = new ItemStack(Items.IRON_PICKAXE);
            enchanted.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), 1);
            return enchanted;
        }
        if (plainTool == null) {
            plainTool = new ItemStack(Items.IRON_PICKAXE);
        }
        return plainTool;
    }

    // 走 Raw，不触发全局战利品修改器（见类注释）；拆堆、去掉没启用的实验性物品同原版 createStackSplitter
    @SuppressWarnings("deprecation")
    public static List<ItemStack> roll(LootTable table, LootParams params) {
        List<ItemStack> out = new ArrayList<>();
        table.getRandomItemsRaw(params, LootTable.createStackSplitter(params.getLevel(), out::add));
        return out;
    }

    public static boolean allowedOutput(ItemStack stack) {
        return !stack.isEmpty() && stack.getBurnTime(null) <= 0 && !stack.is(Tags.Items.ORES);
    }

    private List<ItemStack> filter(List<ItemStack> rolled, ResourceLocation source) {
        List<ItemStack> kept = new ArrayList<>(rolled.size());
        for (ItemStack stack : rolled) {
            if (allowedOutput(stack)) {
                kept.add(stack);
            } else if (!stack.isEmpty() && !warnedFiltered) {
                warnedFiltered = true;
                EssentialCraft5.LOGGER.warn("[地脉投影仪] {} 的投影表 {} 掷出了 {}（燃料或矿石方块），已丢弃；这台以后同类的不再记录",
                        worldPosition, source, stack);
            }
        }
        return kept;
    }

    private List<ItemStack> rollRocks(ServerLevel server, LootParams params) {
        if (rockRollerForTest != null) {
            return filter(rockRollerForTest.apply(params), EssentialCraft5.id("test_rock_roller"));
        }
        Found rock = findTable(server, ROCK_DIR);
        return rock == null ? List.of() : filter(roll(rock.table(), params), rock.id());
    }

    private void storeRocks(List<ItemStack> rocks) {
        for (ItemStack rock : rocks) {
            Item kind = rock.getItem();
            if (!rockKinds.contains(kind) && rockKinds.size() < MAX_ROCK_KINDS) {
                rockKinds.add(kind);
            }
            int own = -1;
            int rockSlots = 0;
            int empty = -1;
            for (int slot = FIRST_OUTPUT; slot < SLOTS; slot++) {
                ItemStack out = inventory.getStackInSlot(slot);
                if (out.isEmpty()) {
                    if (empty < 0) {
                        empty = slot;
                    }
                } else if (out.is(kind)) {
                    rockSlots++;
                    if (own < 0) {
                        own = slot;
                    }
                } else if (rockKinds.contains(out.getItem())) {
                    rockSlots++;
                }
            }
            if (own >= 0) {
                ItemStack out = inventory.getStackInSlot(own);
                int limit = Math.min(inventory.getSlotLimit(own), out.getMaxStackSize());
                int move = Math.min(limit - out.getCount(), rock.getCount());
                if (move > 0 && ItemStack.isSameItemSameComponents(out, rock)) {
                    inventory.setStackInSlot(own, out.copyWithCount(out.getCount() + move));
                }
            } else if (empty >= 0 && rockSlots < MAX_ROCK_SLOTS) {
                int limit = Math.min(inventory.getSlotLimit(empty), rock.getMaxStackSize());
                inventory.setStackInSlot(empty, rock.copyWithCount(Math.min(limit, rock.getCount())));
            }
        }
    }

    private void store(List<ItemStack> outputs) {
        for (ItemStack stack : outputs) {
            int count = stack.getCount();
            int max = Math.max(1, stack.getMaxStackSize());
            while (count > 0) {
                int part = Math.min(count, max);
                count -= part;
                ItemStack rest = insertOutput(stack.copyWithCount(part));
                if (!rest.isEmpty()) {
                    addPending(rest);
                }
            }
        }
    }

    // 用 setStackInSlot 写：输出格的槽位规则不收任何东西，insertItem 放不进去
    private ItemStack insertOutput(ItemStack stack) {
        ItemStack rest = stack.copy();
        for (int pass = 0; pass < 2 && !rest.isEmpty(); pass++) {
            for (int slot = FIRST_OUTPUT; slot < SLOTS && !rest.isEmpty(); slot++) {
                ItemStack out = inventory.getStackInSlot(slot);
                int limit = Math.min(inventory.getSlotLimit(slot), rest.getMaxStackSize());
                if (pass == 0) {
                    if (!out.isEmpty() && ItemStack.isSameItemSameComponents(out, rest) && out.getCount() < limit) {
                        int move = Math.min(limit - out.getCount(), rest.getCount());
                        inventory.setStackInSlot(slot, out.copyWithCount(out.getCount() + move));
                        rest.shrink(move);
                    }
                } else if (out.isEmpty()) {
                    int move = Math.min(limit, rest.getCount());
                    inventory.setStackInSlot(slot, rest.copyWithCount(move));
                    rest.shrink(move);
                }
            }
        }
        return rest;
    }

    private void addPending(ItemStack stack) {
        for (ItemStack waiting : pending) {
            if (ItemStack.isSameItemSameComponents(waiting, stack) && waiting.getCount() < waiting.getMaxStackSize()) {
                int move = Math.min(waiting.getMaxStackSize() - waiting.getCount(), stack.getCount());
                waiting.grow(move);
                stack.shrink(move);
                if (stack.isEmpty()) {
                    return;
                }
            }
        }
        if (pending.size() < MAX_PENDING) {
            pending.add(stack.copy());
        } else if (!warnedPending) {
            warnedPending = true;
            EssentialCraft5.LOGGER.warn("[地脉投影仪] {} 的待放产物超过 {} 堆，丢掉了 {}；这台以后不再记录", worldPosition, MAX_PENDING, stack);
        }
    }

    private void flushPending(ServerLevel server) {
        boolean changed = false;
        Iterator<ItemStack> it = pending.iterator();
        while (it.hasNext()) {
            ItemStack stack = it.next();
            ItemStack rest = insertOutput(stack);
            if (rest.getCount() != stack.getCount()) {
                changed = true;
                if (rest.isEmpty()) {
                    it.remove();
                } else {
                    stack.setCount(rest.getCount());
                }
            }
        }
        if (changed) {
            server.blockEntityChanged(worldPosition);
        }
    }

    private void updateWorking() {
        boolean now = status == Status.WORKING;
        if (now != working) {
            working = now;
            markClientDirty();
        }
    }

    public int ticksPerBlock() {
        return ECConfig.get(Config.ticksPerBlock);
    }

    // 取 min：配置写得比容量还大时机器照样能工作
    public int cost() {
        return Math.min(ECConfig.get(Config.mruPerBlock), mru.getMaxMRU());
    }

    // Ctrl+中键复制出来的带着旧时间，也要改成现在
    public void markPlaced(long gameTime) {
        placedTick = gameTime;
        nextEval = 0L;
        setChanged();
    }

    public long placedTick() {
        return placedTick;
    }

    public Status status() {
        return status;
    }

    public int progress() {
        return progress;
    }

    public boolean keepRock() {
        return keepRock;
    }

    public void toggleKeepRock() {
        keepRock = !keepRock;
        setChanged();
    }

    @Nullable
    public BlockPos blocker() {
        return status == Status.DUPLICATE ? blocker : null;
    }

    public List<ItemStack> pendingView() {
        return Collections.unmodifiableList(pending);
    }

    public int projectedCount() {
        return projected;
    }

    public boolean isWorking() {
        return working;
    }

    public void setRollerForTest(@Nullable Function<LootParams, List<ItemStack>> roller) {
        rollerForTest = roller;
        nextEval = 0L;
    }

    public void setRockRollerForTest(@Nullable Function<LootParams, List<ItemStack>> roller) {
        rockRollerForTest = roller;
    }

    public Set<Item> rockKindsView() {
        return Collections.unmodifiableSet(rockKinds);
    }

    public void fillShowroomDemo() {
        ItemStack[] demo = {
                new ItemStack(Items.COBBLED_DEEPSLATE, 64), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.RAW_IRON, 23),
                new ItemStack(Items.RAW_COPPER, 41), new ItemStack(Items.REDSTONE, 18), new ItemStack(Items.LAPIS_LAZULI, 12),
                new ItemStack(Items.DIAMOND, 3), ItemStack.EMPTY, ItemStack.EMPTY};
        for (int i = 0; i < OUTPUT_SLOTS; i++) {
            inventory.setStackInSlot(FIRST_OUTPUT + i, demo[i]);
        }
        rockKinds.add(Items.COBBLED_DEEPSLATE);
        rockKinds.add(Items.COBBLESTONE);
        pending.clear();
        setChanged();
    }

    public void setTableForTest(@Nullable ResourceLocation id) {
        tableForTest = id;
        nextEval = 0L;
    }

    @Override
    public void dropContents() {
        super.dropContents();
        if (level != null) {
            for (ItemStack stack : pending) {
                Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
            }
        }
        pending.clear();
    }

    // /clone move、/setblock 覆盖前原版会先清空：待放的也要清，否则被复制一份
    @Override
    public void clearContent() {
        super.clearContent();
        pending.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong(TAG_PLACED, placedTick);
        tag.putInt(TAG_PROGRESS, progress);
        tag.putBoolean(TAG_KEEP_ROCK, keepRock);
        if (!pending.isEmpty()) {
            ListTag list = new ListTag();
            for (ItemStack stack : pending) {
                list.add(StackData.save(stack, registries));
            }
            tag.put(TAG_PENDING, list);
        }
        if (!rockKinds.isEmpty()) {
            ListTag kinds = new ListTag();
            for (Item kind : rockKinds) {
                ResourceLocation key = BuiltInRegistries.ITEM.getKey(kind);
                if (key != null) {
                    kinds.add(StringTag.valueOf(key.toString()));
                }
            }
            tag.put(TAG_ROCK_KINDS, kinds);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        placedTick = tag.contains(TAG_PLACED, Tag.TAG_LONG) ? tag.getLong(TAG_PLACED) : -1L;
        progress = Math.max(0, tag.getInt(TAG_PROGRESS));
        keepRock = tag.getBoolean(TAG_KEEP_ROCK);
        pending.clear();
        ListTag list = tag.getList(TAG_PENDING, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size() && pending.size() < MAX_PENDING; i++) {
            ItemStack stack = StackData.load(list.getCompound(i), registries);
            if (!stack.isEmpty()) {
                pending.add(stack);
            }
        }
        rockKinds.clear();
        ListTag kinds = tag.getList(TAG_ROCK_KINDS, Tag.TAG_STRING);
        for (int i = 0; i < kinds.size() && rockKinds.size() < MAX_ROCK_KINDS; i++) {
            ResourceLocation key = ResourceLocation.tryParse(kinds.getString(i));
            if (key != null && BuiltInRegistries.ITEM.containsKey(key)) {
                rockKinds.add(BuiltInRegistries.ITEM.get(key));
            }
        }
        if (tag.contains(TAG_WORKING)) {
            working = tag.getBoolean(TAG_WORKING);
        }
        nextEval = 0L;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.remove(TAG_PENDING);
        tag.remove(TAG_PLACED);
        tag.remove(TAG_PROGRESS);
        tag.remove(TAG_KEEP_ROCK);
        tag.remove(TAG_ROCK_KINDS);
        tag.putBoolean(TAG_WORKING, working);
        return tag;
    }

    // 原作用 isGlobalRenderer，到哪都画；这里只框到光束末端
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition.getX(), worldPosition.getY() - BEAM_LENGTH, worldPosition.getZ(),
                worldPosition.getX() + 1, worldPosition.getY() + 1, worldPosition.getZ() + 1);
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new LeyProjectorMenu(id, inventory, this);
    }
}
