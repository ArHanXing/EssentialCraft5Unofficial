package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.registry.ECSolar;
import com.flameforge.essentialcraft5.structure.StructureCache;
import com.flameforge.essentialcraft5.structure.StructureResult;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import com.flameforge.essentialcraft5.util.ECLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 原作光束实体会存进区块、重进世界时复活；这里光束不做实体，服务端直接通知吸收器、发方块事件包画光柱（见 fireBeam）。
// 一道光束只给一台吸收器：原作光束实体碰撞箱 0.6×1.8，吸收器又在周围 3×3×3 里找，一个棱镜能同时喂最多 34 台。
// 只烧敌对生物，见 mayBurn；光束落地不放火，机器不自动放方块。摆法有格子在没加载的区块里时不自毁。
// 原作每刻查 12×140×12 的实体、靠无敌帧每 10 刻扣一次血，这里直接每 10 刻查，结果相同。
public class SolarPrismBlockEntity extends BlockEntity {

    public static final class Config {
        public static ModConfigSpec.DoubleValue beamChance;
        public static ModConfigSpec.BooleanValue requiresSky;
        public static ModConfigSpec.BooleanValue requiresMidday;
        public static ModConfigSpec.BooleanValue ignoreRain;
        public static ModConfigSpec.BooleanValue burnPlayers;
        // 不用 ConfigValue.set：服务端配置自动存盘，后台重读会冲掉刚设的值
        @Nullable
        private static volatile Boolean testBurnPlayers;

        public static boolean burnPlayers() {
            Boolean override = testBurnPlayers;
            return override != null ? override : burnPlayers != null && ECConfig.get(burnPlayers);
        }

        // 只在同一段同步代码里设、测、还原；传 null 恢复
        public static void setBurnPlayersForTest(@Nullable Boolean value) {
            testBurnPlayers = value;
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("solar_prism");
            beamChance = builder.comment("Chance each tick to fire a solar beam while the conditions hold.",
                            "条件满足时每刻打出一道太阳光束的几率")
                    .defineInRange("solar_beam_chance", 0.025D, 0D, 1D);
            requiresSky = builder.comment("Whether the prism must see the sky.", "棱镜正上方是否必须看得到天空")
                    .define("requires_unobstructed_sky", true);
            requiresMidday = builder.comment("Whether beams only fire around midday (day time 5000-7000).",
                            "是否只在正午前后（一天中的时间 5000~7000）出光束")
                    .define("requires_midday", true);
            ignoreRain = builder.comment("Whether beams also fire while it rains.", "下雨时是否照样出光束")
                    .define("ignore_rain", false);
            burnPlayers = builder.comment(
                            "Beams only burn hostile mobs. Turn this on to also burn players near the landing spot, like the original mod",
                            "(the fire has no attacker, so PvP settings and claims cannot stop it).",
                            "光束只烧敌对生物。打开后落点附近的玩家也烧，同原作（火焰伤害没有攻击者，PvP 开关和领地都拦不住）")
                    .define("burn_players", false);
            builder.pop();
        }
    }

    public static final int BEAM_DURATION = 20;
    /** 伤害间隔：和生物的无敌帧一致 */
    public static final int DAMAGE_INTERVAL = 10;
    /** 光束伤害（原作 attackEntityFrom(ON_FIRE, 3)） */
    public static final float BEAM_DAMAGE = 3F;
    /** 着火秒数（原作 setFire(5)） */
    public static final int BEAM_FIRE_SECONDS = 5;
    /** 伤害范围：落点水平 ±6、往下 6，往上 128 + 6（原作 d0 = 6、posY + 128） */
    public static final double DAMAGE_RADIUS = 6D;
    public static final double DAMAGE_HEIGHT = 128D;
    /** 一天中出光束的时间窗（含两端，原作 getWorldTime() % 24000 在 [5000, 7000]） */
    public static final long WINDOW_START = 5000L;
    public static final long WINDOW_END = 7000L;
    // 方块事件的两个参数在网络包里都只有一个无符号字节，落点深度（主世界最多 383）拆成两半：
    // id = EVENT_BEAM + 深度 / 256，参数 = 深度 % 256
    public static final int EVENT_BEAM = 1;
    private static final int EVENT_BEAM_LAST = EVENT_BEAM + 15;
    private static final int MAX_DEPTH = ((EVENT_BEAM_LAST - EVENT_BEAM + 1) << 8) - 1;

    private final StructureCache structure = new StructureCache(ECSolar.PRISM_STRUCTURE);

    // 服务端，不存盘：光束只有 1 秒
    private int beamTicks;
    private int beamLandingY;
    private int damageCooldown;
    @Nullable
    private BlockPos lastTarget;

