package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IESPEHandler;
import com.flameforge.essentialcraft5.block.MithrilineCrystalPillarBlock;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.espe.ESPEAccess;
import com.flameforge.essentialcraft5.espe.ESPEStorage;
import com.flameforge.essentialcraft5.espe.SidedESPEHandler;
import com.flameforge.essentialcraft5.registry.ECMithriline;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 看天空照原作的高度图语义：柱顶上一格往上没有挡天空光的方块；雪层照 1.20 原版算挡，原作不挡。
// 不能用 1.20 的 canSeeSky：它看天空光照，末地没有天空光，原作「末地 0.1」那档就永远拿不到了。
// 产速乘档位倍率 tier_multipliers，原作五种柱子一样快；ESPE 不同步给客户端，渲染用不到存量。
public class MithrilineCrystalPillarBlockEntity extends BlockEntity {

    public static final class Config {
        public static ForgeConfigSpec.DoubleValue espeGenerated;
        public static ForgeConfigSpec.DoubleValue espeGeneratedEnd;
        public static ForgeConfigSpec.BooleanValue requiresUnobstructedSky;
        public static ForgeConfigSpec.DoubleValue maxESPE;
        public static ForgeConfigSpec.ConfigValue<List<? extends Double>> tierMultipliers;

        public static final List<Double> DEFAULT_TIER_MULTIPLIERS = List.of(1D, 1.5D, 2D, 3D, 4D);

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.push("mithriline_crystal_pillar");
            espeGenerated = builder.comment("ESPE made per tick when the crystal can see the sky.",
                            "看得见天空时每 tick 产出的 ESPE")
                    .defineInRange("espe_generated", 0.025D, 0D, 1_000_000D);
            espeGeneratedEnd = builder.comment("ESPE made per tick in the End.", "在末地每 tick 产出的 ESPE")
                    .defineInRange("espe_generated_end", 0.1D, 0D, 1_000_000D);
            requiresUnobstructedSky = builder.comment("Whether nothing may block the light above the crystal.",
                            "柱顶上方是否不能有挡光的方块")
                    .define("requires_unobstructed_sky", true);
            maxESPE = builder.defineInRange("max_espe", 10000D, 1D, 1_000_000_000D);
            tierMultipliers = builder.comment("Generation multiplier per pillar tier, in order: mithriline, pale, void, demonic, shade "
                                    + "(the original made all five equally fast). Missing entries use the last one.",
                            "各档水晶柱产速倍率，依次是米斯莱、淡青、虚空、恶魔、暗渎（原作五种一样快）；少写的档按最后一个算")
                    .defineList("tier_multipliers", DEFAULT_TIER_MULTIPLIERS, o -> o instanceof Number n && n.doubleValue() >= 0D);
            builder.pop();
        }
    }

    public static final int SKY_CHECK_INTERVAL = 20;
    public static final String TAG_ESPE = "espe_storage";

    private final ESPEStorage storage;
    @Nullable
    private LazyOptional<IESPEHandler> espeCap;
    private int skyCheckTimer;
    private boolean seesSky;
    private boolean ticking;
    private boolean unsaved;

    private final int tier;

    public MithrilineCrystalPillarBlockEntity(BlockPos pos, BlockState state) {
        super(typeOf(state), pos, state);
        this.tier = Math.max(0, MithrilineCrystalPillarBlock.tierOf(state));
        this.storage = new ESPEStorage(() -> ECConfig.get(Config.maxESPE), tier).onChanged(this::storageChanged);
        // 各根柱子的结算刻按位置错开，一片柱子不会挤在同一个 tick 里
        this.skyCheckTimer = 1 + Math.floorMod(pos.hashCode(), SKY_CHECK_INTERVAL);
    }

    // 存档里方块被换掉这类异常时退回米斯莱柱的类型
    private static BlockEntityType<?> typeOf(BlockState state) {
        return state.getBlock() instanceof MithrilineCrystalPillarBlock pillar
                ? pillar.blockEntityType() : ECMithriline.MITHRILINE_CRYSTAL_PILLAR_BE.get();
    }

    public int getTier() {
        return tier;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, MithrilineCrystalPillarBlockEntity be) {
        be.tick(level);
    }

    private void tick(Level level) {
        if (--skyCheckTimer > 0) {
            return;
        }
        skyCheckTimer = SKY_CHECK_INTERVAL;
        seesSky = !ECConfig.get(Config.requiresUnobstructedSky) || seesSky(level, worldPosition);
        if (seesSky) {
            ticking = true;
            try {
                // 一秒结算一次：每刻的产量 × 间隔刻数，平均速率和逐刻累加一样
                storage.addESPE(generation(level, tier) * SKY_CHECK_INTERVAL, true);
            } finally {
                ticking = false;
            }
        }
        // 自己攒的那一份每秒标记一次存盘（被熔炉抽走时 storageChanged 另会立即标记）
        if (unsaved) {
            unsaved = false;
            level.blockEntityChanged(worldPosition);
        }
    }

    public static double generation(Level level) {
        return ECConfig.get(level.dimension() == Level.END ? Config.espeGeneratedEnd : Config.espeGenerated);
    }

    public static double generation(Level level, int tier) {
        return generation(level) * tierMultiplier(tier);
    }

    public static double tierMultiplier(int tier) {
        List<? extends Number> list = Config.tierMultipliers == null ? DEFAULT_LIST : ECConfig.getValue(Config.tierMultipliers);
        if (list == null || list.isEmpty()) {
            return 1D;
        }
        return Math.max(0D, list.get(Math.max(0, Math.min(tier, list.size() - 1))).doubleValue());
    }

    private static final List<Double> DEFAULT_LIST = Config.DEFAULT_TIER_MULTIPLIERS;

    // 原作 canBlockSeeSky(pos.up(3))；1.12 的高度图是最高的不透光方块，这里从柱顶上一格扫到地表高度图为止。
    // 下界放在基岩屋顶上面照样看得见，和原作一样。
    public static boolean seesSky(Level level, BlockPos bottom) {
        BlockPos.MutableBlockPos cursor = bottom.above(3).mutable();
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, cursor.getX(), cursor.getZ());
        for (int y = cursor.getY(); y < top; y++) {
            cursor.setY(y);
            if (blocksSkyLight(level, cursor, level.getBlockState(cursor))) {
                return false;
            }
        }
        return true;
    }

    // 照原版 ChunkSkyLightSources.isEdgeOccluded：台阶、楼梯、耕地、土径、雪层的 getLightBlock 是 0，
    // 只看不透光度会漏掉；玻璃、地毯的遮挡形状是空的，不挡。
    public static boolean blocksSkyLight(Level level, BlockPos pos, BlockState state) {
        if (state.getLightBlock(level, pos) > 0) {
            return true;
        }
        return Block.isFaceFull(LightEngine.getOcclusionShape(level, pos, state, Direction.DOWN), Direction.DOWN)
                || Block.isFaceFull(LightEngine.getOcclusionShape(level, pos, state, Direction.UP), Direction.UP);
    }

    /** 被熔炉抽走（tick 外的变化）立即标记存盘：所在区块可能已加载但不 tick，等不到下一次标记 */
    private void storageChanged() {
        if (ticking) {
            unsaved = true;
        } else if (level != null && !level.isClientSide) {
            level.blockEntityChanged(worldPosition);
        }
    }

    public ESPEStorage getESPEStorage() {
        return storage;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(TAG_ESPE, storage.serializeNBT());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        storage.deserializeNBT(tag.getCompound(TAG_ESPE));
    }

    /** 水晶在底座上方 0~1 格之间浮动、高 2 格，最高到底座 +3（原作 getRenderBoundingBox 同） */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition, worldPosition.offset(1, 3, 1));
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ECCapabilities.ESPE && !isRemoved()) {
            if (espeCap == null) {
                // 原作不分面、能进能出
                espeCap = LazyOptional.of(() -> new SidedESPEHandler(storage, ESPEAccess.BOTH));
            }
            return espeCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        if (espeCap != null) {
            espeCap.invalidate();
            espeCap = null;
        }
    }
}
