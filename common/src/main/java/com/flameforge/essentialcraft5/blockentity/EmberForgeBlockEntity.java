package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.advancement.StructureFormedTrigger;
import com.flameforge.essentialcraft5.ambience.AmbienceParticles;
import com.flameforge.essentialcraft5.ambience.MachineAmbience;
import com.flameforge.essentialcraft5.ambience.MachineAmbiences;
import com.flameforge.essentialcraft5.block.RedstonePulse;
import com.flameforge.essentialcraft5.client.render.SpellFx;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.ember.EmberKind;
import com.flameforge.essentialcraft5.item.ember.ForgedSwordData;
import com.flameforge.essentialcraft5.registry.ECEmberForge;
import com.flameforge.essentialcraft5.structure.StructureCache;
import com.flameforge.essentialcraft5.structure.StructurePattern;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.LongPredicate;
import java.util.function.Predicate;

// 潜行放开的掉落物打上标记，到期前所有锻炉都不托：相邻两台共用边上的格子时，另一台不会又把它托回去。
// 槽位所在的实体区段没在跑、或实体还没读完时只托不推进：相邻区块的实体是异步读的，原作这时查空就清零。
// 托住只续拾取延迟和寿命，不设无重力、不设永不可拾取：结构坏了、锻炉拆了、区块卸载了，过一会儿就能捡。
// 到点再核一遍 8 件都在、没换：相邻两台共用格子时，先到点的那台可能刚在这一刻扣掉
public class EmberForgeBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.BooleanValue nightRequired;
        public static ModConfigSpec.IntValue ticksRequired;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("ember_forge");
            nightRequired = builder.comment("Forge only at night. Dimensions without skylight (the Nether, the End) always count as night, and so does a thunderstorm.",
                            "只在夜里锻造。下界、末地这类没有天光的维度随时都算夜里，雷暴的白天也算")
                    .define("night_required", true);
            ticksRequired = builder.comment("Ticks to forge one sword (progress moves in steps of 10 ticks).", "锻一把剑要多少刻（进度按 10 刻一步走）")
                    .defineInRange("ticks_required", 500, 10, 72_000);
            builder.pop();
        }
    }

    public enum Status {
        INCOMPLETE,
        POWERED,
        RELEASED,
        UNLOADED,
        MISSING,
        WAITING_NIGHT,
        FORGING
    }

    public static final List<BlockPos> EMBER_SLOTS = List.of(new BlockPos(2, 1, 0), new BlockPos(-2, 1, 0), new BlockPos(0, 1, 2), new BlockPos(0, 1, -2));
    public static final List<BlockPos> FOCUS_SLOTS = List.of(new BlockPos(2, 2, 2), new BlockPos(-2, 2, 2), new BlockPos(2, 2, -2), new BlockPos(-2, 2, -2));
    public static final int SLOT_COUNT = 8;
    private static final int ALL_SLOTS = (1 << SLOT_COUNT) - 1;

    // 正下方那块靠邻居通知，别的格子离得远，靠复查
    public static final int STRUCTURE_RECHECK = 40;
    public static final int SCAN_INTERVAL = 10;
    // 比查询间隔长，托着的时候一直捡不起来
    public static final int HOLD_PICKUP_DELAY = 20;
    public static final int LIFESPAN_EXTENSION = 6_000;
    public static final double SNAP_DISTANCE = 0.05D;
    public static final int RELEASE_TICKS = 200;
    // 原作 soundArray 50
    public static final int SOUND_INTERVAL = 50;
    // 原作 pos.y + 2.1、motionY 0.2
    public static final double SWORD_HEIGHT = 2.1D;
    public static final double SWORD_UP_SPEED = 0.2D;
    public static final double PARTICLE_RANGE = 32D;

    private static final String TAG_PROGRESS = "progress";
    private static final String TAG_FORMED = "formed";
    private static final String TAG_MASK = "slots";
    private static final String TAG_FORGING = "forging";

    private static final DustParticleOptions EMBER_DUST = new DustParticleOptions(new Vector3f(1F, 0.2F, 0.1F), 1F);
    private static final DustParticleOptions FOCUS_DUST = new DustParticleOptions(new Vector3f(0.2F, 0.3F, 1F), 1F);

    private final StructureCache structure = new StructureCache(ECEmberForge.STRUCTURE, STRUCTURE_RECHECK);

    private int progress;
    private Status status = Status.INCOMPLETE;
    private int scanCountdown;
    private int soundCooldown;
    private long releaseUntil = Long.MIN_VALUE;
    // 一格里有几件时优先它，免得来回换
    private final UUID[] lastClaimed = new UUID[SLOT_COUNT];
    private long scans;
    private int forgedCount;

    private boolean formed;
    private int mask;
    private boolean forging;
    private int clientProgress;

    @Nullable
    private Boolean testNight;
    @Nullable
    private Integer testTicks;
    @Nullable
    private Boolean testNightRequired;
    @Nullable
    private Boolean testEntitiesLoaded;

    public EmberForgeBlockEntity(BlockPos pos, BlockState state) {
        // 原作 TileMRUGeneric(0) + setSlotsNum(0)：没有 MRU、没有格子
        super(ECEmberForge.EMBER_FORGE_BE.get(), pos, state, () -> 0, 0);
    }

    public static BlockPos slot(int index) {
        return index < EMBER_SLOTS.size() ? EMBER_SLOTS.get(index) : FOCUS_SLOTS.get(index - EMBER_SLOTS.size());
    }

    public static boolean isEmberSlot(int index) {
        return index < EMBER_SLOTS.size();
    }

    public static boolean accepts(int index, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (isEmberSlot(index)) {
            return EmberKind.of(stack) != null;
        }
        return ForgedSwordData.Element.ofFocus(BuiltInRegistries.ITEM.getKey(stack.getItem())) != null;
    }

    public BlockPos cell(int index) {
        return worldPosition.offset(slot(index));
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return null;
    }

    @Override
    protected boolean syncInventoryToClient() {
        return false;
    }

    @Override
    protected boolean syncBalanceToClient() {
        return false;
    }

    public int ticksRequired() {
        return testTicks != null ? testTicks : ECConfig.get(Config.ticksRequired);
    }

    public boolean nightRequired() {
        return testNightRequired != null ? testNightRequired : ECConfig.get(Config.nightRequired);
    }

    // 不改世界时间：GameTest 各测试共用一个世界，会影响别的测试
    public void setTestOverrides(@Nullable Boolean night, @Nullable Integer ticks) {
        testNight = night;
        testTicks = ticks;
    }

    public void setTestNightRequired(@Nullable Boolean required) {
        testNightRequired = required;
    }

    public void setTestEntitiesLoaded(@Nullable Boolean loaded) {
        testEntitiesLoaded = loaded;
    }

    public void setShowroomProgress(int value) {
        if (level != null && level.isClientSide) {
            clientProgress = Math.max(0, value);
        } else {
            progress = Math.max(0, value);
            markSaveDirty();
        }
    }

    // 原作 !nightRequired || isNether || !hasSkyLight || !isDaytime；1.20 的下界本来就没有天光
    public static boolean canForge(boolean nightRequired, boolean hasSkyLight, boolean isDay) {
        return !nightRequired || !hasSkyLight || !isDay;
    }

    private boolean canForgeNow(ServerLevel server) {
        boolean day = testNight != null ? !testNight : server.isDay();
        return canForge(nightRequired(), server.dimensionType().hasSkyLight(), day);
    }

    @Override
    protected void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        updateStructure(server, false);
        // 红石放在放开后面：有红石时潜行放开的东西不能在下一轮又被托回去
        if (!structure.formed()) {
            resetProgress();
            Arrays.fill(lastClaimed, null);
            status = Status.INCOMPLETE;
            setClientState(0, false);
            return;
        }
        if (server.getGameTime() < releaseUntil) {
            resetProgress();
            status = Status.RELEASED;
            setClientState(0, false);
            return;
        }
        boolean powered = RedstonePulse.isPowered(server, worldPosition);
        if (powered && status != Status.POWERED) {
            status = Status.POWERED;
            setClientState(mask, false);
        }
        if (scanCountdown > 0) {
            scanCountdown--;
            return;
        }
        scanCountdown = SCAN_INTERVAL - 1;
        scan(server, powered);
    }

    private void scan(ServerLevel server, boolean powered) {
        boolean loaded = slotsLoaded(server);
        ItemEntity[] found = findSlotItems(server);
        int present = 0;
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemEntity entity = found[i];
            if (entity != null) {
                hold(entity, i);
                present |= 1 << i;
                lastClaimed[i] = entity.getUUID();
            } else {
                lastClaimed[i] = null;
            }
        }
        if (powered || !loaded) {
            // 只托不推进，进度留着：红石是玩家按下的暂停；区段没好时查不到的格子可能只是实体还没读进来，不能当缺件清零
            status = powered ? Status.POWERED : Status.UNLOADED;
            setClientState(present, false);
            return;
        }
        boolean nowForging = false;
        if (present != ALL_SLOTS) {
            resetProgress();
            status = Status.MISSING;
        } else if (!canForgeNow(server)) {
            resetProgress();
            status = Status.WAITING_NIGHT;
        } else {
            status = Status.FORGING;
            nowForging = true;
            soundCooldown -= SCAN_INTERVAL;
            if (soundCooldown <= 0) {
                server.playSound(null, worldPosition, SoundEvents.PORTAL_TRIGGER, SoundSource.BLOCKS, 1F, 0.2F);
                soundCooldown = SOUND_INTERVAL;
            }
            progress += SCAN_INTERVAL;
            markSaveDirty();
            if (progress >= ticksRequired()) {
                progress = 0;
                markSaveDirty();
                if (finish(server, found)) {
                    present = 0;
                    for (int i = 0; i < SLOT_COUNT; i++) {
                        if (found[i].isAlive()) {
                            present |= 1 << i;
                        }
                    }
                }
            }
        }
        setClientState(present, nowForging);
    }

    private boolean finish(ServerLevel server, ItemEntity[] found) {
        List<ResourceLocation> embers = new ArrayList<>(EMBER_SLOTS.size());
        List<ResourceLocation> foci = new ArrayList<>(FOCUS_SLOTS.size());
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemEntity entity = found[i];
            if (entity == null || !entity.isAlive() || !accepts(i, entity.getItem())) {
                return false;
            }
            for (int j = 0; j < i; j++) {
                if (found[j] == entity) {
                    return false;
                }
            }
            // 先记下注册名（原作先扣后读，焦点扣完是空栈，读到的是空气）
            (isEmberSlot(i) ? embers : foci).add(BuiltInRegistries.ITEM.getKey(entity.getItem().getItem()));
        }
        for (ItemEntity entity : found) {
            ItemStack rest = entity.getItem().copy();
            rest.shrink(1);
            if (rest.isEmpty()) {
                entity.discard();
            } else {
                entity.setItem(rest);
            }
        }
        ForgedSwordData data = ForgedSwordData.forge(embers, foci, server.random);
        ItemStack sword = ECEmberForge.FORGED_ELEMENTAL_SWORD.get().forged(data);
        ItemEntity drop = new ItemEntity(server, worldPosition.getX() + 0.5D, worldPosition.getY() + SWORD_HEIGHT, worldPosition.getZ() + 0.5D,
                sword, 0D, SWORD_UP_SPEED, 0D);
        server.addFreshEntity(drop);
        forgedCount++;
        return true;
    }

    private ItemEntity[] findSlotItems(ServerLevel server) {
        ItemEntity[] found = new ItemEntity[SLOT_COUNT];
        scans++;
        AABB area = new AABB(Vec3.atLowerCornerOf(worldPosition.offset(-2, 1, -2)), Vec3.atLowerCornerOf(worldPosition.offset(3, 3, 3)));
        List<ItemEntity> items = server.getEntitiesOfClass(ItemEntity.class, area, entity -> entity.isAlive() && !entity.getItem().isEmpty());
        if (items.isEmpty()) {
            return found;
        }
        UUID owner = ECProtection.actingOwner(this);
        long now = server.getGameTime();
        for (int i = 0; i < SLOT_COUNT; i++) {
            AABB cell = new AABB(cell(i));
            ItemEntity pick = null;
            for (ItemEntity entity : items) {
                if (!entity.getBoundingBox().intersects(cell) || !accepts(i, entity.getItem()) || !usable(entity, owner, now)) {
                    continue;
                }
                if (entity.getUUID().equals(lastClaimed[i])) {
                    pick = entity;
                    break;
                }
                if (pick == null) {
                    pick = entity;
                }
            }
            found[i] = pick;
        }
        return found;
    }

    // 放开标记放在最后查：读它要 getPersistentData()，没有数据的实体会因此建一个空的 ForgeData
    private static boolean usable(ItemEntity entity, @Nullable UUID owner, long now) {
        return !ECItemEntities.neverPickUp(entity) && ECItemEntities.pickableBy(entity, owner) && !ECItemEntities.forgeReleased(entity, now);
    }

    private void hold(ItemEntity entity, int index) {
        BlockPos cell = cell(index);
        double x = cell.getX() + 0.5D;
        double z = cell.getZ() + 0.5D;
        double dx = entity.getX() - x;
        double dz = entity.getZ() - z;
        Vec3 motion = entity.getDeltaMovement();
        // 只摆水平位置、清水平速度：竖直方向交给重力，落在护板顶面上（格子里铺了地毯之类的也照样落在它上面，不会被硬塞进方块里来回弹）
        if (dx * dx + dz * dz > SNAP_DISTANCE * SNAP_DISTANCE || motion.horizontalDistanceSqr() > 1.0E-4D) {
            entity.setPos(x, entity.getY(), z);
            entity.setDeltaMovement(0D, Math.min(0D, motion.y), 0D);
        }
        if (ECItemEntities.pickupDelay(entity) < HOLD_PICKUP_DELAY) {
            entity.setPickUpDelay(HOLD_PICKUP_DELAY);
        }
        // 年龄 -32768 是永不消失，不动
        if (entity.getAge() != Short.MIN_VALUE) {
            entity.lifespan = Math.max(entity.lifespan, entity.getAge() + LIFESPAN_EXTENSION);
        }
    }

    private boolean slotsLoaded(ServerLevel server) {
        if (testEntitiesLoaded != null) {
            return testEntitiesLoaded;
        }
        return slotsReady(worldPosition, server::isPositionEntityTicking, server::areEntitiesLoaded);
    }

    // isPositionEntityTicking 只看区段可见性和距离：相邻区块的实体是异步读的，要等之后 entityManager.tick 才加进世界，这期间查出来是空的。
    // 锻炉自己那个区块没这个问题：本区块实体没读完时方块实体根本不 tick
    public static boolean slotsReady(BlockPos origin, Predicate<BlockPos> entityTicking, LongPredicate entitiesLoaded) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            BlockPos cell = origin.offset(slot(i));
            if (!entityTicking.test(cell) || !entitiesLoaded.test(ChunkPos.asLong(cell))) {
                return false;
            }
        }
        return true;
    }

    // 方块被拆时只放开、不打标记：共用格子的另一台接着托是对的
    public Component releaseHeld(ServerLevel server, boolean byPlayer) {
        int released = 0;
        long until = server.getGameTime() + RELEASE_TICKS;
        for (ItemEntity entity : findSlotItems(server)) {
            if (entity != null) {
                entity.setNoPickUpDelay();
                if (byPlayer) {
                    ECItemEntities.markForgeReleased(entity, until);
                }
                released++;
            }
        }
        Arrays.fill(lastClaimed, null);
        if (byPlayer) {
            releaseUntil = until;
            resetProgress();
            status = Status.RELEASED;
            setClientState(0, false);
        }
        return Component.translatable("message.essentialcraft5.ember_forge.released", released, RELEASE_TICKS / 20);
    }

    // 挑一句的顺序同每刻判断的顺序
    public Component statusMessage(ServerLevel server) {
        updateStructure(server, true);
        if (!structure.formed()) {
            StructurePattern.Mismatch mismatch = structure.mismatch();
            return (mismatch != null ? mismatch.message().copy() : Component.translatable("message.essentialcraft5.ember_forge.incomplete"))
                    .withStyle(ChatFormatting.RED);
        }
        long now = server.getGameTime();
        if (now < releaseUntil) {
            return Component.translatable("message.essentialcraft5.ember_forge.releasing", Mth.ceil((releaseUntil - now) / 20F))
                    .withStyle(ChatFormatting.GOLD);
        }
        if (RedstonePulse.isPowered(server, worldPosition)) {
            return Component.translatable("message.essentialcraft5.ember_forge.powered", percent()).withStyle(ChatFormatting.GOLD);
        }
        if (!slotsLoaded(server)) {
            return Component.translatable("message.essentialcraft5.ember_forge.unloaded").withStyle(ChatFormatting.GOLD);
        }
        ItemEntity[] found = findSlotItems(server);
        int embers = 0;
        int foci = 0;
        BlockPos firstEmpty = null;
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (found[i] == null) {
                if (isEmberSlot(i)) {
                    embers++;
                } else {
                    foci++;
                }
                if (firstEmpty == null) {
                    firstEmpty = cell(i);
                }
            }
        }
        if (firstEmpty != null) {
            return Component.translatable("message.essentialcraft5.ember_forge.missing", embers, foci,
                    firstEmpty.getX(), firstEmpty.getY(), firstEmpty.getZ()).withStyle(ChatFormatting.GOLD);
        }
        if (!canForgeNow(server)) {
            return Component.translatable("message.essentialcraft5.ember_forge.waiting_night").withStyle(ChatFormatting.GOLD);
        }
        return Component.translatable("message.essentialcraft5.ember_forge.forging", percent()).withStyle(ChatFormatting.GREEN);
    }

    private int percent() {
        int ticks = Math.max(1, ticksRequired());
        return Math.min(100, progress * 100 / ticks);
    }

    private void updateStructure(ServerLevel server, boolean now) {
        boolean was = structure.formed();
        if (now) {
            structure.checkNow(server, worldPosition, Direction.NORTH);
        } else {
            structure.check(server, worldPosition, Direction.NORTH);
        }
        boolean formedNow = structure.formed();
        if (!was && formedNow) {
            StructureFormedTrigger.triggerNearby(server, worldPosition, ECEmberForge.STRUCTURE_ID, 0);
        }
        if (formed != formedNow) {
            formed = formedNow;
            markClientDirty();
        }
    }

    private void setClientState(int newMask, boolean newForging) {
        if (newMask != mask || newForging != forging) {
            mask = newMask;
            forging = newForging;
            markClientDirty();
        }
    }

    /** 进度变了只标记区块要存盘，不像 setChanged 那样通知比较器 */
    private void markSaveDirty() {
        if (level != null) {
            level.blockEntityChanged(worldPosition);
        }
    }

    private void resetProgress() {
        soundCooldown = 0;
        if (progress != 0) {
            progress = 0;
            markSaveDirty();
        }
    }

    // 镜头 32 格以外不放：原版粒子 32 格外、粒子设置「最少」本来就不生成
    @Override
    protected void clientTick() {
        if (level == null) {
            return;
        }
        clientProgress = forging ? clientProgress + 1 : 0;
        if (!formed) {
            return;
        }
        double cx = worldPosition.getX() + 0.5D;
        double cy = worldPosition.getY();
        double cz = worldPosition.getZ() + 0.5D;
        if (!SpellFx.nearCamera(cx, cy, cz, PARTICLE_RANGE)) {
            return;
        }
        RandomSource random = level.random;
        boolean everyFourth = innerRotation % 4 == 0;
        if (everyFourth) {
            SpellFx.spawn(level, cx + (random.nextFloat() - random.nextFloat()) * 3F, cy, cz + (random.nextFloat() - random.nextFloat()) * 3F, 0D, 2D, 0D);
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            if ((mask & (1 << i)) == 0) {
                continue;
            }
            BlockPos offset = slot(i);
            if (isEmberSlot(i)) {
                if (everyFourth) {
                    for (int step = 0; step < 10; step++) {
                        double t = step / 10D;
                        AmbienceParticles.add(level, EMBER_DUST, cx + offset.getX() * t, cy + 0.9D + step / 12.5D, cz + offset.getZ() * t, 0D, 0D, 0D);
                    }
                    AmbienceParticles.add(level, ParticleTypes.FLAME, cx + offset.getX(), cy + 2D, cz + offset.getZ(), 0D, 0D, 0D);
                }
                if (!forging && random.nextInt(40) == 0) {
                    level.playLocalSound(cx + offset.getX(), cy + offset.getY(), cz + offset.getZ(), SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.2F, 2F, false);
                }
            } else if (everyFourth) {
                // 传送门粒子从「起点 + 速度」飞回起点：放在锻炉上方、速度指向焦点，看起来是从焦点流进锻炉
                AmbienceParticles.add(level, ParticleTypes.PORTAL, cx, cy + 0.9D, cz, offset.getX(), 1D, offset.getZ());
                AmbienceParticles.add(level, FOCUS_DUST, cx + offset.getX(), cy + 2.7D, cz + offset.getZ(), 0D, 0D, 0D);
            }
        }
        if (forging) {
            int lava = Math.min(5, clientProgress / 100);
            for (int i = 0; i < lava; i++) {
                AmbienceParticles.add(level, ParticleTypes.LAVA, worldPosition.getX() + random.nextDouble(), cy + 1D, worldPosition.getZ() + random.nextDouble(), 0D, 0D, 0D);
            }
        }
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

    public int heldMask() {
        return mask;
    }

    public boolean isForging() {
        return forging;
    }

    @Nullable
    public BlockPos mismatchOffset() {
        return structure.mismatch() == null ? null : structure.mismatch().offset();
    }

    public long scansForTest() {
        return scans;
    }

    public int forgedCountForTest() {
        return forgedCount;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        structure.save(tag);
        if (progress > 0) {
            tag.putInt(TAG_PROGRESS, progress);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        structure.load(tag);
        progress = Math.max(0, tag.getInt(TAG_PROGRESS));
        // 下面三个只在更新包里（客户端）；存档里没有
        if (tag.contains(TAG_FORMED, Tag.TAG_BYTE)) {
            formed = tag.getBoolean(TAG_FORMED);
        }
        if (tag.contains(TAG_MASK, Tag.TAG_BYTE)) {
            mask = tag.getByte(TAG_MASK) & ALL_SLOTS;
        }
        if (tag.contains(TAG_FORGING, Tag.TAG_BYTE)) {
            forging = tag.getBoolean(TAG_FORGING);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        // 进度只有服务端要；附近的人只要知道成形、哪几格托着东西、在不在锻造
        tag.remove(TAG_PROGRESS);
        tag.putBoolean(TAG_FORMED, formed);
        tag.putByte(TAG_MASK, (byte) mask);
        tag.putBoolean(TAG_FORGING, forging);
        return tag;
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "EmberForge[%s %s progress=%d mask=%s]", worldPosition.toShortString(), status, progress, Integer.toBinaryString(mask));
    }

    @Override
    protected boolean ambientWorking() {
        return status == Status.FORGING;
    }

    @Override
    protected MachineAmbience.Profile ambience() {
        return MachineAmbiences.EMBER_FORGE;
    }
}