    // 初值保证 gameTime 从 0 起也不会误判成有光束
    private long clientBeamUntil = -100L;
    private int clientBeamDepth;

    public SolarPrismBlockEntity(BlockPos pos, BlockState state) {
        super(ECSolar.SOLAR_PRISM_BE.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SolarPrismBlockEntity be) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        // 摆法不对就自毁掉落；区块没加载（UNKNOWN）不算不对
        if (be.structure.check(level, pos, Direction.NORTH) == StructureResult.MISMATCH) {
            level.destroyBlock(pos, true);
            return;
        }
        be.tickBeam(server);
        if (be.structure.formed() && level.random.nextDouble() < ECConfig.get(Config.beamChance) && canFire(level, pos)) {
            be.fireBeam(server);
        }
    }

    public static boolean canFire(Level level, BlockPos pos) {
        if (ECConfig.get(Config.requiresMidday) && !isSolarWindow(level.getDayTime())) {
            return false;
        }
        if (!ECConfig.get(Config.ignoreRain) && level.isRaining()) {
            return false;
        }
        // 棱镜本身透天空光，看它上面一格和看它自己一样；原作 canBlockSeeSky(pos)
        return !ECConfig.get(Config.requiresSky) || level.canSeeSky(pos.above());
    }

    public static boolean isSolarWindow(long dayTime) {
        long time = Math.floorMod(dayTime, 24000L);
        return time >= WINDOW_START && time <= WINDOW_END;
    }

    @Nullable
    public BlockPos fireBeam(ServerLevel level) {
        BlockPos landing = findLanding(level, worldPosition);
        if (landing == null) {
            return null;
        }
        if (beamTicks <= 0) {
            // 新的一段光照：下一刻立即伤害；光束重叠时沿用原来的伤害节奏
            damageCooldown = 0;
        }
        beamTicks = BEAM_DURATION;
        beamLandingY = landing.getY();
        SunRayAbsorberBlockEntity target = findAbsorber(level, landing);
        lastTarget = target == null ? null : target.getBlockPos();
        if (target != null) {
            target.illuminate(BEAM_DURATION);
        }
        // 通知客户端画光柱：原版方块事件包直接发给追踪棱镜所在区块的玩家（落点在同一竖列、同一区块），每道光束一个包。
        // 不走 level.blockEvent：ServerLevel.runBlockEvents 只广播给离棱镜 64 格（三维距离）以内的玩家，棱镜架得高时吸收器旁的人收不到
        int depth = Math.min(MAX_DEPTH, worldPosition.getY() - landing.getY());
        ClientboundBlockEventPacket packet = new ClientboundBlockEventPacket(worldPosition, getBlockState().getBlock(), EVENT_BEAM + (depth >> 8), depth & 0xFF);
        level.getChunkSource().chunkMap.getPlayers(new ChunkPos(worldPosition), false).forEach(p -> p.connection.send(packet));
        return landing;
    }

    // 同原作从正下方那格开始找，那格不是空气就不出光束；原作只找到 y=0，这里到世界底部
    @Nullable
    public static BlockPos findLanding(Level level, BlockPos prism) {
        int min = level.getMinBuildHeight();
        BlockPos.MutableBlockPos cursor = prism.mutable().move(Direction.DOWN);
        if (cursor.getY() < min || !level.getBlockState(cursor).isAir()) {
            return null;
        }
        while (cursor.getY() > min) {
            cursor.move(Direction.DOWN);
            if (!level.getBlockState(cursor).isAir()) {
                return cursor.immutable();
            }
        }
        return null;
    }

