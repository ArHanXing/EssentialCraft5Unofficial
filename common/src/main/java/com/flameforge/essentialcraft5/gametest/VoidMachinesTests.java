package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.block.DimensionalTransceiverBlock;
import com.flameforge.essentialcraft5.block.DyeableBlock;
import com.flameforge.essentialcraft5.blockentity.DeferredMachineTicks;
import com.flameforge.essentialcraft5.blockentity.DimensionalTransceiverBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MRUBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MagicalFurnaceBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MagicalTeleporterBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MagicalTeleporterBlockEntity.Status;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.data.VanillaStackData;
import com.flameforge.essentialcraft5.item.BoundGemItem;
import com.flameforge.essentialcraft5.item.creative.CreativeOnly;
import com.flameforge.essentialcraft5.matrix.MatrixRank;
import com.flameforge.essentialcraft5.mru.MRULink;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECBlocks;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECHoannaNature;
import com.flameforge.essentialcraft5.registry.ECHoannaPortal;
import com.flameforge.essentialcraft5.registry.ECItems;
import com.flameforge.essentialcraft5.registry.ECMaterials;
import com.flameforge.essentialcraft5.registry.ECVoidMachines;
import com.flameforge.essentialcraft5.structure.StructurePattern;
import com.flameforge.essentialcraft5.teleport.ECTeleport;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;

