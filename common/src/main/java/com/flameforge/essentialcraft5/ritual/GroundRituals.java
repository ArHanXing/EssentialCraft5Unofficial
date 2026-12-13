package com.flameforge.essentialcraft5.ritual;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.mru.ECCorruption;
import com.flameforge.essentialcraft5.registry.ECBootstrap;
import com.flameforge.essentialcraft5.registry.ECMaterials;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.DoubleSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

// 原作这段在 ticksExisted % 20 之后，本来就是每 20 tick 扫一次，概率照搬不用换算；原作各玩家各扫各的，同一个掉落物会被消耗两次，这里合并去重。
// 放魔晶簇的算在扔东西的人（getOwner）头上：要在这个维度、在线、能放方块的真玩家，没有就不触发；成功时以他的身份放，被拒还原、不消耗；失败先问那格他能不能动，能动才照原作消耗。
// 钻石、绿宝石仪式不改方块，照旧触发；钻石仪式只把 MRU 汇进扔东西的人能动的聚集体，没有这个人就找最近的。
// 1.12 → 1.20：岩浆、水看流体标签（含流动和含水方块），草方块是 grass_block，沙子含红沙，石英块含錾制和石英柱；可疑的沙子、石英砖、平滑石英、灵魂土是新方块，不算。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class GroundRituals {

    /** 检查间隔（原作 ticksExisted % 20） */
    public static final int INTERVAL = 20;
    public static final int DIAMOND_MRU = 5000;

    @FunctionalInterface
    private interface Outcome {
        void apply(ServerLevel level, BlockPos pos, ItemEntity catalyst);
    }

    private record Ritual(Item catalyst, Predicate<BlockState> center, Predicate<BlockState> ring, float chance,
                          @Nullable Supplier<? extends Block> cluster, @Nullable Outcome outcome) {
    }

    private static final List<Ritual> RITUALS = List.of(
            clusterRitual(Items.BLAZE_POWDER, state -> state.is(Blocks.NETHERRACK),
                    state -> state.getFluidState().is(FluidTags.LAVA), ECMaterials.FIRE_DROPS_CLUSTER),
            clusterRitual(Items.CLAY_BALL, state -> state.is(Blocks.ICE),
                    state -> state.getFluidState().is(FluidTags.WATER), ECMaterials.WATER_DROPS_CLUSTER),
            clusterRitual(Items.SLIME_BALL, state -> state.is(Blocks.SLIME_BLOCK),
                    state -> state.is(Blocks.GRASS_BLOCK), ECMaterials.EARTH_DROPS_CLUSTER),
            clusterRitual(Items.GUNPOWDER,
                    state -> state.is(Blocks.QUARTZ_BLOCK) || state.is(Blocks.CHISELED_QUARTZ_BLOCK) || state.is(Blocks.QUARTZ_PILLAR),
                    state -> state.is(Blocks.SAND) || state.is(Blocks.RED_SAND), ECMaterials.AIR_DROPS_CLUSTER),
            new Ritual(Items.DIAMOND, state -> state.is(Blocks.EMERALD_BLOCK), state -> state.is(Blocks.SOUL_SAND), 0.6F, null,
                    // 传扔钻石的人进去：领地那一关只把这些 MRU 汇进他能动的聚集体
                    (level, pos, catalyst) -> ECCorruption.increaseAt(level, pos, DIAMOND_MRU, throwerOf(level, catalyst))),
            new Ritual(Items.EMERALD, state -> state.is(Blocks.EMERALD_BLOCK), state -> state.is(Blocks.SOUL_SAND), 0.5F, null,
                    (level, pos, catalyst) -> {
                        // 原作 new EntityItem(world, x, y, z, stack)：带一点随机初速度，1.20 的同名构造器一样
                        ItemEntity soulStone = new ItemEntity(level, catalyst.getX(), catalyst.getY(), catalyst.getZ(),
                                new ItemStack(ECBootstrap.SOUL_STONE.get()));
                        level.addFreshEntity(soulStone);
                    })
    );

    private GroundRituals() {
    }

    private static Ritual clusterRitual(Item catalyst, Predicate<BlockState> center, Predicate<BlockState> ring,
                                        Supplier<? extends Block> cluster) {
        return new Ritual(catalyst, center, ring, 0.8F, cluster, null);
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) {
            return;
        }
        if (level.getGameTime() % INTERVAL != 0 || level.players().isEmpty()) {
            return;
        }
        // 几个玩家挨在一起时，同一个掉落物只检查一次
        Set<ItemEntity> items = new LinkedHashSet<>();
        for (ServerPlayer player : level.players()) {
            // 原作：以玩家脚下为中心的 1×1×1 方框向外扩 (2, 1, 2)
            AABB box = new AABB(player.getX() - 2.5D, player.getY() - 1.5D, player.getZ() - 2.5D,
                    player.getX() + 2.5D, player.getY() + 1.5D, player.getZ() + 2.5D);
            items.addAll(level.getEntitiesOfClass(ItemEntity.class, box, ItemEntity::isAlive));
        }
        for (ItemEntity item : items) {
            if (item.isAlive()) {
                check(level, item, () -> level.random.nextFloat());
            }
        }
    }

    public static boolean check(ServerLevel level, ItemEntity item, DoubleSupplier roll) {
        return check(level, item, throwerOf(level, item), roll);
    }

    // GameTest 的测试玩家不在世界里，ItemEntity#getOwner() 找不到它，扔东西的人由测试传进来
    public static boolean check(ServerLevel level, ItemEntity item, @Nullable Player thrower, DoubleSupplier roll) {
        ItemStack stack = item.getItem();
        if (stack.isEmpty()) {
            return false;
        }
        Ritual ritual = null;
        for (Ritual candidate : RITUALS) {
            if (stack.is(candidate.catalyst())) {
                ritual = candidate;
                break;
            }
        }
        if (ritual == null) {
            return false;
        }
        BlockPos pos = item.blockPosition();
        BlockPos center = pos.below();
        if (!ritual.center().test(level.getBlockState(center)) || !level.isEmptyBlock(pos)) {
            return false;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (!ritual.ring().test(level.getBlockState(center.relative(direction)))) {
                return false;
            }
        }
        boolean success = roll.getAsDouble() <= ritual.chance();
        Supplier<? extends Block> cluster = ritual.cluster();
        if (cluster != null) {
            // 两种被拒都当没触发，不消耗、不冒烟；原作掷骰失败也消耗，这里只在他自己能动的格子照原作消耗
            if (!ECProtection.isRealPlayer(thrower)) {
                return false;
            }
            // placeGuarded、canEdit 按设计不查冒险 / 旁观模式（右键放方块那条路原版已经查过 mayBuild），
            // 丢东西不走那条路，这里自己查
            if (!thrower.mayBuild()) {
                return false;
            }
            boolean allowed = success
                    ? ECProtection.placeGuarded(thrower, level, pos, cluster.get().defaultBlockState(), Direction.UP)
                    : ECProtection.canEdit(thrower, level, pos);
            if (!allowed) {
                return false;
            }
        }
        consumeOne(item);
        // 原作 MiscUtils.spawnParticlesOnServer("explosion_normal", …)：1.13 起叫 poof
        level.sendParticles(ParticleTypes.POOF, item.getX(), item.getY(), item.getZ(), 1, 0D, 0D, 0D, 0D);
        Outcome outcome = ritual.outcome();
        if (success && outcome != null) {
            outcome.apply(level, pos, item);
        }
        return true;
    }

    // getOwner 只在这个维度按 UUID 找，人下线了就找不到；只有玩家按 Q 丢的记着人，发射器、怪物、方块、死亡掉落都没有
    @Nullable
    public static Player throwerOf(ServerLevel level, ItemEntity item) {
        Entity owner = item.getOwner();
        return ECProtection.isRealPlayer(owner) && owner.level() == level ? (Player) owner : null;
    }

    // 换一份新的堆叠写回，原地 shrink 不会同步给客户端
    private static void consumeOne(ItemEntity item) {
        ItemStack remaining = item.getItem().copy();
        remaining.shrink(1);
        if (remaining.isEmpty()) {
            item.discard();
        } else {
            item.setItem(remaining);
        }
    }
}
