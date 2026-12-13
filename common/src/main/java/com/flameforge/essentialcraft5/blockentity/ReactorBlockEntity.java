package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.advancement.StructureFormedTrigger;
import com.flameforge.essentialcraft5.block.ReactorBlock;
import com.flameforge.essentialcraft5.block.ReactorSupportBlock;
import com.flameforge.essentialcraft5.client.render.ArcEffect;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.mru.MRUBalance;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECReactor;
import com.flameforge.essentialcraft5.registry.ECSounds;
import com.flameforge.essentialcraft5.structure.StructureCache;
import com.flameforge.essentialcraft5.structure.StructurePattern;
import com.flameforge.essentialcraft5.structure.StructureResult;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 原作每刻打 5 点，受伤无敌帧让它实际每 10 刻才生效一次；改成每 damage_interval 刻查一次，秒伤一样。
// 只打敌对生物，不打 isSpared 和 #c:bosses，所以不用探测领地：原作打 7³ 内所有生物，贴着领地边建的会电死邻居栏里的牛羊。
// 不豁免持久生物：捡的东西由 DeathLootEvents 按 no_death_loot 保留掉出；按背包豁免的话，捡过金粒的猪灵永远不挨电。
// 每次最多 max_targets 只：刷怪塔把几百只怪挤进 3 格内时，一次放电不处理几百次死亡。原作 1 格物品栏挖掉就吞，这里 0 格。
public class ReactorBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.IntValue mruGenerated;
        public static ModConfigSpec.DoubleValue balance;
        public static ModConfigSpec.BooleanValue damageMobs;
        public static ModConfigSpec.DoubleValue damage;
        public static ModConfigSpec.IntValue damageInterval;
        public static ModConfigSpec.IntValue maxTargets;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("reactor");
            maxMRU = builder.defineInRange("max_mru", ECConfig.GENERATOR_MAX_MRU, 1, Integer.MAX_VALUE);
            mruGenerated = builder.comment("MRU generated per tick while the structure is complete.", "结构完整时每刻产出的 MRU")
                    .defineInRange("mru_generated", 50, 0, 1_000_000);
            balance = builder.comment("Balance of the generated MRU; -1 cycles between 0 and 2 by 0.01 per tick.",
                            "产出 MRU 的平衡值；-1 表示每刻变 0.01、在 0 和 2 之间来回摆")
                    .defineInRange("balance", -1D, -1D, 2D);
            damageMobs = builder.comment("Zap hostile mobs within 3 blocks.", "电 3 格内的敌对生物")
                    .define("damage_mobs", true);
            damage = builder.comment("Damage per zap (MRU discharge: ignores armor points, mobs killed by it drop nothing).",
                            "每次电击的伤害（MRU 电弧：无视护甲值，被它打死的生物不掉落）")
                    .defineInRange("damage", 5D, 0D, 1000D);
            damageInterval = builder.comment("Ticks between zaps (the original hit every tick, but invulnerability frames limited it to one hit per 10 ticks).",
                            "两次电击之间隔几刻（原作每刻都打，但受伤无敌帧让它实际 10 刻才生效一次）")
                    .defineInRange("damage_interval", 10, 1, 200);
            maxTargets = builder.comment("Maximum mobs hurt by one zap.", "一次电击最多打几只")
                    .defineInRange("max_targets", 32, 1, 256);
            builder.pop();
        }
    }

    /** 电击范围：以核心为中心各方向 3 格（原作 AABB x−3 ~ x+4） */
    public static final int RANGE = 3;
    public static final int BALANCE_STEPS = 200;
    /** 客户端同时最多几道电弧（原作 {@code size() <= 20} 才补一道 → 最多 21 道） */
    public static final int MAX_ARCS = 21;
    public static final float SOUND_CHANCE = 0.05F;
    private static final Vec3 ARC_START = new Vec3(0.5D, 1D, 0.5D);

    private final StructureCache xAxis = new StructureCache(ECReactor.REACTOR_STRUCTURE);
    private final StructureCache zAxis = new StructureCache(ECReactor.REACTOR_STRUCTURE);
    private boolean lastAxisZ;
    private boolean balanceRising = true;
    private int zapTimer;

    private final List<ArcEffect> arcs = new ArrayList<>();

    public ReactorBlockEntity(BlockPos pos, BlockState state) {
        super(ECReactor.REACTOR_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), 0);
        // 原作构造器 setBalance(0)：新放下的反应堆从 0 开始往上摆
        mru.setBalance(0F);
    }

    @Override
    protected boolean hasBoundGemSlot() {
        return false;
    }

    // 平衡值每刻都在变，又没有界面、不画出来，不用同步
    @Override
    protected boolean syncBalanceToClient() {
        return false;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return null;
    }

    @Override
    protected void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (!updateStructure(server, false)) {
            zapTimer = 0;
            return;
        }
        mru.addMRU(ECConfig.get(Config.mruGenerated), true);
        double fixed = ECConfig.get(Config.balance);
        if (fixed < 0D) {
            stepBalance();
        } else {
            mru.setBalance((float) fixed);
        }
        if (ECConfig.get(Config.damageMobs) && --zapTimer <= 0) {
            zapTimer = ECConfig.get(Config.damageInterval);
            zap(server);
        }
    }

    @Override
    protected void clientTick() {
        ArcEffect.tickAll(arcs);
        if (level == null || !ReactorBlock.isFormed(getBlockState())) {
            arcs.clear();
            return;
        }
        RandomSource random = level.random;
        if (random.nextFloat() < SOUND_CHANCE) {
            level.playLocalSound(worldPosition.getX() + 0.5D, worldPosition.getY() + 1D, worldPosition.getZ() + 0.5D,
                    ECSounds.GEN_ELECTRICITY.get(), SoundSource.BLOCKS, 1F, 1F, false);
        }
        if (arcs.size() < MAX_ARCS) {
            // 原作终点 = 起点 + 三个轴各 MathUtils.randomFloat（两个 [0,1) 相减，±1）
            Vec3 end = ARC_START.add(random.nextFloat() - random.nextFloat(), random.nextFloat() - random.nextFloat(),
                    random.nextFloat() - random.nextFloat());
            arcs.add(new ArcEffect(random, ARC_START, end, ArcEffect.Style.REACTOR));
        }
    }

    public List<ArcEffect> arcs() {
        return arcs;
    }

    public boolean formed() {
        return (lastAxisZ ? zAxis : xAxis).formed();
    }

    public void markStructureDirty() {
        xAxis.markDirty();
        zAxis.markDirty();
    }

    private boolean updateStructure(ServerLevel server, boolean force) {
        boolean formed = checkStructure(server, force);
        BlockState state = getBlockState();
        if (state.hasProperty(ReactorBlock.FORMED) && state.getValue(ReactorBlock.FORMED) != formed) {
            // UPDATE_ALL：两侧的支架（updateShape）跟着改电栏，客户端拿到新状态后换浮球位置、开始 / 停止冒电弧
            server.setBlock(worldPosition, state.setValue(ReactorBlock.FORMED, formed), Block.UPDATE_ALL);
            if (formed) {
                StructureFormedTrigger.triggerNearby(server, worldPosition, ECReactor.REACTOR_STRUCTURE_ID, 0);
            }
        }
        return formed;
    }

    // 两个轴不可能同时成形：一个要支架的格子，另一个要空气
    private boolean checkStructure(ServerLevel server, boolean force) {
        check(lastAxisZ ? zAxis : xAxis, server, lastAxisZ ? ECReactor.Z_AXIS : ECReactor.X_AXIS, force);
        if ((lastAxisZ ? zAxis : xAxis).formed()) {
            return true;
        }
        StructureCache other = lastAxisZ ? xAxis : zAxis;
        check(other, server, lastAxisZ ? ECReactor.X_AXIS : ECReactor.Z_AXIS, force);
        if (other.formed()) {
            lastAxisZ = !lastAxisZ;
            return true;
        }
        return false;
    }

    private StructureResult check(StructureCache cache, ServerLevel server, Direction facing, boolean force) {
        return force ? cache.checkNow(server, worldPosition, facing) : cache.check(server, worldPosition, facing);
    }

    // 先立即重判一次结构：右键是玩家手动刷新，不走 20 刻节流
    public Component statusMessage() {
        if (level instanceof ServerLevel server && updateStructure(server, true)) {
            return Component.translatable("message.essentialcraft5.reactor.formed", mru.getMRU(), mru.getMaxMRU(),
                    MRUBalance.describe(mru.getBalance()));
        }
        StructureCache shown = preferZAxis() ? zAxis : xAxis;
        StructurePattern.Mismatch mismatch = shown.mismatch();
        if (mismatch != null) {
            return mismatch.message().copy().withStyle(ChatFormatting.RED);
        }
        String key = shown.status() == StructureResult.UNKNOWN ? "structure.essentialcraft5.unknown" : "structure.essentialcraft5.incomplete";
        return Component.translatable(key).withStyle(ChatFormatting.RED);
    }

    private boolean preferZAxis() {
        if (level == null) {
            return lastAxisZ;
        }
        boolean xSupport = isSupport(worldPosition.east()) || isSupport(worldPosition.west());
        boolean zSupport = isSupport(worldPosition.north()) || isSupport(worldPosition.south());
        return zSupport && !xSupport;
    }

    private boolean isSupport(BlockPos pos) {
        return level != null && level.getBlockState(pos).getBlock() instanceof ReactorSupportBlock;
    }

    public void stepBalance() {
        int step = Mth.clamp(Math.round(mru.getBalance() * 100F), 0, BALANCE_STEPS);
        if (balanceRising) {
            step = Math.min(BALANCE_STEPS, step + 1);
            if (step >= BALANCE_STEPS) {
                balanceRising = false;
            }
        } else {
            step = Math.max(0, step - 1);
            if (step <= 0) {
                balanceRising = true;
            }
        }
        mru.setBalance(step / 100F);
    }

    public boolean isBalanceRising() {
        return balanceRising;
    }

    public void setBalanceRising(boolean rising) {
        balanceRising = rising;
    }

    public int zap(ServerLevel server) {
        List<Mob> targets = server.getEntitiesOfClass(Mob.class, new AABB(worldPosition).inflate(RANGE), ReactorBlockEntity::canDamage);
        if (targets.isEmpty()) {
            return 0;
        }
        DamageSource source = ECDamageTypes.mruDischarge(server);
        float damage = (float) ECConfig.get(Config.damage);
        int limit = ECConfig.get(Config.maxTargets);
        int hit = 0;
        for (Mob mob : targets) {
            if (hit >= limit) {
                break;
            }
            if (mob.hurt(source, damage)) {
                hit++;
            }
        }
        return hit;
    }

    // 不打 #forge:bosses：凋灵被补刀会丢下界之星
    public static boolean canDamage(LivingEntity entity) {
        return entity instanceof Enemy
                && !(entity instanceof Player)
                && entity.isAlive()
                && !ECEntityRules.isSpared(entity)
                && !entity.getType().is(Tags.EntityTypes.BOSSES);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        xAxis.save(tag, "structure_x");
        zAxis.save(tag, "structure_z");
        tag.putBoolean("axis_z", lastAxisZ);
        tag.putBoolean("balance_rising", balanceRising);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        xAxis.load(tag, "structure_x");
        zAxis.load(tag, "structure_z");
        lastAxisZ = tag.getBoolean("axis_z");
        balanceRising = !tag.contains("balance_rising") || tag.getBoolean("balance_rising");
    }

    /** 包住浮球（成形时顶到 y+1.6）和电弧（起点核心顶面中心，终点各轴 ±1 再加分叉），别用无限渲染盒 */
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(1.5D).expandTowards(0D, 1D, 0D);
    }
}