    // 水平 ±1、往下 1 往上 2，是原作光束碰撞箱能碰到的范围
    @Nullable
    public static SunRayAbsorberBlockEntity findAbsorber(Level level, BlockPos landing) {
        if (ECLevels.loadedBlockEntity(level, landing) instanceof SunRayAbsorberBlockEntity direct) {
            return direct;
        }
        SunRayAbsorberBlockEntity best = null;
        int bestDistance = Integer.MAX_VALUE;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = -1; dy <= 2; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int distance = dx * dx + dy * dy + dz * dz;
                    if (distance == 0 || distance >= bestDistance) {
                        continue;
                    }
                    cursor.setWithOffset(landing, dx, dy, dz);
                    if (ECLevels.loadedBlockEntity(level, cursor) instanceof SunRayAbsorberBlockEntity absorber) {
                        best = absorber;
                        bestDistance = distance;
                    }
                }
            }
        }
        return best;
    }

    private void tickBeam(ServerLevel level) {
        if (beamTicks <= 0) {
            return;
        }
        if (damageCooldown <= 0) {
            hurtEntities(level);
            damageCooldown = DAMAGE_INTERVAL;
        }
        damageCooldown--;
        beamTicks--;
    }

    private void hurtEntities(ServerLevel level) {
        double x = worldPosition.getX() + 0.5D;
        double z = worldPosition.getZ() + 0.5D;
        AABB box = new AABB(x - DAMAGE_RADIUS, beamLandingY - DAMAGE_RADIUS, z - DAMAGE_RADIUS,
                x + DAMAGE_RADIUS, beamLandingY + DAMAGE_HEIGHT + DAMAGE_RADIUS, z + DAMAGE_RADIUS);
        burn(level, level.getEntitiesOfClass(LivingEntity.class, box, EntitySelector.NO_SPECTATORS));
    }

    // 混合端自检直接调它：测试玩家不在世界的实体表里，查范围查不到
    public static void burn(ServerLevel level, List<? extends LivingEntity> entities) {
        for (LivingEntity entity : entities) {
            if (mayBurn(entity)) {
                entity.igniteForSeconds(BEAM_FIRE_SECONDS);
                entity.hurt(level.damageSources().onFire(), BEAM_DAMAGE);
            }
        }
    }

    // 光束的火焰伤害没有攻击者，PvP 开关、领地的 PvP / 动物保护都拦不住，落点水平 6 格又会伸进邻居的领地，所以只烧敌对生物。
    // 玩家只在 burn_players 开着时烧，创造、旁观照旧不烧。
    public static boolean mayBurn(LivingEntity entity) {
        if (!entity.isAlive() || entity.isSpectator()) {
            return false;
        }
        if (entity instanceof Player player) {
            return Config.burnPlayers() && !player.getAbilities().invulnerable;
        }
        // 盔甲架是装饰：ArmorStand.hurt 对火焰伤害直接扣 4 点、没有无敌帧，打两下再烧 5 秒就毁了，而且盔甲架物品不掉（它也不是 Enemy，这里写明）
        if (entity instanceof ArmorStand) {
            return false;
        }
        return entity instanceof Enemy && !sparedFromBeam(entity);
    }

    // 装了鞍的骆驼也不烧：骆驼不用驯服就能骑，没有别的办法看出是谁在用
    public static boolean sparedFromBeam(LivingEntity entity) {
        return ECEntityRules.isSpared(entity);
    }

    public boolean isBeamActive() {
        return beamTicks > 0;
    }

    @Nullable
    public BlockPos lastTarget() {
        return lastTarget;
    }

    public StructureCache structure() {
        return structure;
    }

    // 服务端不走 level.blockEvent，这里的服务端分支只是照惯例认领这些 id
    @Override
    public boolean triggerEvent(int id, int param) {
        if (id >= EVENT_BEAM && id <= EVENT_BEAM_LAST) {
            if (level != null && level.isClientSide) {
                clientBeamDepth = Math.max(1, ((id - EVENT_BEAM) << 8) | (param & 0xFF));
                clientBeamUntil = level.getGameTime() + BEAM_DURATION;
            }
            return true;
        }
        return super.triggerEvent(id, param);
    }

    /** 原作光束剩余寿命是 5 的倍数时（15、10、5、0）在落点放一次火焰环境音（WEATHER 类，音量 10、音调 2），这里在客户端本地放 */
    public static void clientTick(Level level, BlockPos pos, BlockState state, SolarPrismBlockEntity be) {
        long remaining = be.clientBeamUntil - level.getGameTime();
        if (remaining >= 0 && remaining < BEAM_DURATION && remaining % 5 == 0) {
            level.playLocalSound(pos.getX() + 0.5D, pos.getY() - be.clientBeamDepth, pos.getZ() + 0.5D,
                    SoundEvents.FIRE_AMBIENT, SoundSource.WEATHER, 10F, 2F, false);
        }
    }

    public boolean isBeamVisible(long gameTime) {
        return gameTime < clientBeamUntil;
    }

    public long clientBeamUntil() {
        return clientBeamUntil;
    }

    public int clientBeamDepth() {
        return clientBeamDepth;
    }

    /** 渲染范围：3×3 的板；有光柱时往下到落点、往上到世界顶部（光柱穿过棱镜一直画到天上，同原作） */
    public AABB getRenderBoundingBox() {
        BlockPos p = worldPosition;
        double bottom = p.getY();
        double top = p.getY() + 1D;
        if (level != null && isBeamVisible(level.getGameTime())) {
            bottom = p.getY() - clientBeamDepth;
            top = Math.max(top, level.getMaxBuildHeight());
        }
        return new AABB(p.getX() - 1D, bottom, p.getZ() - 1D, p.getX() + 2D, top, p.getZ() + 2D);
    }

    // 只存结构判定的上次结果：读档后邻区块还没加载时不会误判

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        structure.save(tag);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        structure.load(tag);
    }
}
