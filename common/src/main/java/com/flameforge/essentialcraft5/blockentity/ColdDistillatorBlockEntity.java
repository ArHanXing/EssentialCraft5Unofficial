package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.ambience.MachineAmbience;
import com.flameforge.essentialcraft5.ambience.MachineAmbiences;
import com.flameforge.essentialcraft5.api.IColdBlock;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.ColdDistillatorMenu;
import com.flameforge.essentialcraft5.registry.ECGenerators;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

// 寒气只伤主人和无主的生物：原作对 3 格内所有生物上负面效果、造成不带攻击者的伤害，领地、PvP 开关都拦不住。
// 不探测领地，每个目标查一次权限太贵；别人的生物由 ECEntityRules 的名单排除
public class ColdDistillatorBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.DoubleValue balance;
        public static ModConfigSpec.DoubleValue mruGenModifier;
        public static ModConfigSpec.BooleanValue harmEntities;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("cold_distillator");
            maxMRU = builder.defineInRange("max_mru", ECConfig.GENERATOR_MAX_MRU * 10, 1, Integer.MAX_VALUE);
            balance = builder.comment("Balance of the MRU produced.", "产出 MRU 的平衡值（0 为纯冰冻）")
                    .defineInRange("balance", 0D, 0D, 2D);
            mruGenModifier = builder.comment("MRU per tick = floor(sum of cold values within 3 blocks) x this.",
                            "每 tick 产量 = 3 格内冷值之和取整 × 这个倍率")
                    .defineInRange("mru_gen_modifier", 1D, 0D, 1000D);
            harmEntities = builder.comment("While producing, give a random creature within 3 blocks mining fatigue, weakness and slowness"
                                    + " (only the owner among players; villagers, player-built golems, saddled camels and tamed, leashed or named creatures are spared).",
                            "产出时给 3 格内随机一个生物上挖掘疲劳、虚弱、缓慢，并有概率造成伤害（玩家只影响主人本人；村民、玩家造的傀儡、装了鞍的骆驼和驯服、拴绳、起了名字的生物不受影响）")
                    .define("damage_entities_around", true);
            builder.pop();
        }
    }

    public static final int RADIUS = 3;
    // 原作每 tick 扫 343 格；放冰块后最多晚 1 秒产量才变
    public static final int SCAN_INTERVAL = 20;
    public static final int HARM_INTERVAL = 5;
    // 原作每 tick 重加一遍效果，每次都给玩家发更新包；剩余时间少于余量才续
    private static final int EFFECT_DURATION = 3000;
    private static final int EFFECT_REFRESH_MARGIN = 20;
    private static final int EFFECT_AMPLIFIER = 2;

    // 不存盘：加载后第一个 tick 就会重扫
    private double coldSum;
    private int scanCooldown;
    private int generation;

    private boolean generatedThisTick;

    public ColdDistillatorBlockEntity(BlockPos pos, BlockState state) {
        super(ECGenerators.COLD_DISTILLATOR_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), 0);
    }

    @Override
    protected void serverTick() {
        mru.setBalance((float) ECConfig.get(Config.balance));
        if (level == null) {
            return;
        }
        if (--scanCooldown <= 0) {
            scanCooldown = SCAN_INTERVAL;
            coldSum = scanCold(level, worldPosition);
        }
        // 原作 getMRU() 先把冷值之和取整，再乘倍率取整。冷值是 0.3、0.15 这种二进制除不尽的小数，
        // 累加会差一点点（10 块浮冰加出来是 2.9999…，直接取整成 2），取整前补一个极小量
        generation = (int) ((int) (coldSum + 1e-6) * ECConfig.get(Config.mruGenModifier) + 1e-6);
        generatedThisTick = false;
        if (!neighborPowered()) {
            generatedThisTick = mru.addMRU(generation, true) > 0;
            // 15 格范围的查实体不用每刻做：隔 HARM_INTERVAL 刻做一次，各台错开（效果本来就一次续好几秒）
            if (generation > 0 && Math.floorMod(level.getGameTime() + worldPosition.hashCode(), HARM_INTERVAL) == 0
                    && ECConfig.get(Config.harmEntities)) {
                harmAround(level);
            }
        }
    }

    public static double scanCold(Level level, BlockPos center) {
        double sum = 0D;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int y = -RADIUS; y <= RADIUS; y++) {
                for (int z = -RADIUS; z <= RADIUS; z++) {
                    pos.setWithOffset(center, x, y, z);
                    sum += coldValue(level, pos, level.getBlockState(pos));
                }
            }
        }
        return sum;
    }

    public static double coldValue(BlockGetter level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof IColdBlock cold) {
            return cold.getColdModifier(level, pos, state);
        }
        // 蓝冰、细雪是 1.13 以后的方块，原作没有，这里也算进来。原作的压缩比是冰 0.15 → 浮冰 0.3（×2，不是按 9 块算），
        // 蓝冰照这个比例本该 0.6，但不能超过本模组的霜冻石（0.5），取 0.4；细雪同雪块
        if (state.is(Blocks.BLUE_ICE)) {
            return 0.4D;
        }
        if (state.is(Blocks.PACKED_ICE)) {
            return 0.3D;
        }
        if (state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW)) {
            return 0.2D;
        }
        if (state.is(Blocks.ICE)) {
            return 0.15D;
        }
        if (state.is(Blocks.SNOW)) {
            return 0.05D;
        }
        return 0D;
    }

    // 挑中不受影响的就这 tick 作罢，同原作挑中创造模式玩家时
    private void harmAround(Level level) {
        List<LivingEntity> entities = level.getEntitiesOfClass(LivingEntity.class, new AABB(worldPosition).inflate(RADIUS));
        if (entities.isEmpty()) {
            return;
        }
        LivingEntity target = entities.get(level.random.nextInt(entities.size()));
        if (sparedFromCold(target, ECProtection.owner(this))) {
            return;
        }
        refreshEffect(target, MobEffects.DIG_SLOWDOWN);
        refreshEffect(target, MobEffects.WEAKNESS);
        refreshEffect(target, MobEffects.MOVEMENT_SLOWDOWN);
        // 原作每刻 20%；现在隔 HARM_INTERVAL 刻来一次，挨一下以后还有受伤无敌，折成 60% 大致一样疼
        if (level.random.nextFloat() < 0.6F) {
            target.hurt(level.damageSources().starve(), 1F);
        }
    }

    // 没有主人的机器（/setblock、结构、别的模组放的）不影响任何玩家；别的生物照 ECEntityRules.isSpared 的名单跳过
    public static boolean sparedFromCold(LivingEntity target, @Nullable UUID owner) {
        if (target instanceof Player player) {
            return player.isCreative() || !player.getUUID().equals(owner);
        }
        return ECEntityRules.isSpared(target);
    }

    private static void refreshEffect(LivingEntity target, Holder<MobEffect> effect) {
        MobEffectInstance current = target.getEffect(effect);
        if (current == null || current.getAmplifier() < EFFECT_AMPLIFIER
                || current.getDuration() < EFFECT_DURATION - EFFECT_REFRESH_MARGIN) {
            target.addEffect(new MobEffectInstance(effect, EFFECT_DURATION, EFFECT_AMPLIFIER));
        }
    }

    public int getGeneration() {
        return generation;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new ColdDistillatorMenu(id, inventory, this);
    }

    @Override
    protected boolean ambientWorking() {
        return generatedThisTick;
    }

    @Override
    protected MachineAmbience.Profile ambience() {
        return MachineAmbiences.COLD_DISTILLATOR;
    }
}