// 测试玩家不在世界实体表里，实体查询找不到：先挪到机器顶上，再用 setTestOccupant 登记成这台上面的人。
// 测试玩家不能真换维度，由 ECTeleport.setTestDimensionChange 接住；只有被 EntityTravelToDimensionEvent 取消那条真调 changeDimension。
// 跨维度的和换熔炉配方表的各放单独 batch：后者免得半路清掉各台共用的配方缓存，打乱同批的查询计数。
// 传送器到落点方块三轴距离和 8，同维度费用 (int)(500 × 8 / 3) = 1333。
@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class VoidMachinesTests {

    private static final String EMPTY = "empty";
    private static final String EMPTY_LARGE = "empty_large";
    private static final String DIM_BATCH = "void_machines_dim";
    private static final String RECIPE_BATCH = "void_machines_recipe";
    private static final int HOANNA_Y = 300;

    private static final BlockPos TELEPORTER = new BlockPos(5, 1, 5);
    private static final BlockPos FLOOR = new BlockPos(9, 1, 9);
    private static final int SAME_DIM_COST = 1333;
    private static final BlockPos FURNACE = new BlockPos(5, 2, 5);

    private VoidMachinesTests() {
    }

    private static BlockEntity build(GameTestHelper helper, StructurePattern pattern, BlockPos anchor) {
        int index = 0;
        for (Map.Entry<BlockPos, StructurePattern.Rule> entry : pattern.rules().entrySet()) {
            if (entry.getValue().isOptional()) {
                continue;
            }
            BlockState state = entry.getValue().displayState();
            if (state.hasProperty(DyeableBlock.COLOR)) {
                state = state.setValue(DyeableBlock.COLOR, DyeColor.values()[index++ % DyeColor.values().length]);
            }
            helper.setBlock(anchor.offset(entry.getKey()), state);
        }
        return helper.getBlockEntity(anchor);
    }

    private static MagicalTeleporterBlockEntity buildTeleporter(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = (MagicalTeleporterBlockEntity) build(helper, ECVoidMachines.TELEPORTER_STRUCTURE, TELEPORTER);
        be.structure().checkNow(helper.getLevel(), be.getBlockPos(), Direction.NORTH);
        return be;
    }

    private static MagicalFurnaceBlockEntity buildFurnace(GameTestHelper helper) {
        MagicalFurnaceBlockEntity be = (MagicalFurnaceBlockEntity) build(helper, ECVoidMachines.FURNACE_STRUCTURE, FURNACE);
        be.structure().checkNow(helper.getLevel(), be.getBlockPos(), Direction.NORTH);
        return be;
    }

    private static ItemStack gem(GlobalPos target) {
        ItemStack stack = new ItemStack(ECItems.BOUND_GEM.get());
        BoundGemItem.bind(stack, target, false);
        return stack;
    }

    private static GlobalPos here(GameTestHelper helper, BlockPos relative) {
        return GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(relative));
    }

    private static void aim(MagicalTeleporterBlockEntity be, GlobalPos target, int mru) {
        be.getInventory().setStackInSlot(MagicalTeleporterBlockEntity.SLOT_DESTINATION, gem(target));
        be.getMRUStorage().setMRU(mru);
    }

    private static void standOn(GameTestHelper helper, MagicalTeleporterBlockEntity be, ServerPlayer player) {
        BlockPos pos = be.getBlockPos();
        player.moveTo(pos.getX() + 0.5D, pos.getY() + 1D, pos.getZ() + 0.5D, 0F, 0F);
        MagicalTeleporterBlockEntity.setTestOccupant(helper.getLevel(), pos, player);
    }

    // 矩阵设成九阶，跨维度的测试不被海纳尔的阶门挡住
    private static ServerPlayer standOn(GameTestHelper helper, MagicalTeleporterBlockEntity be) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        PlayerDataEvents.get(player).setMatrixRank(MatrixRank.MAX);
        standOn(helper, be, player);
        return player;
    }

    private static void stepOff(GameTestHelper helper, MagicalTeleporterBlockEntity be) {
        MagicalTeleporterBlockEntity.setTestOccupant(helper.getLevel(), be.getBlockPos(), null);
    }

    private static boolean stillOnTop(ServerPlayer player, MagicalTeleporterBlockEntity be) {
        return player.blockPosition().equals(be.getBlockPos().above());
    }

    private static long lastPacedTick;

    // GameTest 服不等下一刻，空转时一秒一百多刻；这一批排在刚开服时（批次顺序按批次名的哈希），区块线程还冷，
    // 250 刻只有两三秒，目的地区块生成赶不上，所以每刻至少隔 50 ms。同一刻里几条测试都调也只等一次。
    private static void paceRealTime(GameTestHelper helper) {
        helper.onEachTick(() -> {
            long wait = lastPacedTick + 50_000_000L - System.nanoTime();
            if (wait > 0L) {
                LockSupport.parkNanos(wait);
            }
            lastPacedTick = System.nanoTime();
        });
    }

    private static ServerLevel realHoanna(GameTestHelper helper) {
        ServerLevel hoanna = helper.getLevel().getServer().getLevel(ECHoanna.LEVEL);
        helper.assertTrue(hoanna != null, "GameTest 服里应有真海纳尔世界（见 HoannaFrameworkTests.hoannaLevelInGameTest）");
        return hoanna;
    }

    private static BlockPos hoannaFloor(GameTestHelper helper) {
        BlockPos abs = helper.absolutePos(TELEPORTER);
        return new BlockPos(abs.getX(), HOANNA_Y, abs.getZ());
    }

    private static void prepareHoannaFloor(ServerLevel hoanna, BlockPos floor) {
        hoanna.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(floor), 1, floor);
        hoanna.setBlock(floor, Blocks.STONE.defaultBlockState(), 3);
        hoanna.setBlock(floor.above(), Blocks.AIR.defaultBlockState(), 3);
        hoanna.setBlock(floor.above(2), Blocks.AIR.defaultBlockState(), 3);
    }

    private static ItemEntity drop(GameTestHelper helper, Vec3 relative, ItemStack stack) {
        Vec3 at = helper.absoluteVec(relative);
        ItemEntity entity = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, stack, 0D, 0D, 0D);
        helper.getLevel().addFreshEntity(entity);
        return entity;
    }

    private static ItemEntity dropOnFurnace(GameTestHelper helper, ItemStack stack) {
        return drop(helper, new Vec3(FURNACE.getX() + 0.5D, FURNACE.getY() + 1.1D, FURNACE.getZ() + 0.5D), stack);
    }

    private static int countAt(GameTestHelper helper, BlockPos furnaceOffset, Item item) {
        AABB box = new AABB(helper.absolutePos(FURNACE.offset(furnaceOffset))).inflate(0.5D);
        int count = 0;
        for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, box, ItemEntity::isAlive)) {
            if (entity.getItem().is(item)) {
                count += entity.getItem().getCount();
            }
        }
        return count;
    }

    private static int countAll(GameTestHelper helper, BlockPos furnaceOffset) {
        AABB box = new AABB(helper.absolutePos(FURNACE.offset(furnaceOffset))).inflate(0.5D);
        int count = 0;
        for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, box, ItemEntity::isAlive)) {
            count += entity.getItem().getCount();
        }
        return count;
    }

    private static <E extends net.neoforged.bus.api.Event> Runnable listen(Class<E> type, Consumer<E> listener) {
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, type, listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterStructure(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        ServerLevel level = helper.getLevel();
        helper.assertTrue(be.structure().formed(), "摆全了应成形，不符：" + be.mismatchOffset());
        helper.assertTrue(ECVoidMachines.TELEPORTER_STRUCTURE.rules().size() == 41, "结构应是 36 虚空石 + 4 护板 + 机器本身，实际 "
                + ECVoidMachines.TELEPORTER_STRUCTURE.rules().size() + " 格");
        BlockPos plating = new BlockPos(0, 0, -2);
        helper.setBlock(TELEPORTER.offset(plating), Blocks.STONE);
        be.structure().checkNow(level, be.getBlockPos(), Direction.NORTH);
        helper.assertTrue(!be.structure().formed() && plating.equals(be.mismatchOffset()), "少一块护板应不成形、报 (0, 0, -2)，实际 " + be.mismatchOffset());
        helper.setBlock(TELEPORTER.offset(plating), ECVoidMachines.MAGIC_PLATING.displayState());
        be.structure().checkNow(level, be.getBlockPos(), Direction.NORTH);
        helper.assertTrue(be.structure().formed(), "放回护板应重新成形");

        BlockPos pillar = new BlockPos(2, 2, 1);
        helper.runAtTickTime(25, () -> {
            helper.assertTrue(be.isFormed(), "跑起来以后应成形（同步给客户端的标记）");
            helper.setBlock(TELEPORTER.offset(pillar), Blocks.AIR);
        });
        helper.runAtTickTime(47, () -> {
            helper.assertTrue(!be.isFormed() && pillar.equals(be.mismatchOffset()),
                    "拆掉柱子 ≤ 20 刻应判为不成形、报 (2, 2, 1)，实际成形=" + be.isFormed() + "，不符 " + be.mismatchOffset());
            helper.succeed();
        });
    }

    // 结构缓存每 20 刻才复查一次（第 0、20、40 刻左右），第 24 刻拆、第 30 刻左右到点，到点时不复查就照样传了
    @GameTest(template = EMPTY_LARGE, timeoutTicks = 100)
    public static void teleporterRechecksStructureOnArrival(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, Blocks.STONE);
        be.setTestOverrides(null, null, 30, null, false);
        aim(be, here(helper, FLOOR), 5000);
        ServerPlayer player = standOn(helper, be);
        BlockPos pillar = TELEPORTER.offset(2, 2, 1);
        helper.runAtTickTime(24, () -> {
            helper.assertTrue(be.status() == Status.CHARGING && be.isFormed(), "拆之前应在蓄能、成形：状态 " + be.status());
            helper.setBlock(pillar, Blocks.AIR);
        });
        helper.runAtTickTime(36, () -> {
            helper.assertTrue(be.status() == Status.INCOMPLETE && be.progress() == 0, "到点复查应发现结构不全：状态 " + be.status() + "，进度 " + be.progress());
            helper.assertTrue(stillOnTop(player, be) && be.getMRUStorage().getMRU() == 5000, "不传不扣：位置 " + player.position() + "，MRU " + be.getMRUStorage().getMRU());
            helper.assertTrue(!be.mustStepOff(player.getUUID()), "结构不全不要求先走下来");
            stepOff(helper, be);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterCost(GameTestHelper helper) {
        BlockPos o = BlockPos.ZERO;
        helper.assertTrue(MagicalTeleporterBlockEntity.cost(o, new BlockPos(1, 0, 0), false, 500, 50_000) == 166, "(1,0,0) 应为 166");
        helper.assertTrue(MagicalTeleporterBlockEntity.cost(o, new BlockPos(30, 0, 0), false, 500, 50_000) == 5000, "(30,0,0) 应为 5000");
        helper.assertTrue(MagicalTeleporterBlockEntity.cost(o, new BlockPos(10, -10, 10), false, 500, 50_000) == 5000, "(10,-10,10) 应为 5000");
        helper.assertTrue(MagicalTeleporterBlockEntity.cost(o, new BlockPos(299, 0, 0), false, 500, 50_000) == 49_833, "(299,0,0) 应为 49833");
        helper.assertTrue(MagicalTeleporterBlockEntity.cost(o, new BlockPos(300, 0, 0), false, 500, 50_000) == 50_000, "三轴和 300 封顶");
        helper.assertTrue(MagicalTeleporterBlockEntity.cost(o, new BlockPos(1_000_000, 0, 0), false, 500, 50_000) == 50_000, "远处封顶、不溢出");
        helper.assertTrue(MagicalTeleporterBlockEntity.cost(o, new BlockPos(1, 0, 0), true, 500, 50_000) == 50_000, "跨维度 = 容量");

        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        aim(be, here(helper, FLOOR), 0);
        helper.assertTrue(be.cost() == SAME_DIM_COST, "落点三轴和 8：应为 1333，实际 " + be.cost());
        be.setTestOverrides(1000, 300, null, null, false);
        helper.assertTrue(be.cost() == 800 && be.getMRUStorage().getMaxMRU() == 1000, "单价 300 → 800、容量覆盖 1000：实际 " + be.cost() + " / " + be.getMRUStorage().getMaxMRU());
        be.setTestOverrides(500, 300, null, null, false);
        helper.assertTrue(be.cost() == 500, "封顶跟着容量覆盖走：实际 " + be.cost());
        be.getInventory().setStackInSlot(MagicalTeleporterBlockEntity.SLOT_DESTINATION, gem(GlobalPos.of(ECHoanna.LEVEL, helper.absolutePos(FLOOR))));
        helper.assertTrue(be.cost() == 500, "跨维度 = 容量（覆盖后 500）：实际 " + be.cost());
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterTeleports(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, Blocks.SMOOTH_STONE_SLAB);
        be.setTestOverrides(null, null, 10, null, false);
        aim(be, here(helper, FLOOR), 2000);
        ServerPlayer player = standOn(helper, be);
        Vec3 landing = helper.absoluteVec(new Vec3(FLOOR.getX() + 0.5D, FLOOR.getY() + 0.5D, FLOOR.getZ() + 0.5D));
        helper.runAtTickTime(5, () -> {
            helper.assertTrue(stillOnTop(player, be) && be.progress() > 0 && be.progress() < 10 && be.status() == Status.CHARGING,
                    "没到点不传：进度 " + be.progress() + "，状态 " + be.status());
            helper.assertTrue(be.chargeStart() >= 0L, "蓄能时有开始时刻（给客户端画粒子）");
            helper.assertTrue(be.preview() == ECTeleport.Result.OK && be.currentCost() == SAME_DIM_COST, "界面预览：落点安全、费用 1333，实际 " + be.preview() + " / " + be.currentCost());
        });
        helper.runAtTickTime(20, () -> {
            helper.assertTrue(player.position().distanceToSqr(landing) < 1.0E-6D, "应落在台阶顶面 " + landing + "，实际 " + player.position());
            helper.assertTrue(be.getMRUStorage().getMRU() == 2000 - SAME_DIM_COST, "应正好扣 1333，剩 " + be.getMRUStorage().getMRU());
            helper.assertTrue(be.progress() == 0 && be.chargeStart() < 0L, "传完进度清零、停止蓄能动画");
            helper.assertTrue(player.fallDistance == 0F, "传完清摔落距离");
            stepOff(helper, be);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterArrivalDeferredWhenParallel(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, Blocks.SMOOTH_STONE_SLAB);
        be.setTestOverrides(null, null, 40, null, false);
        be.setTestParallel(true);
        aim(be, here(helper, FLOOR), 2000);
        ServerPlayer player = standOn(helper, be);
        Vec3 landing = helper.absoluteVec(new Vec3(FLOOR.getX() + 0.5D, FLOOR.getY() + 0.5D, FLOOR.getZ() + 0.5D));
        helper.runAtTickTime(5, () -> {
            helper.assertTrue(be.progress() > 0 && be.status() == Status.CHARGING, "蓄能的刻不挪：进度 " + be.progress() + "，状态 " + be.status());
            ServerLevel level = helper.getLevel();
            for (int i = 0; i < 40 && be.progress() < 39; i++) {
                MRUBlockEntity.tickServer(level, be.getBlockPos(), be.getBlockState(), be);
            }
            helper.assertTrue(be.progress() == 39, "应蓄到差一刻：进度 " + be.progress());
            MRUBlockEntity.tickServer(level, be.getBlockPos(), be.getBlockState(), be);
            helper.assertTrue(be.progress() == 39 && stillOnTop(player, be) && be.getMRUStorage().getMRU() == 2000,
                    "到点的那一刻只排队：进度 " + be.progress() + "，位置 " + player.position() + "，MRU " + be.getMRUStorage().getMRU());
            helper.assertTrue(DeferredMachineTicks.drain() >= 1, "刻末应补跑到这一台");
            helper.assertTrue(player.position().distanceToSqr(landing) < 1.0E-6D, "补跑后应落在台阶顶面 " + landing + "，实际 " + player.position());
            helper.assertTrue(be.getMRUStorage().getMRU() == 2000 - SAME_DIM_COST && be.progress() == 0,
                    "补跑后扣 1333、进度清零：剩 " + be.getMRUStorage().getMRU() + "，进度 " + be.progress());
            stepOff(helper, be);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE, batch = DIM_BATCH)
    public static void teleporterCrossDimensionDeferredWhenParallel(GameTestHelper helper) {
        ServerLevel hoanna = realHoanna(helper);
        BlockPos floor = hoannaFloor(helper);
        prepareHoannaFloor(hoanna, floor);
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        be.setTestOverrides(1000, null, 5, null, false);
        be.setTestParallel(true);
        aim(be, GlobalPos.of(ECHoanna.LEVEL, floor), 1000);
        ServerPlayer player = standOn(helper, be);
        List<ServerLevel> dests = new ArrayList<>();
        ECTeleport.setTestDimensionChange(player.getUUID(), (moved, dest, info) -> {
            dests.add(dest);
            return true;
        });
        helper.runAtTickTime(2, () -> {
            int before = be.progress();
            MRUBlockEntity.tickServer(helper.getLevel(), be.getBlockPos(), be.getBlockState(), be);
            helper.assertTrue(be.progress() == before, "跨维度的台这一刻只排队，进度不该动：" + before + " → " + be.progress());
        });
        helper.runAtTickTime(20, () -> {
            ECTeleport.setTestDimensionChange(player.getUUID(), null);
            stepOff(helper, be);
            hoanna.setBlock(floor, Blocks.AIR.defaultBlockState(), 3);
            helper.assertTrue(dests.size() == 1 && dests.get(0) == hoanna, "应换到真海纳尔世界一次，实际 " + dests.size() + " 次");
            helper.assertTrue(be.getMRUStorage().getMRU() == 0, "扣掉整个容量，剩 " + be.getMRUStorage().getMRU());
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterFreezesWithoutMru(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, Blocks.STONE);
        be.setTestOverrides(null, null, 40, null, false);
        aim(be, here(helper, FLOOR), SAME_DIM_COST - 1);
        ServerPlayer player = standOn(helper, be);
        AtomicInteger frozen = new AtomicInteger(-1);
        helper.runAtTickTime(10, () -> {
            helper.assertTrue(be.progress() == 0 && be.status() == Status.NO_MRU, "差 1 MRU 不应蓄能：进度 " + be.progress() + "，状态 " + be.status());
            be.getMRUStorage().setMRU(SAME_DIM_COST);
        });
        helper.runAtTickTime(20, () -> {
            helper.assertTrue(be.progress() >= 5 && be.progress() < 40, "补上后应接着走，进度 " + be.progress());
            frozen.set(be.progress());
            be.getMRUStorage().setMRU(0);
        });
        helper.runAtTickTime(30, () -> {
            helper.assertTrue(be.progress() == frozen.get() && be.status() == Status.NO_MRU,
                    "半路没了 MRU 应冻结在 " + frozen.get() + "，实际 " + be.progress() + "，状态 " + be.status());
            helper.assertTrue(stillOnTop(player, be), "没传");
            stepOff(helper, be);
            helper.succeed();
        });
    }

    // 原作不清零：A 站 200 刻离开、B 再站 50 刻就被传走
    @GameTest(template = EMPTY_LARGE)
    public static void teleporterOccupantChangeResets(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, Blocks.STONE);
        be.setTestOverrides(null, null, 40, null, false);
        aim(be, here(helper, FLOOR), 5000);
        ServerPlayer first = standOn(helper, be);
        ServerPlayer second = ProtectionFrameworkTests.realPlayer(helper);
        helper.runAtTickTime(10, () -> {
            helper.assertTrue(be.progress() >= 6, "第一个人应在蓄能，进度 " + be.progress());
            first.moveTo(first.getX() + 3D, first.getY(), first.getZ());
            standOn(helper, be, second);
        });
        helper.runAtTickTime(12, () -> {
            helper.assertTrue(be.progress() >= 1 && be.progress() <= 2, "换人应从 0 重新算，进度 " + be.progress());
            stepOff(helper, be);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterRedstoneFreezes(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, Blocks.STONE);
        be.setTestOverrides(null, null, 60, null, false);
        aim(be, here(helper, FLOOR), 5000);
        standOn(helper, be);
        BlockPos power = TELEPORTER.below();
        AtomicInteger frozen = new AtomicInteger(-1);
        helper.runAtTickTime(5, () -> helper.setBlock(power, Blocks.REDSTONE_BLOCK));
        helper.runAtTickTime(7, () -> frozen.set(be.progress()));
        helper.runAtTickTime(15, () -> {
            helper.assertTrue(frozen.get() > 0 && be.progress() == frozen.get() && be.status() == Status.POWERED,
                    "有红石应冻结在 " + frozen.get() + "，实际 " + be.progress() + "，状态 " + be.status());
            helper.setBlock(power, Blocks.AIR);
        });
        helper.runAtTickTime(20, () -> {
            helper.assertTrue(be.progress() > frozen.get() && be.status() == Status.CHARGING, "撤掉红石应接着走，进度 " + be.progress());
            stepOff(helper, be);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public static void teleportLandingRules(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        record Case(BlockPos floor, BlockState state, double top) {
        }
        List<Case> ok = List.of(
                new Case(new BlockPos(0, 1, 0), Blocks.STONE.defaultBlockState(), 1D),
                new Case(new BlockPos(2, 1, 0), Blocks.SMOOTH_STONE_SLAB.defaultBlockState(), 0.5D),
                new Case(new BlockPos(4, 1, 0), Blocks.OAK_FENCE.defaultBlockState(), 1.5D),
                new Case(new BlockPos(0, 1, 2), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false), 0.4375D));
        for (Case c : ok) {
            helper.setBlock(c.floor(), c.state());
            BlockPos abs = helper.absolutePos(c.floor());
            ECTeleport.Check check = ECTeleport.check(null, level, abs, null);
            Vec3 expected = new Vec3(abs.getX() + 0.5D, abs.getY() + c.top(), abs.getZ() + 0.5D);
            helper.assertTrue(check.ok() && check.landing() != null && check.landing().distanceToSqr(expected) < 1.0E-9D,
                    c.state() + " 应能站、落点 " + expected + "，实际 " + check.result() + " " + check.landing());
        }

        helper.assertTrue(ECTeleport.check(null, level, helper.absolutePos(new BlockPos(2, 1, 2)), null).result() == ECTeleport.Result.NO_FLOOR,
                "脚下空气应 NO_FLOOR");
        helper.setBlock(new BlockPos(2, 1, 2), Blocks.WATER);
        helper.assertTrue(ECTeleport.check(null, level, helper.absolutePos(new BlockPos(2, 1, 2)), null).result() == ECTeleport.Result.NO_FLOOR,
                "脚下是水应 NO_FLOOR");
        helper.setBlock(new BlockPos(2, 1, 2), Blocks.AIR);

        BlockPos feetBlocked = new BlockPos(4, 1, 2);
        helper.setBlock(feetBlocked, Blocks.STONE);
        helper.setBlock(feetBlocked.above(), Blocks.STONE);
        helper.assertTrue(ECTeleport.check(null, level, helper.absolutePos(feetBlocked), null).result() == ECTeleport.Result.BLOCKED, "脚那格有方块应 BLOCKED");
        BlockPos headBlocked = new BlockPos(0, 1, 4);
        helper.setBlock(headBlocked, Blocks.STONE);
        helper.setBlock(headBlocked.above(2), Blocks.STONE);
        helper.assertTrue(ECTeleport.check(null, level, helper.absolutePos(headBlocked), null).result() == ECTeleport.Result.BLOCKED, "头那格有方块应 BLOCKED");

        BlockPos lava = new BlockPos(2, 1, 4);
        helper.setBlock(lava, Blocks.STONE);
        level.setBlock(helper.absolutePos(lava.above()), Blocks.LAVA.defaultBlockState(), 18);
        helper.assertTrue(ECTeleport.check(null, level, helper.absolutePos(lava), null).result() == ECTeleport.Result.HAZARD, "脚那格有岩浆应 HAZARD");
        level.setBlock(helper.absolutePos(lava.above()), Blocks.AIR.defaultBlockState(), 18);
        BlockPos fire = new BlockPos(4, 1, 4);
        helper.setBlock(fire, Blocks.NETHERRACK);
        level.setBlock(helper.absolutePos(fire.above()), Blocks.FIRE.defaultBlockState(), 18);
        helper.assertTrue(ECTeleport.check(null, level, helper.absolutePos(fire), null).result() == ECTeleport.Result.HAZARD, "脚那格有火应 HAZARD");
        level.setBlock(helper.absolutePos(fire.above()), Blocks.AIR.defaultBlockState(), 18);
        BlockPos litCampfire = new BlockPos(0, 1, 2);
        helper.setBlock(litCampfire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        helper.assertTrue(ECTeleport.check(null, level, helper.absolutePos(litCampfire), null).result() == ECTeleport.Result.HAZARD, "点着的营火当落点应 HAZARD");

        BlockPos top = new BlockPos(helper.absolutePos(BlockPos.ZERO).getX(), level.getMaxBuildHeight() - 1, helper.absolutePos(BlockPos.ZERO).getZ());
        level.setBlock(top, Blocks.STONE.defaultBlockState(), 18);
        try {
            helper.assertTrue(ECTeleport.check(null, level, top, null).ok(), "最高那层方块上应能站，实际 " + ECTeleport.check(null, level, top, null).result());
            // 落脚格在建筑高度以外时只查脚下那格，不然落脚格永远算没加载，PENDING 到 100 刻超时
            ServerPlayer climber = ProtectionFrameworkTests.realPlayer(helper);
            ECTeleport.Result withPlayer = ECTeleport.check(climber, level, top, "top").result();
            helper.assertTrue(withPlayer == ECTeleport.Result.OK, "真玩家站最高那层方块应 OK，实际 " + withPlayer);
            helper.assertTrue(ECTeleport.check(null, level, top.above(), null).result() == ECTeleport.Result.OUT_OF_WORLD, "建筑高度以外应 OUT_OF_WORLD");
        } finally {
            level.setBlock(top, Blocks.AIR.defaultBlockState(), 18);
        }

        BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(2_000_000, 0, 0);
        helper.assertTrue(ECTeleport.check(null, level, far, null).result() == ECTeleport.Result.UNLOADED, "没加载的区块应 UNLOADED");
        helper.assertTrue(level.getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, "检查不应加载区块");

        BlockPos stone = ok.get(0).floor();
        BlockPos fence = ok.get(2).floor();
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        ServerPlayer other = ProtectionFrameworkTests.realPlayer(helper);
        try (ProtectionFrameworkTests.Claims claims = ProtectionFrameworkTests.Claims.open(helper).deny(stone.above()).deny(fence)) {
            helper.assertTrue(ECTeleport.check(null, level, helper.absolutePos(stone), null).ok(), "不给玩家（预览）不查权限");
            helper.assertTrue(ECTeleport.check(player, level, helper.absolutePos(stone), "a").result() == ECTeleport.Result.DENIED, "落脚格被拒应 DENIED");
            helper.assertTrue(ECTeleport.check(other, level, helper.absolutePos(fence), "b").result() == ECTeleport.Result.DENIED,
                    "只有脚下那格被拒也应 DENIED（有的保护模组不管空气格）");
            helper.assertTrue(claims.breaks(stone.above()) == 1 && claims.breaks(fence.above()) == 1 && claims.breaks(fence) == 1,
                    "落脚格、脚下格各探测一次：" + claims.breaks(stone.above()) + " / " + claims.breaks(fence.above()) + " / " + claims.breaks(fence));
            helper.assertTrue(ECTeleport.check(player, level, helper.absolutePos(ok.get(1).floor()), "c").ok(), "没被拒的格子照常 OK");
        }
        helper.succeed();
    }

    // 每种摆完立刻检查：后摆的方块可能让前面立不住的植物掉下来
    @GameTest(template = EMPTY_LARGE)
    public static void teleportLandingHazards(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockState stone = Blocks.STONE.defaultBlockState();
        BlockState grassBlock = Blocks.GRASS_BLOCK.defaultBlockState();
        record Case(String name, BlockPos target, ECTeleport.Result expected, BlockPos ground) {
        }
        List<Case> cases = new ArrayList<>();
        Consumer<Case> verify = c -> {
            ECTeleport.Check check = ECTeleport.check(null, level, helper.absolutePos(c.target()), null);
            helper.assertTrue(check.result() == c.expected(), c.name() + " 应为 " + c.expected() + "，实际 " + check.result());
            if (c.ground() != null) {
                BlockPos ground = c.ground();
                Vec3 expected = helper.absoluteVec(new Vec3(ground.getX() + 0.5D, ground.getY() + 1D, ground.getZ() + 0.5D));
                helper.assertTrue(check.landing() != null && check.landing().distanceToSqr(expected) < 1.0E-9D,
                        c.name() + " 应落在 " + expected + "，实际 " + check.landing());
            }
            cases.add(c);
        };

        helper.setBlock(new BlockPos(1, 1, 1), Blocks.MAGMA_BLOCK);
        verify.accept(new Case("落脚面是岩浆块", new BlockPos(1, 1, 1), ECTeleport.Result.HAZARD, null));
        helper.setBlock(new BlockPos(4, 0, 1), Blocks.SAND);
        helper.setBlock(new BlockPos(4, 1, 1), Blocks.CACTUS);
        verify.accept(new Case("落脚面是仙人掌", new BlockPos(4, 1, 1), ECTeleport.Result.HAZARD, null));
        helper.setBlock(new BlockPos(7, 0, 1), Blocks.SAND);
        helper.setBlock(new BlockPos(7, 1, 1), ECHoannaNature.DREAD_CACTUS.get());
        verify.accept(new Case("落脚面是恐惧仙人掌", new BlockPos(7, 1, 1), ECTeleport.Result.HAZARD, null));

        helper.setBlock(new BlockPos(1, 1, 4), stone);
        helper.setBlock(new BlockPos(1, 2, 4), Blocks.POWDER_SNOW);
        verify.accept(new Case("脚那格是细雪", new BlockPos(1, 1, 4), ECTeleport.Result.HAZARD, null));
        helper.setBlock(new BlockPos(4, 1, 4), grassBlock);
        helper.setBlock(new BlockPos(4, 2, 4), Blocks.SWEET_BERRY_BUSH);
        verify.accept(new Case("脚那格是甜浆果丛", new BlockPos(4, 1, 4), ECTeleport.Result.HAZARD, null));
        helper.setBlock(new BlockPos(7, 1, 4), grassBlock);
        helper.setBlock(new BlockPos(7, 2, 4), Blocks.WITHER_ROSE);
        verify.accept(new Case("脚那格是凋灵玫瑰", new BlockPos(7, 1, 4), ECTeleport.Result.HAZARD, null));

        helper.setBlock(new BlockPos(1, 1, 7), Blocks.NETHERRACK);
        level.setBlock(helper.absolutePos(new BlockPos(1, 2, 7)), Blocks.FIRE.defaultBlockState(), 18);
        verify.accept(new Case("宝石点在火上（落到下面，火在脚那格）", new BlockPos(1, 2, 7), ECTeleport.Result.HAZARD, null));
        level.setBlock(helper.absolutePos(new BlockPos(1, 2, 7)), Blocks.AIR.defaultBlockState(), 18);
        helper.setBlock(new BlockPos(4, 1, 7), grassBlock);
        helper.setBlock(new BlockPos(4, 2, 7), Blocks.SHORT_GRASS);
        verify.accept(new Case("宝石点在矮草上", new BlockPos(4, 2, 7), ECTeleport.Result.OK, new BlockPos(4, 1, 7)));
        helper.setBlock(new BlockPos(7, 1, 7), stone);
        helper.setBlock(new BlockPos(7, 2, 7), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 1));
        verify.accept(new Case("宝石点在一层雪上", new BlockPos(7, 2, 7), ECTeleport.Result.OK, new BlockPos(7, 1, 7)));

        helper.setBlock(new BlockPos(4, 1, 9), stone);
        helper.setBlock(new BlockPos(5, 1, 9), Blocks.SAND);
        helper.setBlock(new BlockPos(5, 2, 9), Blocks.CACTUS);
        helper.setBlock(new BlockPos(3, 1, 9), grassBlock);
        helper.setBlock(new BlockPos(3, 2, 9), Blocks.WITHER_ROSE);
        verify.accept(new Case("旁边一格有仙人掌和凋灵玫瑰", new BlockPos(4, 1, 9), ECTeleport.Result.OK, new BlockPos(4, 1, 9)));
        helper.assertTrue(cases.size() == 10, "十种都查过：" + cases.size());
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterUnknownVerdictsWait(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, Blocks.STONE);
        be.setTestOverrides(null, null, 40, null, false);
        aim(be, here(helper, FLOOR), 5000);
        ServerPlayer lander = ProtectionFrameworkTests.realPlayer(helper);
        ServerPlayer rider = standOn(helper, be);
        BlockPos spend = helper.absolutePos(new BlockPos(1, 1, 1));
        try {
            ECProtection.Config.setMaxProbesPerPlayerTickForTest(1);
            ECProtection.check(lander, level, spend, "spend");
            ECTeleport.Result landing = ECTeleport.check(lander, level, helper.absolutePos(FLOOR), "landing").result();
            helper.assertTrue(landing == ECTeleport.Result.PENDING, "预算用完：落点应 PENDING，实际 " + landing);
            ECProtection.check(rider, level, spend, "spend");
            tick(helper, be);
            helper.assertTrue(be.status() == Status.WAITING && be.progress() == 0, "预算用完：传送器那格应 WAITING、进度 0，实际 " + be.status() + " / " + be.progress());
            helper.assertTrue(!be.mustStepOff(rider.getUUID()), "给不出结论不要求先走下来");
        } finally {
            ECProtection.Config.setMaxProbesPerPlayerTickForTest(null);
        }
        helper.runAtTickTime(8, () -> {
            helper.assertTrue(be.status() == Status.CHARGING && be.progress() > 0, "下一刻预算恢复应照常蓄能：状态 " + be.status() + "，进度 " + be.progress());
            stepOff(helper, be);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE, timeoutTicks = 60)
    public static void teleporterBlockedNeedsStepOff(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, Blocks.STONE);
        helper.setBlock(FLOOR.above(), Blocks.STONE);
        be.setTestOverrides(null, null, 5, null, false);
        aim(be, here(helper, FLOOR), 2000);
        ServerPlayer player = standOn(helper, be);
        helper.runAtTickTime(12, () -> {
            helper.assertTrue(be.status() == Status.BLOCKED && be.getMRUStorage().getMRU() == 2000 && stillOnTop(player, be),
                    "被挡应不传不扣：状态 " + be.status() + "，MRU " + be.getMRUStorage().getMRU());
            helper.assertTrue(be.mustStepOff(player.getUUID()), "失败后要先走下来");
            helper.setBlock(FLOOR.above(), Blocks.AIR);
        });
        helper.runAtTickTime(20, () -> {
            helper.assertTrue(be.progress() == 0 && stillOnTop(player, be) && be.status() == Status.BLOCKED,
                    "没走下来就不重新蓄能（界面还显示上次的原因）：进度 " + be.progress() + "，状态 " + be.status());
            stepOff(helper, be);
        });
        helper.runAtTickTime(22, () -> {
            helper.assertTrue(!be.mustStepOff(player.getUUID()), "走下来以后标记清掉");
            standOn(helper, be, player);
        });
        helper.runAtTickTime(40, () -> {
            helper.assertTrue(!stillOnTop(player, be) && be.getMRUStorage().getMRU() == 2000 - SAME_DIM_COST,
                    "重新站上去应照常传：位置 " + player.position() + "，MRU " + be.getMRUStorage().getMRU());
            stepOff(helper, be);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterDeniedLanding(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, Blocks.STONE);
        be.setTestOverrides(null, null, 5, null, false);
        aim(be, here(helper, FLOOR), 2000);
        ProtectionFrameworkTests.Claims claims = ProtectionFrameworkTests.Claims.open(helper).deny(FLOOR.above());
        ServerPlayer player = standOn(helper, be);
        helper.runAtTickTime(12, () -> {
            claims.close();
            helper.assertTrue(be.status() == Status.DENIED && be.getMRUStorage().getMRU() == 2000 && stillOnTop(player, be),
                    "落点没权限应不传不扣：状态 " + be.status() + "，MRU " + be.getMRUStorage().getMRU());
            helper.assertTrue(be.mustStepOff(player.getUUID()), "失败后要先走下来");
            helper.assertTrue(claims.breaks(FLOOR.above()) >= 1, "落脚格应以玩家身份探测过");
            stepOff(helper, be);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterNeedsAccessToItself(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, Blocks.STONE);
        be.setTestOverrides(null, null, 5, null, false);
        aim(be, here(helper, FLOOR), 2000);
        ProtectionFrameworkTests.Claims claims = ProtectionFrameworkTests.Claims.open(helper).deny(TELEPORTER);
        ServerPlayer player = standOn(helper, be);
        helper.runAtTickTime(12, () -> {
            claims.close();
            helper.assertTrue(be.status() == Status.NO_ACCESS && be.progress() == 0, "不能动传送器那格应不蓄能：状态 " + be.status() + "，进度 " + be.progress());
            helper.assertTrue(be.getMRUStorage().getMRU() == 2000 && stillOnTop(player, be), "不扣不传");
            stepOff(helper, be);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterOnlyRealPlayersOnFoot(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, Blocks.STONE);
        be.setTestOverrides(null, null, 3, null, false);
        aim(be, here(helper, FLOOR), 5000);
        standOn(helper, be, ProtectionFrameworkTests.fakePlayer(helper));
        ServerPlayer spectator = ProtectionFrameworkTests.realPlayer(helper);
        ServerPlayer rider = ProtectionFrameworkTests.realPlayer(helper);
        helper.runAtTickTime(6, () -> {
            helper.assertTrue(be.progress() == 0 && be.status() == Status.READY, "假玩家不算：进度 " + be.progress() + "，状态 " + be.status());
            spectator.setGameMode(GameType.SPECTATOR);
            standOn(helper, be, spectator);
        });
        helper.runAtTickTime(12, () -> {
            helper.assertTrue(be.progress() == 0 && be.status() == Status.READY, "旁观者不算：进度 " + be.progress() + "，状态 " + be.status());
            standOn(helper, be, rider);
            Boat boat = new Boat(EntityType.BOAT, helper.getLevel());
            boat.moveTo(rider.getX(), rider.getY(), rider.getZ());
            helper.assertTrue(rider.startRiding(boat, true), "测试前提：骑上船");
            rider.moveTo(be.getBlockPos().getX() + 0.5D, be.getBlockPos().getY() + 1D, be.getBlockPos().getZ() + 0.5D);
        });
        helper.runAtTickTime(18, () -> {
            helper.assertTrue(be.progress() == 0 && be.status() == Status.RIDING, "骑着东西不蓄能：进度 " + be.progress() + "，状态 " + be.status());
            helper.assertTrue(be.getMRUStorage().getMRU() == 5000, "都不扣 MRU");
            rider.stopRiding();
            stepOff(helper, be);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterGemStates(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, Blocks.STONE);
        ServerLevel level = helper.getLevel();
        ItemStack renamed = new ItemStack(ECItems.BOUND_GEM.get());
        VanillaStackData.setCustomName(renamed, Component.literal("改过名"));
        List<ItemStack> unusable = List.of(ItemStack.EMPTY, new ItemStack(ECItems.BOUND_GEM.get()), renamed);
        for (ItemStack stack : unusable) {
            be.getInventory().setStackInSlot(MagicalTeleporterBlockEntity.SLOT_DESTINATION, stack.copy());
            MRUBlockEntity.tickServer(level, be.getBlockPos(), be.getBlockState(), be);
            helper.assertTrue(be.status() == Status.NO_DESTINATION && be.checkTarget(null) == Status.NO_DESTINATION && be.cost() == 0,
                    stack + " 应为 NO_DESTINATION，实际 " + be.status());
        }
        aim(be, here(helper, FLOOR), 5000);
        MRUBlockEntity.tickServer(level, be.getBlockPos(), be.getBlockState(), be);
        helper.assertTrue(be.status() == Status.READY && be.checkTarget(null) == Status.READY, "绑好了、没人站：READY，实际 " + be.status());
        helper.setBlock(TELEPORTER.offset(-2, 0, 0), Blocks.AIR);
        be.structure().checkNow(level, be.getBlockPos(), Direction.NORTH);
        helper.assertTrue(be.checkTarget(null) == Status.INCOMPLETE, "拆一块护板：INCOMPLETE，实际 " + be.checkTarget(null));
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterStatusBeforeFirstTick(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, Blocks.STONE);
        aim(be, here(helper, FLOOR), 5000);
        helper.assertTrue(be.status() == Status.READY, "绑好了、MRU 够、还没走刻：READY，实际 " + be.status());
        be.getMRUStorage().setMRU(0);
        helper.assertTrue(be.status() == Status.NO_MRU, "MRU 不够、还没走刻：NO_MRU，实际 " + be.status());
        MRUBlockEntity.tickServer(helper.getLevel(), be.getBlockPos(), be.getBlockState(), be);
        helper.assertTrue(be.status() == Status.NO_MRU, "走过一刻以后照旧 NO_MRU，实际 " + be.status());
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterSameDimensionCancelled(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, Blocks.STONE);
        be.setTestOverrides(null, null, 5, null, false);
        aim(be, here(helper, FLOOR), 2000);
        ServerPlayer player = standOn(helper, be);
        UUID id = player.getUUID();
        AtomicInteger seen = new AtomicInteger();
        Runnable unlisten = listen(EntityTeleportEvent.class, event -> {
            if (event.getEntity().getUUID().equals(id)) {
                seen.incrementAndGet();
                event.setCanceled(true);
            }
        });
        helper.runAtTickTime(12, () -> {
            unlisten.run();
            helper.assertTrue(seen.get() == 1, "应发一次 EntityTeleportEvent，实际 " + seen.get());
            helper.assertTrue(be.status() == Status.CANCELLED && be.getMRUStorage().getMRU() == 2000 && stillOnTop(player, be),
                    "被取消应不传不扣：状态 " + be.status() + "，MRU " + be.getMRUStorage().getMRU());
            helper.assertTrue(be.mustStepOff(id), "被取消后要先走下来");
            stepOff(helper, be);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterLandingOnTeleporterNeedsStepOff(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, ECVoidMachines.MAGICAL_TELEPORTER.get());
        MagicalTeleporterBlockEntity other = (MagicalTeleporterBlockEntity) helper.getBlockEntity(FLOOR);
        other.getInventory().setStackInSlot(MagicalTeleporterBlockEntity.SLOT_DESTINATION, gem(here(helper, TELEPORTER)));
        other.getMRUStorage().setMRU(5000);
        be.setTestOverrides(null, null, 5, null, false);
        aim(be, here(helper, FLOOR), 2000);
        ServerPlayer player = standOn(helper, be);
        // 落地以后另一台的实体查询要能看到他（测试玩家不在实体表里）；落地之前他不在那台正上方，登记了也不算站上去
        MagicalTeleporterBlockEntity.setTestOccupant(helper.getLevel(), other.getBlockPos(), player);
        helper.runAtTickTime(12, () -> {
            helper.assertTrue(stillOnTop(player, other), "应落在另一台传送器顶上：" + player.position());
            helper.assertTrue(other.mustStepOff(player.getUUID()), "落点那台应要求先走下来");
            stepOff(helper, be);
        });
        helper.runAtTickTime(18, () -> {
            helper.assertTrue(other.progress() == 0 && other.status() == Status.STEP_OFF, "站着不动不蓄能：进度 " + other.progress() + "，状态 " + other.status());
            MagicalTeleporterBlockEntity.setTestOccupant(helper.getLevel(), other.getBlockPos(), null);
            helper.succeed();
        });
    }

    // 在同一段同步代码里推进一刻：另一台这时还没 tick，标记只能是到点时记上的
    @GameTest(template = EMPTY_LARGE)
    public static void teleporterLandingOnCarpetedTeleporter(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, ECVoidMachines.MAGICAL_TELEPORTER.get());
        helper.setBlock(FLOOR.above(), Blocks.WHITE_CARPET);
        MagicalTeleporterBlockEntity other = (MagicalTeleporterBlockEntity) helper.getBlockEntity(FLOOR);
        be.setTestOverrides(null, null, 1, null, false);
        aim(be, here(helper, FLOOR.above()), 5000);
        int cost = be.cost();
        ServerPlayer player = standOn(helper, be);
        UUID id = player.getUUID();
        try {
            tick(helper, be);
            Vec3 landing = helper.absoluteVec(new Vec3(FLOOR.getX() + 0.5D, FLOOR.getY() + 1D + 1D / 16D, FLOOR.getZ() + 0.5D));
            helper.assertTrue(player.position().distanceToSqr(landing) < 1.0E-6D, "应落在另一台顶上的地毯上 " + landing + "，实际 " + player.position());
            helper.assertTrue(other.mustStepOff(id), "脚下是另一台传送器（隔着地毯）：那台应要求先走下来");
            helper.assertTrue(be.getMRUStorage().getMRU() == 5000 - cost, "扣了一趟的费用：剩 " + be.getMRUStorage().getMRU());

            stepOff(helper, be);
            tick(helper, be);
            standOn(helper, be, player);
            tick(helper, be);
            helper.assertTrue(be.getMRUStorage().getMRU() == 5000 - 2 * cost && player.position().distanceToSqr(landing) < 1.0E-6D,
                    "走回送他走的那一台应照常传：剩 " + be.getMRUStorage().getMRU() + "，位置 " + player.position() + "，状态 " + be.status());
        } finally {
            stepOff(helper, be);
            MagicalTeleporterBlockEntity.forgetArrival(id);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE)
    public static void teleporterDropOntoTeleporterNeedsStepOff(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        helper.setBlock(FLOOR, ECVoidMachines.MAGICAL_TELEPORTER.get());
        helper.setBlock(FLOOR.above(), Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true));
        MagicalTeleporterBlockEntity other = (MagicalTeleporterBlockEntity) helper.getBlockEntity(FLOOR);
        other.getInventory().setStackInSlot(MagicalTeleporterBlockEntity.SLOT_DESTINATION, gem(here(helper, TELEPORTER)));
        other.getMRUStorage().setMRU(5000);
        be.setTestOverrides(null, null, 1, null, false);
        aim(be, here(helper, FLOOR.above()), 5000);
        ServerPlayer player = standOn(helper, be);
        UUID id = player.getUUID();
        try {
            tick(helper, be);
            Vec3 onTrapdoor = helper.absoluteVec(new Vec3(FLOOR.getX() + 0.5D, FLOOR.getY() + 2D, FLOOR.getZ() + 0.5D));
            helper.assertTrue(player.position().distanceToSqr(onTrapdoor) < 1.0E-6D, "应落在活板门顶上 " + onTrapdoor + "，实际 " + player.position());
            helper.assertTrue(!other.mustStepOff(id), "测试前提：落点下面是活板门，到点时认不出那一台");
            // 测试玩家不在世界里、不会自己掉下去：直接挪到那一台顶上（等于掉下来了）
            standOn(helper, other, player);
            tick(helper, other);
            helper.assertTrue(other.mustStepOff(id) && other.status() == Status.STEP_OFF && other.progress() == 0,
                    "刚被送来就踩上那一台：应先走下来，状态 " + other.status() + "，进度 " + other.progress());
        } finally {
            stepOff(helper, be);
            stepOff(helper, other);
            MagicalTeleporterBlockEntity.forgetArrival(id);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void teleporterAutomationRules(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ECVoidMachines.MAGICAL_TELEPORTER.get());
        MagicalTeleporterBlockEntity be = (MagicalTeleporterBlockEntity) helper.getBlockEntity(pos);
        IItemHandler handler = ECCapabilities.items(be).orElseThrow(IllegalStateException::new);
        for (int slot = 0; slot < 2; slot++) {
            helper.assertTrue(handler.insertItem(slot, new ItemStack(Items.DIAMOND), false).getCount() == 1, slot + " 号格不应收钻石");
            helper.assertTrue(handler.insertItem(slot, new ItemStack(ECItems.BOUND_GEM.get()), false).isEmpty(), slot + " 号格应收绑定宝石");
        }
        helper.assertTrue(handler.extractItem(MagicalTeleporterBlockEntity.SLOT_SOURCE, 1, false).isEmpty(), "0 号格不能被抽");
        helper.assertTrue(!handler.extractItem(MagicalTeleporterBlockEntity.SLOT_DESTINATION, 1, false).isEmpty(), "1 号格能被抽");
        helper.assertTrue(!be.getUpdateTag(helper.getLevel().registryAccess()).contains("inventory"), "更新包不带物品栏（1 号格宝石记着目的地坐标）");
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE, batch = DIM_BATCH)
    public static void teleporterCrossDimension(GameTestHelper helper) {
        ServerLevel hoanna = realHoanna(helper);
        BlockPos floor = hoannaFloor(helper);
        prepareHoannaFloor(hoanna, floor);
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        be.setTestOverrides(1000, null, 5, null, false);
        aim(be, GlobalPos.of(ECHoanna.LEVEL, floor), 999);
        ServerPlayer player = standOn(helper, be);
        List<ServerLevel> dests = new ArrayList<>();
        List<DimensionTransition> infos = new ArrayList<>();
        ECTeleport.setTestDimensionChange(player.getUUID(), (moved, dest, info) -> {
            dests.add(dest);
            infos.add(info);
            return true;
        });
        helper.runAtTickTime(8, () -> {
            helper.assertTrue(be.cost() == 1000 && be.status() == Status.NO_MRU && dests.isEmpty(), "跨维度要存满：差 1 不蓄能，状态 " + be.status());
            be.getMRUStorage().setMRU(1000);
        });
        helper.runAtTickTime(20, () -> {
            ECTeleport.setTestDimensionChange(player.getUUID(), null);
            stepOff(helper, be);
            hoanna.setBlock(floor, Blocks.AIR.defaultBlockState(), 3);
            helper.assertTrue(dests.size() == 1 && dests.get(0) == hoanna, "应换到真海纳尔世界一次，实际 " + dests.size() + " 次");
            Vec3 expected = new Vec3(floor.getX() + 0.5D, floor.getY() + 1D, floor.getZ() + 0.5D);
            helper.assertTrue(infos.get(0).pos().distanceToSqr(expected) < 1.0E-9D, "落点应是 " + expected + "，实际 " + infos.get(0).pos());
            helper.assertTrue(be.getMRUStorage().getMRU() == 0, "扣掉整个容量，剩 " + be.getMRUStorage().getMRU());
            helper.assertTrue(be.status() == Status.STEP_OFF && be.mustStepOff(player.getUUID()), "人还在上面：要先走下来，状态 " + be.status());
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE, batch = DIM_BATCH)
    public static void teleporterDimensionDisabled(GameTestHelper helper) {
        ServerLevel hoanna = realHoanna(helper);
        BlockPos floor = hoannaFloor(helper);
        prepareHoannaFloor(hoanna, floor);
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        be.setTestOverrides(1000, null, 3, false, false);
        aim(be, GlobalPos.of(ECHoanna.LEVEL, floor), 1000);
        ServerPlayer player = standOn(helper, be);
        AtomicInteger calls = new AtomicInteger();
        ECTeleport.setTestDimensionChange(player.getUUID(), (moved, dest, info) -> {
            calls.incrementAndGet();
            return true;
        });
        helper.runAtTickTime(10, () -> {
            ECTeleport.setTestDimensionChange(player.getUUID(), null);
            stepOff(helper, be);
            hoanna.setBlock(floor, Blocks.AIR.defaultBlockState(), 3);
            helper.assertTrue(be.status() == Status.DIMENSION_DISABLED && be.progress() == 0, "应拒绝：状态 " + be.status());
            helper.assertTrue(calls.get() == 0 && be.getMRUStorage().getMRU() == 1000, "不换维度、不扣");
            helper.succeed();
        });
    }

    // 开关和「把主世界当海纳尔」都是全局覆盖，只在这一段同步代码里设、测、置回
    @GameTest(template = EMPTY_LARGE, batch = DIM_BATCH)
    public static void teleporterRespectsHoannaSwitch(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        aim(be, GlobalPos.of(ECHoanna.LEVEL, hoannaFloor(helper)), 0);
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        PlayerDataEvents.get(player).setMatrixRank(MatrixRank.MAX);
        try {
            ECHoannaPortal.Config.setEnabledForTest(true);
            helper.assertTrue(be.checkTarget(player) == Status.READY, "门开着：READY，实际 " + be.checkTarget(player));
            ECHoannaPortal.Config.setEnabledForTest(false);
            helper.assertTrue(be.checkTarget(player) == Status.HOANNA_CLOSED, "门关着：HOANNA_CLOSED，实际 " + be.checkTarget(player));
            ECHoanna.setTestHoannaOverride(helper.getLevel());
            try {
                helper.assertTrue(be.checkTarget(player) == Status.READY, "出发点算海纳尔时照常，实际 " + be.checkTarget(player));
            } finally {
                ECHoanna.clearTestOverride();
            }
        } finally {
            ECHoannaPortal.Config.setEnabledForTest(null);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void teleporterRankGate(GameTestHelper helper) {
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        aim(be, GlobalPos.of(ECHoanna.LEVEL, hoannaFloor(helper)), 0);
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        PlayerDataEvents.get(player).setMatrixRank(4);
        try {
            ECHoannaPortal.Config.setEnabledForTest(true);
            MatrixRank.setTestOverrides(null, 5, null, null);
            helper.assertTrue(be.checkTarget(player) == Status.RANK_TOO_LOW, "四阶：RANK_TOO_LOW，实际 " + be.checkTarget(player));
            ECHoanna.setTestHoannaOverride(helper.getLevel());
            try {
                helper.assertTrue(be.checkTarget(player) == Status.READY, "出发点已经在海纳尔时不判，实际 " + be.checkTarget(player));
            } finally {
                ECHoanna.clearTestOverride();
            }
            player.setGameMode(GameType.CREATIVE);
            helper.assertTrue(be.checkTarget(player) == Status.READY, "创造模式不挡，实际 " + be.checkTarget(player));
            player.setGameMode(GameType.SURVIVAL);
            PlayerDataEvents.get(player).setMatrixRank(5);
            helper.assertTrue(be.checkTarget(player) == Status.READY, "五阶：READY，实际 " + be.checkTarget(player));
        } finally {
            MatrixRank.clearTestOverrides();
            ECHoannaPortal.Config.setEnabledForTest(null);
        }
        helper.succeed();
    }

    // 用真下界：同步加载那一个区块，改过的方块用完放回去
    @GameTest(template = EMPTY, batch = DIM_BATCH)
    public static void teleportNetherRoof(GameTestHelper helper) {
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        helper.assertTrue(nether != null, "GameTest 服里应有下界");
        helper.assertTrue(nether.dimensionType().hasCeiling() && nether.getLogicalHeight() == 128, "测试前提：下界有天花板、逻辑高度 128");
        BlockPos abs = helper.absolutePos(new BlockPos(2, 1, 2));
        BlockPos roof = new BlockPos(abs.getX(), nether.getMinBuildHeight() + nether.getLogicalHeight() - 1, abs.getZ());
        BlockPos low = new BlockPos(abs.getX(), 100, abs.getZ());
        nether.getChunk(roof.getX() >> 4, roof.getZ() >> 4);
        Map<BlockPos, BlockState> saved = new LinkedHashMap<>();
        for (BlockPos pos : List.of(roof, roof.above(), roof.above(2), low, low.above(), low.above(2))) {
            saved.put(pos, nether.getBlockState(pos));
        }
        try {
            nether.setBlock(roof, Blocks.BEDROCK.defaultBlockState(), 18);
            nether.setBlock(roof.above(), Blocks.AIR.defaultBlockState(), 18);
            nether.setBlock(roof.above(2), Blocks.AIR.defaultBlockState(), 18);
            nether.setBlock(low, Blocks.STONE.defaultBlockState(), 18);
            nether.setBlock(low.above(), Blocks.AIR.defaultBlockState(), 18);
            nether.setBlock(low.above(2), Blocks.AIR.defaultBlockState(), 18);
            ECTeleport.Result onRoof = ECTeleport.check(null, nether, roof, null).result();
            helper.assertTrue(onRoof == ECTeleport.Result.OUT_OF_WORLD, "下界基岩顶应 OUT_OF_WORLD，实际 " + onRoof);
            ECTeleport.Result below = ECTeleport.check(null, nether, low, null).result();
            helper.assertTrue(below == ECTeleport.Result.OK, "逻辑高度以内照常 OK，实际 " + below);
        } finally {
            for (Map.Entry<BlockPos, BlockState> entry : saved.entrySet()) {
                nether.setBlock(entry.getKey(), entry.getValue(), 18);
            }
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE, batch = DIM_BATCH)
    public static void teleporterCrossDimensionCancelled(GameTestHelper helper) {
        ServerLevel hoanna = realHoanna(helper);
        BlockPos floor = hoannaFloor(helper);
        prepareHoannaFloor(hoanna, floor);
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        be.setTestOverrides(1000, null, 3, null, false);
        aim(be, GlobalPos.of(ECHoanna.LEVEL, floor), 1000);
        ServerPlayer player = standOn(helper, be);
        UUID id = player.getUUID();
        AtomicInteger seen = new AtomicInteger();
        Runnable unlisten = listen(EntityTravelToDimensionEvent.class, event -> {
            if (event.getEntity().getUUID().equals(id)) {
                seen.incrementAndGet();
                event.setCanceled(true);
            }
        });
        helper.runAtTickTime(10, () -> {
            unlisten.run();
            stepOff(helper, be);
            hoanna.setBlock(floor, Blocks.AIR.defaultBlockState(), 3);
            helper.assertTrue(seen.get() == 1, "应发一次 EntityTravelToDimensionEvent，实际 " + seen.get());
            helper.assertTrue(player.level() == helper.getLevel(), "人还在原来的世界");
            helper.assertTrue(be.status() == Status.CANCELLED && be.getMRUStorage().getMRU() == 1000 && be.mustStepOff(id),
                    "被取消应不扣、要先走下来：状态 " + be.status() + "，MRU " + be.getMRUStorage().getMRU());
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE, batch = DIM_BATCH, timeoutTicks = 200)
    public static void teleporterUnloadedTimesOut(GameTestHelper helper) {
        ServerLevel hoanna = realHoanna(helper);
        BlockPos far = hoannaFloor(helper).offset(2_000_000, 0, 0);
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        be.setTestOverrides(1000, null, 1, null, true);
        aim(be, GlobalPos.of(ECHoanna.LEVEL, far), 1000);
        ServerPlayer player = standOn(helper, be);
        AtomicInteger calls = new AtomicInteger();
        ECTeleport.setTestDimensionChange(player.getUUID(), (moved, dest, info) -> {
            calls.incrementAndGet();
            return true;
        });
        helper.runAtTickTime(50, () -> helper.assertTrue(be.status() == Status.WAITING, "到点后等目的地：状态 " + be.status()));
        helper.succeedWhen(() -> {
            helper.assertTrue(be.status() == Status.TIMED_OUT, "应等到超时，状态 " + be.status());
            ECTeleport.setTestDimensionChange(player.getUUID(), null);
            stepOff(helper, be);
            helper.assertTrue(calls.get() == 0 && be.getMRUStorage().getMRU() == 1000, "超时不换维度、不扣");
            helper.assertTrue(hoanna.getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, "不应同步加载目的地区块");
            helper.assertTrue(helper.getTick() > MagicalTeleporterBlockEntity.MAX_WAIT, "至少等了 " + MagicalTeleporterBlockEntity.MAX_WAIT + " 刻");
        });
    }

    @GameTest(template = EMPTY_LARGE, batch = DIM_BATCH, timeoutTicks = 700)
    public static void teleporterPreloadsDestination(GameTestHelper helper) {
        ServerLevel hoanna = realHoanna(helper);
        paceRealTime(helper);
        BlockPos target = hoannaFloor(helper).offset(0, 0, 3000);
        helper.assertTrue(hoanna.getChunkSource().getChunkNow(target.getX() >> 4, target.getZ() >> 4) == null, "测试前提：目的地区块没加载");
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        be.setTestOverrides(1000, null, 200, null, false);
        aim(be, GlobalPos.of(ECHoanna.LEVEL, target), 1000);
        ServerPlayer player = standOn(helper, be);
        AtomicInteger calls = new AtomicInteger();
        ECTeleport.setTestDimensionChange(player.getUUID(), (moved, dest, info) -> {
            calls.incrementAndGet();
            return true;
        });
        AtomicLong concluded = new AtomicLong(-1L);
        helper.onEachTick(() -> {
            if (concluded.get() < 0L && be.status() == Status.NO_FLOOR) {
                concluded.set(helper.getTick());
                ECTeleport.setTestDimensionChange(player.getUUID(), null);
                stepOff(helper, be);
                helper.assertTrue(hoanna.getChunkSource().getChunkNow(target.getX() >> 4, target.getZ() >> 4) != null, "临时票应把目的地区块加载出来");
                helper.assertTrue(calls.get() == 0 && be.getMRUStorage().getMRU() == 1000, "落点不合格：不换维度、不扣");
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(concluded.get() >= 0L, "到点应有结论 NO_FLOOR，状态 " + be.status());
            helper.assertTrue(helper.getTick() >= concluded.get() + 350, "结论之后再等 350 刻");
            helper.assertTrue(hoanna.getChunkSource().getChunkNow(target.getX() >> 4, target.getZ() >> 4) == null,
                    "不再蓄能以后票应过期、目的地区块卸载（票不该一直挂着）");
        });
    }

    // 只在没加载时加票的话，第 300 刻左右票过期、区块卸载，下一刻再加票，来回存盘读盘
    @GameTest(template = EMPTY_LARGE, batch = DIM_BATCH, timeoutTicks = 600)
    public static void teleporterRenewsTicket(GameTestHelper helper) {
        ServerLevel hoanna = realHoanna(helper);
        paceRealTime(helper);
        BlockPos target = hoannaFloor(helper).offset(0, 0, -5000);
        int cx = target.getX() >> 4;
        int cz = target.getZ() >> 4;
        helper.assertTrue(hoanna.getChunkSource().getChunkNow(cx, cz) == null, "测试前提：目的地区块没加载");
        MagicalTeleporterBlockEntity be = buildTeleporter(helper);
        be.setTestOverrides(1000, null, 450, null, false);
        aim(be, GlobalPos.of(ECHoanna.LEVEL, target), 1000);
        ServerPlayer player = standOn(helper, be);
        AtomicInteger calls = new AtomicInteger();
        ECTeleport.setTestDimensionChange(player.getUUID(), (moved, dest, info) -> {
            calls.incrementAndGet();
            return true;
        });
        helper.onEachTick(() -> {
            long tick = helper.getTick();
            if (tick >= 250 && tick <= 430) {
                helper.assertTrue(be.status() == Status.CHARGING, "第 " + tick + " 刻应还在蓄能，状态 " + be.status());
                helper.assertTrue(hoanna.getChunkSource().getChunkNow(cx, cz) != null, "第 " + tick + " 刻目的地区块卸载了：蓄能期间票应一直续着");
            }
        });
        helper.runAtTickTime(440, () -> {
            ECTeleport.setTestDimensionChange(player.getUUID(), null);
            stepOff(helper, be);
            helper.assertTrue(calls.get() == 0, "还没到点，不该换维度");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void furnaceStructure(GameTestHelper helper) {
        MagicalFurnaceBlockEntity be = buildFurnace(helper);
        helper.assertTrue(be.structure().formed(), "摆全了应成形，不符：" + be.mismatchOffset());
        helper.assertTrue(ECVoidMachines.FURNACE_STRUCTURE.rules().size() == 34, "结构应是 29 虚空石 + 4 热力产能器 + 机器本身，实际 "
                + ECVoidMachines.FURNACE_STRUCTURE.rules().size());
        BlockPos generator = new BlockPos(-2, 1, 2);
        helper.setBlock(FURNACE.offset(generator), Blocks.STONE);
        be.structure().checkNow(helper.getLevel(), be.getBlockPos(), Direction.NORTH);
        helper.assertTrue(!be.structure().formed() && generator.equals(be.mismatchOffset()), "少一台产能器应不成形、报 (-2, 1, 2)，实际 " + be.mismatchOffset());
        helper.succeed();
    }

    @GameTest(template = EMPTY_LARGE)
    public static void furnaceSmelts(GameTestHelper helper) {
        MagicalFurnaceBlockEntity be = buildFurnace(helper);
        be.setTestChances(0D, 0D);
        be.getMRUStorage().setMRU(10_000);
        ItemEntity input = dropOnFurnace(helper, new ItemStack(Items.RAW_IRON, 3));
        helper.runAtTickTime(30, () -> helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.IRON_INGOT) == 1
                && input.getItem().getCount() == 2, "30 刻时应熔完 1 个：铁锭 " + countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.IRON_INGOT)
                + "，剩 " + input.getItem().getCount()));
        helper.runAtTickTime(70, () -> {
            helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.IRON_INGOT) == 3, "应有 3 个铁锭在 (+2,+2,+2)");
            helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.SLAG, ECMaterials.MAGICAL_SLAG.get()) == 3, "应有 3 个炉渣在 (+2,+2,−2)");
            helper.assertTrue(countAll(helper, MagicalFurnaceBlockEntity.BONUS_PRODUCT) == 0 && countAll(helper, MagicalFurnaceBlockEntity.BONUS_SLAG) == 0,
                    "几率为 0：另外两个角什么都没有");
            helper.assertTrue(!input.isAlive(), "输入用完应移除");
            helper.assertTrue(be.getMRUStorage().getMRU() == 10_000 - 1500, "MRU 应少 1500，剩 " + be.getMRUStorage().getMRU());
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class,
                    new AABB(helper.absolutePos(FURNACE)).inflate(4D)).isEmpty(), "不给经验");
            helper.assertTrue(be.status() == MagicalFurnaceBlockEntity.Status.IDLE && be.progress() == 0, "熔完空闲，状态 " + be.status());
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void furnaceBonusCorners(GameTestHelper helper) {
        MagicalFurnaceBlockEntity be = buildFurnace(helper);
        be.setTestChances(1D, 1D);
        be.getMRUStorage().setMRU(10_000);
        dropOnFurnace(helper, new ItemStack(Items.RAW_GOLD));
        helper.runAtTickTime(30, () -> {
            helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.GOLD_INGOT) == 1, "(+2,+2,+2) 一个金锭");
            helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.BONUS_PRODUCT, Items.GOLD_INGOT) == 1, "(−2,+2,−2) 多出的一个金锭");
            helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.SLAG, ECMaterials.MAGICAL_SLAG.get()) == 1, "(+2,+2,−2) 一个炉渣");
            helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.BONUS_SLAG, ECMaterials.MAGICAL_SLAG.get()) == 1, "(−2,+2,+2) 多出的一个炉渣");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void furnaceSkipsForeignItems(GameTestHelper helper) {
        MagicalFurnaceBlockEntity be = buildFurnace(helper);
        be.setTestChances(0D, 0D);
        be.getMRUStorage().setMRU(10_000);
        ItemEntity stick = dropOnFurnace(helper, new ItemStack(Items.STICK));
        ItemEntity foreign = dropOnFurnace(helper, new ItemStack(Items.RAW_IRON));
        foreign.setTarget(UUID.randomUUID());
        ItemEntity display = dropOnFurnace(helper, new ItemStack(Items.RAW_COPPER));
        display.setNeverPickUp();
        helper.runAtTickTime(40, () -> {
            helper.assertTrue(stick.isAlive() && foreign.isAlive() && display.isAlive()
                    && foreign.getItem().getCount() == 1 && display.getItem().getCount() == 1, "三件都不该被碰");
            helper.assertTrue(be.status() == MagicalFurnaceBlockEntity.Status.IDLE && be.getMRUStorage().getMRU() == 10_000,
                    "空闲、不扣 MRU：状态 " + be.status() + "，MRU " + be.getMRUStorage().getMRU());
            helper.assertTrue(countAll(helper, MagicalFurnaceBlockEntity.SLAG) == 0, "没有炉渣");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void furnaceFreezesAndResets(GameTestHelper helper) {
        MagicalFurnaceBlockEntity be = buildFurnace(helper);
        be.setTestChances(0D, 0D);
        be.getMRUStorage().setMRU(250);
        ItemEntity iron = dropOnFurnace(helper, new ItemStack(Items.RAW_IRON));
        helper.runAtTickTime(20, () -> {
            helper.assertTrue(be.progress() == 10 && be.status() == MagicalFurnaceBlockEntity.Status.NO_MRU,
                    "250 MRU 只够 10 刻，应冻结在 10：进度 " + be.progress() + "，状态 " + be.status());
            be.getMRUStorage().setMRU(1000);
        });
        helper.runAtTickTime(40, () -> {
            helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.IRON_INGOT) == 1 && !iron.isAlive(), "补上后接着熔完");
            helper.assertTrue(be.getMRUStorage().getMRU() == 750, "后一半只花 250，剩 " + be.getMRUStorage().getMRU());
            dropOnFurnace(helper, new ItemStack(Items.RAW_COPPER));
        });
        helper.runAtTickTime(48, () -> {
            helper.assertTrue(be.progress() > 3, "铜开始熔，进度 " + be.progress());
            for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(be.getBlockPos().above()).expandTowards(0D, 1D, 0D))) {
                if (entity.getItem().is(Items.RAW_COPPER)) {
                    entity.discard();
                }
            }
            dropOnFurnace(helper, new ItemStack(Items.RAW_GOLD));
        });
        helper.runAtTickTime(50, () -> {
            helper.assertTrue(be.progress() <= 2, "换成金：进度应从 0 重新算，实际 " + be.progress());
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void furnaceOutputFullPauses(GameTestHelper helper) {
        MagicalFurnaceBlockEntity be = buildFurnace(helper);
        be.setTestChances(0D, 0D);
        be.getMRUStorage().setMRU(10_000);
        Item[] fillers = {Items.DIRT, Items.COBBLESTONE, Items.SAND, Items.GRAVEL, Items.OAK_LOG, Items.APPLE, Items.FEATHER, Items.STRING};
        Vec3 corner = new Vec3(FURNACE.getX() + 2.5D, FURNACE.getY() + 2.15D, FURNACE.getZ() + 2.5D);
        for (Item filler : fillers) {
            drop(helper, corner, new ItemStack(filler));
        }
        ItemEntity input = dropOnFurnace(helper, new ItemStack(Items.RAW_IRON));
        helper.runAtTickTime(40, () -> {
            helper.assertTrue(be.status() == MagicalFurnaceBlockEntity.Status.OUTPUT_FULL && be.progress() == be.ticksRequired(),
                    "应暂停在满格：状态 " + be.status() + "，进度 " + be.progress());
            helper.assertTrue(input.isAlive() && input.getItem().getCount() == 1, "输入不减");
            helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.IRON_INGOT) == 0
                    && countAll(helper, MagicalFurnaceBlockEntity.SLAG) == 0, "不再生成产物和炉渣");
            helper.assertTrue(be.getMRUStorage().getMRU() == 10_000 - 500, "只花了熔一件的 500，剩 " + be.getMRUStorage().getMRU());
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void furnaceRedstoneStops(GameTestHelper helper) {
        MagicalFurnaceBlockEntity be = buildFurnace(helper);
        be.getMRUStorage().setMRU(10_000);
        helper.setBlock(FURNACE.east(), Blocks.REDSTONE_BLOCK);
        ItemEntity input = dropOnFurnace(helper, new ItemStack(Items.RAW_IRON));
        helper.runAtTickTime(30, () -> {
            helper.assertTrue(be.status() == MagicalFurnaceBlockEntity.Status.POWERED && be.progress() == 0, "有红石应停机：状态 " + be.status());
            helper.assertTrue(input.isAlive() && be.getMRUStorage().getMRU() == 10_000, "不熔不扣");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void furnaceUsesRecipeCount(GameTestHelper helper) {
        MagicalFurnaceBlockEntity be = buildFurnace(helper);
        be.setTestChances(0D, 0D);
        be.getMRUStorage().setMRU(10_000);
        be.setTestRecipe(new SmeltingRecipe("", CookingBookCategory.MISC,
                Ingredient.of(Items.STICK), new ItemStack(Items.DIAMOND, 2), 0F, 200));
        dropOnFurnace(helper, new ItemStack(Items.STICK));
        helper.runAtTickTime(30, () -> {
            be.setTestRecipe(null);
            helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.DIAMOND) == 2, "应出 2 个，实际 "
                    + countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.DIAMOND));
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void furnaceNoBonusTag(GameTestHelper helper) {
        helper.assertTrue(new ItemStack(Items.WET_SPONGE).is(ECVoidMachines.NO_BONUS) && new ItemStack(Items.REDSTONE).is(ECVoidMachines.NO_BONUS),
                "标签默认应有湿海绵和 #c:dusts（红石粉）");
        helper.assertTrue(!new ItemStack(Items.RAW_IRON).is(ECVoidMachines.NO_BONUS), "粗铁不在标签里");
        MagicalFurnaceBlockEntity be = buildFurnace(helper);
        be.setTestChances(1D, 1D);
        be.getMRUStorage().setMRU(10_000);
        be.setTestRecipe(new SmeltingRecipe("", CookingBookCategory.MISC,
                Ingredient.of(Items.REDSTONE), new ItemStack(Items.GLOWSTONE_DUST), 0F, 200));
        dropOnFurnace(helper, new ItemStack(Items.WET_SPONGE));
        dropOnFurnace(helper, new ItemStack(Items.REDSTONE));
        helper.runAtTickTime(55, () -> {
            be.setTestRecipe(null);
            helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.SPONGE) == 1
                    && countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.GLOWSTONE_DUST) == 1, "两件各出一份");
            helper.assertTrue(countAll(helper, MagicalFurnaceBlockEntity.BONUS_PRODUCT) == 0, "排除标签里的不多出产物");
            helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.SLAG, ECMaterials.MAGICAL_SLAG.get()) == 2
                    && countAt(helper, MagicalFurnaceBlockEntity.BONUS_SLAG, ECMaterials.MAGICAL_SLAG.get()) == 2, "炉渣几率不受影响：每件两个");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void furnaceInputRange(GameTestHelper helper) {
        MagicalFurnaceBlockEntity be = buildFurnace(helper);
        be.setTestChances(0D, 0D);
        be.getMRUStorage().setMRU(10_000);
        ItemEntity hovering = drop(helper, new Vec3(FURNACE.getX() + 0.5D, FURNACE.getY() + 2.5D, FURNACE.getZ() + 0.5D), new ItemStack(Items.RAW_IRON));
        hovering.setNoGravity(true);
        helper.runAtTickTime(40, () -> {
            helper.assertTrue(hovering.isAlive() && hovering.getItem().getCount() == 1, "悬在两格以上的不该被熔");
            helper.assertTrue(be.status() == MagicalFurnaceBlockEntity.Status.IDLE && be.getMRUStorage().getMRU() == 10_000,
                    "空闲、不扣：状态 " + be.status() + "，MRU " + be.getMRUStorage().getMRU());
            hovering.discard();
            helper.succeed();
        });
    }

    /** 1.20.1 的弓新建就带 Damage:0；1.21 新建的物品都没有组件补丁，改用磨损过的 */
    private static ItemStack wornBow() {
        ItemStack bow = new ItemStack(Items.BOW);
        bow.setDamageValue(1);
        return bow;
    }

    @GameTest(template = EMPTY_LARGE, timeoutTicks = 120)
    public static void furnaceRecipeLookupBudget(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MagicalFurnaceBlockEntity be = buildFurnace(helper);
        be.setTestChances(0D, 0D);
        be.getMRUStorage().setMRU(10_000);
        List<Item> plain = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (plain.size() >= 70) {
                break;
            }
            ItemStack stack = new ItemStack(item);
            if (stack.isEmpty() || !StackData.isPlain(stack)
                    || level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(stack), level).isPresent()) {
                continue;
            }
            plain.add(item);
        }
        helper.assertTrue(plain.size() == 70, "测试前提：找得到 70 种没有熔炼配方的普通物品，只有 " + plain.size());
        helper.assertTrue(!StackData.isPlain(wornBow()), "测试前提：磨损过的弓带附加数据");
        for (Item item : plain) {
            dropOnFurnace(helper, new ItemStack(item));
        }
        for (int i = 0; i < 20; i++) {
            dropOnFurnace(helper, wornBow());
        }
        long[] last = {be.recipeLookupsForTest()};
        long[] quiet = {-1L};
        helper.onEachTick(() -> {
            long now = be.recipeLookupsForTest();
            long delta = now - last[0];
            last[0] = now;
            long tick = helper.getTick();
            if (tick >= 1 && tick < 50) {
                helper.assertTrue(delta <= MagicalFurnaceBlockEntity.MAX_LOOKUPS_PER_TICK,
                        "第 " + tick + " 刻真查了 " + delta + " 次配方，应 ≤ " + MagicalFurnaceBlockEntity.MAX_LOOKUPS_PER_TICK);
            }
        });
        helper.runAtTickTime(40, () -> quiet[0] = be.recipeLookupsForTest());
        helper.runAtTickTime(50, () -> {
            helper.assertTrue(be.recipeLookupsForTest() == quiet[0], "都查过一遍以后不该再查：第 40~50 刻又查了 " + (be.recipeLookupsForTest() - quiet[0]) + " 次");
            helper.assertTrue(be.status() == MagicalFurnaceBlockEntity.Status.IDLE, "熔不了的东西不熔：状态 " + be.status());
            dropOnFurnace(helper, new ItemStack(Items.RAW_IRON));
        });
        helper.runAtTickTime(90, () -> {
            helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.IRON_INGOT) == 1, "粗铁应轮得到、熔得出来：铁锭 "
                    + countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.IRON_INGOT));
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = RECIPE_BATCH)
    public static void furnaceRecipeCacheInvalidates(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ECVoidMachines.MAGICAL_FURNACE.get());
        MagicalFurnaceBlockEntity be = (MagicalFurnaceBlockEntity) helper.getBlockEntity(pos);
        RecipeManager real = level.getRecipeManager();
        ItemStack iron = new ItemStack(Items.RAW_IRON);
        helper.assertTrue(be.recipeForTest(level, real, iron) != null, "粗铁有熔炼配方");
        long n = be.recipeLookupsForTest();
        helper.assertTrue(be.recipeForTest(level, real, iron) != null && be.recipeLookupsForTest() == n, "第二次走缓存，不再查表");
        RecipeManager reloaded = new RecipeManager(level.registryAccess());
        helper.assertTrue(be.recipeForTest(level, reloaded, iron) == null && be.recipeLookupsForTest() == n + 1,
                "换了配方表（空表）应作废缓存、重新查：查了 " + (be.recipeLookupsForTest() - n) + " 次");
        helper.assertTrue(be.recipeForTest(level, real, iron) != null && be.recipeLookupsForTest() == n + 2,
                "换回来也要重新查：查了 " + (be.recipeLookupsForTest() - n) + " 次");
        helper.succeed();
    }

    // 铁锭年龄 5985：原版 6000 刻消失，也就是第 30 刻左右；熔炉第 20 刻左右把它并进去
    @GameTest(template = EMPTY_LARGE)
    public static void furnaceMergeExtendsLifespan(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MagicalFurnaceBlockEntity be = buildFurnace(helper);
        be.setTestChances(0D, 0D);
        be.getMRUStorage().setMRU(10_000);
        dropOnFurnace(helper, new ItemStack(Items.RAW_IRON));
        AtomicReference<ItemEntity> pile = new AtomicReference<>();
        helper.runAtTickTime(15, () -> {
            Vec3 at = helper.absoluteVec(new Vec3(FURNACE.getX() + 2.5D, FURNACE.getY() + 2.15D, FURNACE.getZ() + 2.5D));
            ItemEntity old = new ItemEntity(level, at.x, at.y, at.z, new ItemStack(Items.IRON_INGOT), 0D, 0D, 0D);
            CompoundTag tag = old.saveWithoutId(new CompoundTag());
            tag.putShort("Age", (short) 5985);
            old.load(tag);
            helper.assertTrue(old.getAge() == 5985, "测试前提：年龄写进去了");
            level.addFreshEntity(old);
            pile.set(old);
        });
        helper.runAtTickTime(45, () -> {
            ItemEntity old = pile.get();
            helper.assertTrue(old.isAlive() && old.getItem().getCount() == 2, "旧堆应还在、并进了 1 个：存活 " + old.isAlive() + "，数量 " + old.getItem().getCount());
            helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.IRON_INGOT) == 2, "东南角 2 个铁锭");
            helper.succeed();
        });
    }

    // 先看角再掷骰：几率不为 0 时多出那份可能落过去，角堆满就暂停，不然掷中时多出的那份会悄悄没了
    @GameTest(template = EMPTY_LARGE, timeoutTicks = 120)
    public static void furnaceBonusCornerFullPauses(GameTestHelper helper) {
        MagicalFurnaceBlockEntity be = buildFurnace(helper);
        be.setTestChances(0D, 0D);
        be.getMRUStorage().setMRU(10_000);
        Item[] fillers = {Items.DIRT, Items.COBBLESTONE, Items.SAND, Items.GRAVEL, Items.OAK_LOG, Items.APPLE, Items.FEATHER, Items.STRING};
        Vec3 corner = new Vec3(FURNACE.getX() - 1.5D, FURNACE.getY() + 2.15D, FURNACE.getZ() - 1.5D);
        for (Item filler : fillers) {
            drop(helper, corner, new ItemStack(filler));
        }
        ItemEntity iron = dropOnFurnace(helper, new ItemStack(Items.RAW_IRON));
        AtomicReference<ItemEntity> gold = new AtomicReference<>();
        helper.runAtTickTime(30, () -> {
            helper.assertTrue(!iron.isAlive() && countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.IRON_INGOT) == 1,
                    "几率为 0：西北角满了也照常熔，状态 " + be.status());
            be.setTestChances(1.0E-9D, 0D);
            gold.set(dropOnFurnace(helper, new ItemStack(Items.RAW_GOLD)));
        });
        helper.runAtTickTime(70, () -> {
            helper.assertTrue(be.status() == MagicalFurnaceBlockEntity.Status.OUTPUT_FULL && be.progress() == be.ticksRequired(),
                    "多出那份可能落到的角满了应暂停：状态 " + be.status() + "，进度 " + be.progress());
            helper.assertTrue(gold.get().isAlive() && gold.get().getItem().getCount() == 1, "输入不减");
            helper.assertTrue(countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.GOLD_INGOT) == 0, "不出产物");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_LARGE)
    public static void furnaceSmeltsItemsMeantForOwner(GameTestHelper helper) {
        MagicalFurnaceBlockEntity be = buildFurnace(helper);
        be.setTestChances(0D, 0D);
        be.getMRUStorage().setMRU(10_000);
        UUID owner = UUID.randomUUID();
        be.setOwner(owner, "furnace_owner");
        ItemEntity mine = dropOnFurnace(helper, new ItemStack(Items.RAW_IRON));
        mine.setTarget(owner);
        ItemEntity foreign = dropOnFurnace(helper, new ItemStack(Items.RAW_COPPER));
        foreign.setTarget(UUID.randomUUID());
        helper.runAtTickTime(40, () -> {
            helper.assertTrue(!mine.isAlive() && countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.IRON_INGOT) == 1, "指定给主人的应被熔");
            helper.assertTrue(foreign.isAlive() && countAt(helper, MagicalFurnaceBlockEntity.PRODUCT, Items.COPPER_INGOT) == 0, "指定给别人的不碰");
            helper.succeed();
        });
    }

    private static DimensionalTransceiverBlockEntity placeTransceiver(GameTestHelper helper, BlockPos pos, GlobalPos source) {
        helper.setBlock(pos, ECVoidMachines.DIMENSIONAL_TRANSCEIVER.get());
        DimensionalTransceiverBlockEntity be = (DimensionalTransceiverBlockEntity) helper.getBlockEntity(pos);
        be.getInventory().setStackInSlot(0, gem(source));
        return be;
    }

    private static void tick(GameTestHelper helper, MRUBlockEntity be) {
        MRUBlockEntity.tickServer(helper.getLevel(), be.getBlockPos(), be.getBlockState(), be);
    }

    @GameTest(template = EMPTY_LARGE)
    public static void transceiverUnlimitedRange(GameTestHelper helper) {
        BlockPos source = new BlockPos(2, 22, 2);
        helper.setBlock(source, ECBlocks.CREATIVE_MRU_STORAGE.get());
        MRUBlockEntity src = (MRUBlockEntity) helper.getBlockEntity(source);
        src.getMRUStorage().setMRU(src.getMRUStorage().getMaxMRU());
        DimensionalTransceiverBlockEntity be = placeTransceiver(helper, new BlockPos(2, 1, 2), here(helper, source));
        BlockPos furnacePos = new BlockPos(8, 1, 8);
        helper.setBlock(furnacePos, ECVoidMachines.MAGICAL_FURNACE.get());
        MagicalFurnaceBlockEntity furnace = (MagicalFurnaceBlockEntity) helper.getBlockEntity(furnacePos);
        furnace.getInventory().setStackInSlot(0, gem(here(helper, source)));
        tick(helper, be);
        tick(helper, furnace);
        try {
            helper.assertTrue(be.getLinkStatus() == MRULink.Status.WORKING && be.getMRUStorage().getMRU() == be.getMRUStorage().getMaxMRU(),
                    "收发器 21 格外应拉满：" + be.getLinkStatus() + " " + be.getMRUStorage().getMRU());
            helper.assertTrue(be.getMRUStorage().getMaxMRU() == 5000, "容量 5000");
            helper.assertTrue(furnace.getLinkStatus() == MRULink.Status.OUT_OF_RANGE && furnace.getMRUStorage().getMRU() == 0,
                    "普通机器 16 格外拉不到：" + furnace.getLinkStatus());
            helper.assertTrue(!be.getUpdateTag(helper.getLevel().registryAccess()).contains("inventory"), "更新包不带物品栏（宝石记着源头坐标）");
        } finally {
            helper.setBlock(source, Blocks.AIR);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = DIM_BATCH)
    public static void transceiverCrossDimension(GameTestHelper helper) {
        ServerLevel hoanna = realHoanna(helper);
        BlockPos abs = helper.absolutePos(new BlockPos(2, 1, 2));
        BlockPos source = new BlockPos(abs.getX(), HOANNA_Y - 10, abs.getZ());
        hoanna.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(source), 1, source);
        hoanna.setBlock(source, ECBlocks.CREATIVE_MRU_STORAGE.get().defaultBlockState(), 3);
        try {
            MRUBlockEntity src = (MRUBlockEntity) hoanna.getBlockEntity(source);
            helper.assertTrue(src != null, "测试前提：海纳尔那边的创造 MRU 源放下了");
            src.getMRUStorage().setMRU(src.getMRUStorage().getMaxMRU());
            DimensionalTransceiverBlockEntity be = placeTransceiver(helper, new BlockPos(2, 1, 2), GlobalPos.of(ECHoanna.LEVEL, source));
            be.setTestAllowDimensional(true);
            tick(helper, be);
            helper.assertTrue(be.getLinkStatus() == MRULink.Status.WORKING && be.getMRUStorage().getMRU() == 5000,
                    "跨维度应拉满：" + be.getLinkStatus() + " " + be.getMRUStorage().getMRU());
            be.getMRUStorage().setMRU(0);
            be.setTestAllowDimensional(false);
            tick(helper, be);
            helper.assertTrue(be.getLinkStatus() == MRULink.Status.WRONG_DIMENSION && be.getMRUStorage().getMRU() == 0,
                    "关掉跨维度应 WRONG_DIMENSION：" + be.getLinkStatus());
        } finally {
            hoanna.setBlock(source, Blocks.AIR.defaultBlockState(), 3);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = DIM_BATCH)
    public static void transceiverUnloadedSource(GameTestHelper helper) {
        ServerLevel hoanna = realHoanna(helper);
        BlockPos far = helper.absolutePos(new BlockPos(2, 1, 2)).offset(-2_000_000, 0, 0);
        DimensionalTransceiverBlockEntity be = placeTransceiver(helper, new BlockPos(2, 1, 2), GlobalPos.of(ECHoanna.LEVEL, far));
        be.setTestAllowDimensional(true);
        tick(helper, be);
        helper.assertTrue(be.getLinkStatus() == MRULink.Status.UNLOADED && be.getMRUStorage().getMRU() == 0, "应 UNLOADED：" + be.getLinkStatus());
        helper.assertTrue(hoanna.getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, "不应加载源头区块");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void transceiverCreativeOnly(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Item item = ECVoidMachines.DIMENSIONAL_TRANSCEIVER.get().asItem();
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            helper.assertTrue(!holder.value().getResultItem(server.registryAccess()).is(item), "配方 " + holder.id() + " 不应产出收发器");
        }
        String id = BuiltInRegistries.ITEM.getKey(item).toString();
        ResourceLocation own = EssentialCraft5.id("loot_table/blocks/dimensional_transceiver.json");
        Map<ResourceLocation, Resource> tables = server.getResourceManager().listResources("loot_table", file -> file.getPath().endsWith(".json"));
        helper.assertTrue(tables.containsKey(own), "测试前提：收发器有自己的方块掉落表（先跑 runData）");
        for (Map.Entry<ResourceLocation, Resource> entry : tables.entrySet()) {
            if (entry.getKey().equals(own)) {
                continue;
            }
            try (Reader reader = entry.getValue().openAsReader()) {
                StringBuilder text = new StringBuilder();
                char[] buffer = new char[4096];
                for (int n; (n = reader.read(buffer)) > 0; ) {
                    text.append(buffer, 0, n);
                }
                helper.assertTrue(!text.toString().contains(id), "战利品表 " + entry.getKey() + " 不应出收发器");
            } catch (IOException e) {
                helper.fail("读不了 " + entry.getKey() + "：" + e);
            }
        }
        List<Component> tooltip = new ArrayList<>();
        item.appendHoverText(new ItemStack(item), Item.TooltipContext.of(helper.getLevel()), tooltip, TooltipFlag.NORMAL);
        helper.assertTrue(tooltip.stream().anyMatch(line -> line.getContents() instanceof TranslatableContents contents
                && contents.getKey().equals(DimensionalTransceiverBlock.TOOLTIP_KEY)), "提示里应有用途一行，实际 " + tooltip);
        Component lastLine = tooltip.isEmpty() ? null : tooltip.get(tooltip.size() - 1);
        helper.assertTrue(lastLine != null && lastLine.getContents() instanceof TranslatableContents contents
                && contents.getKey().equals(CreativeOnly.TOOLTIP_KEY), "提示最后一行应是「没有合成配方」，实际 " + tooltip);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void voidMachineRecipes(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Item fortified = BuiltInRegistries.ITEM.get(EssentialCraft5.id("magic_fortified_plating"));
        Item magicPlate = BuiltInRegistries.ITEM.getTag(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                EssentialCraft5.id("plates/magic"))).flatMap(set -> set.stream().findFirst()).map(Holder::value).orElse(Items.AIR);
        helper.assertTrue(magicPlate != Items.AIR, "测试前提：#essentialcraft5:plates/magic 有成员");
        for (String name : List.of("magical_teleporter", "magical_furnace")) {
            Recipe<?> recipe = server.getRecipeManager().byKey(EssentialCraft5.id("void_machines/" + name)).map(RecipeHolder::value).orElse(null);
            helper.assertTrue(recipe instanceof ShapedRecipe, name + " 应有有序配方");
            ShapedRecipe shaped = (ShapedRecipe) recipe;
            helper.assertTrue(shaped.getWidth() == 3 && shaped.getHeight() == 3, name + " 应是 3×3");
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(shaped.getResultItem(server.registryAccess()).getItem()).equals(EssentialCraft5.id(name)), name + " 产物");
            List<Ingredient> in = shaped.getIngredients();
            helper.assertTrue(in.get(2).test(new ItemStack(BuiltInRegistries.ITEM.get(EssentialCraft5.id("world_interactor")))), name + " 右上是世界交互器");
            helper.assertTrue(in.get(4).test(new ItemStack(BuiltInRegistries.ITEM.get(EssentialCraft5.id("void_core")))), name + " 正中是虚空核心");
            helper.assertTrue(in.get(7).test(new ItemStack(BuiltInRegistries.ITEM.get(EssentialCraft5.id("matter_of_eternity")))), name + " 下中是永恒物质");
            boolean teleporter = name.equals("magical_teleporter");
            helper.assertTrue(in.get(3).test(new ItemStack(teleporter ? magicPlate : fortified))
                    && !in.get(3).test(new ItemStack(teleporter ? fortified : magicPlate)), name + " 两侧的板不对");
            for (Ingredient ingredient : in) {
                helper.assertTrue(!ingredient.isEmpty(), name + " 不应有空原料");
            }
        }
        helper.succeed();
    }
}
