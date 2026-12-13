package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.MithrilineCrystalPillarBlockEntity;
import com.flameforge.essentialcraft5.registry.ECMithriline;
import com.flameforge.essentialcraft5.registry.ECTags;
import com.flameforge.essentialcraft5.structure.StructurePattern;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Supplier;

// 类名还叫 Mithriline 是因为最早只有米斯莱一种，注册名 mithriline_crystal_pillar 存档已经在用；档位不存盘，每次按方块现取。
// 附魔加成照原作 getEnchantPowerBonus，只在底座、7.5 / 15 / 30 / 60 / 120；产能、上限五种共用米斯莱那一份配置。
// 新柱子要注册自己的方块实体类型（原版只认构造时给的方块，不在里面的不 tick），用 lambda 传时写类名限定，只写字段名是非法前向引用；
// 要 PushReaction.BLOCK（三段会被推散），加进 ESPE_PILLARS，客户端登记渲染器。结构里用 pillarRule：只用 Rule.tag 时柱子放低一格也算数，那格却抽不到 ESPE。
public class MithrilineCrystalPillarBlock extends TripleTallBlock {

    // 原版附魔台最多吃到 15，魔力附魔台按它自己的规则累加 enchantPower
    public enum Tier {
        MITHRILINE(7.5F),
        PALE(15F),
        VOID(30F),
        DEMONIC(60F),
        // 原作没有配方、只在创造栏，这里魔力工作台有生存配方
        SHADE(120F);

        private static final Tier[] VALUES = values();

        private final float enchantPower;

        Tier(float enchantPower) {
            this.enchantPower = enchantPower;
        }

        /** 0~4：原作 TYPE 序号，也是 ESPE 存储的 tier */
        public int index() {
            return ordinal();
        }

        public float enchantPower() {
            return enchantPower;
        }

        @Nullable
        public static Tier byIndex(int index) {
            return index >= 0 && index < VALUES.length ? VALUES[index] : null;
        }
    }

    // 以后的柱子由注册它的模块在自己的 tags 文件里追加
    public static final TagKey<Block> ESPE_PILLARS = ECTags.modBlock("espe_pillars");

    private static final VoxelShape SHAPE = Block.box(4D, 0D, 4D, 12D, 16D, 12D);

    private final Tier tier;
    private final Supplier<BlockEntityType<MithrilineCrystalPillarBlockEntity>> blockEntityType;

    // blockEntityType 用的时候才取，所以可以指向后面才注册的类型
    public MithrilineCrystalPillarBlock(Properties properties, Tier tier,
                                        Supplier<BlockEntityType<MithrilineCrystalPillarBlockEntity>> blockEntityType) {
        super(properties);
        this.tier = Objects.requireNonNull(tier);
        this.blockEntityType = Objects.requireNonNull(blockEntityType);
    }

    public Tier tier() {
        return tier;
    }

    public BlockEntityType<MithrilineCrystalPillarBlockEntity> blockEntityType() {
        return blockEntityType.get();
    }

    public static int tierOf(BlockState state) {
        return state.getBlock() instanceof MithrilineCrystalPillarBlock pillar ? pillar.tier.index() : -1;
    }

    public static boolean isPillarBase(BlockState state, int minTier) {
        return state.is(ESPE_PILLARS) && state.hasProperty(PART) && isBottom(state) && tierOf(state) >= minTier;
    }

    public static StructurePattern.Rule pillarRule(int minTier, Supplier<BlockState> display, String legendKey) {
        return StructurePattern.Rule.predicate((level, pos, state) -> isPillarBase(state, minTier), display, legendKey);
    }

    public static StructurePattern.Rule pillarRule(String legendKey) {
        return pillarRule(0, () -> ECMithriline.MITHRILINE_CRYSTAL_PILLAR.get().defaultBlockState(), legendKey);
    }

    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return isBottom(state) ? new MithrilineCrystalPillarBlockEntity(pos, state) : null;
    }

    /** 逻辑只在服务端；客户端的浮动动画由 BER 按世界时间算，不用 tick */
    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null
                : createTickerHelper(type, blockEntityType(), MithrilineCrystalPillarBlockEntity::serverTick);
    }

    @Override
    public float getEnchantPowerBonus(BlockState state, LevelReader level, BlockPos pos) {
        return isBottom(state) ? tier.enchantPower() : 0F;
    }
}
