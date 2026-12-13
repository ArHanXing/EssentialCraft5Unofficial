package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IElementalCrystal;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.EssenceItem;
import com.flameforge.essentialcraft5.menu.CrystalControllerMenu;
import com.flameforge.essentialcraft5.registry.ECEssence;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.List;
import java.util.Locale;

// 和原作不同：只在旁边有生长中的水晶时空转扣电（原作平均 5 MRU/t 白烧）；加点夹到 100，满了不再吃精华（原作越界整次作废、照扣）。
// 界面显示真实几率 0.1% × (稀有度 + 1)，原作写的 2 × (稀有度 + 1)% 差了一个数量级
public class CrystalControllerBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.IntValue mruUsage;
        public static ModConfigSpec.DoubleValue useMRUChance;
        public static ModConfigSpec.DoubleValue mutationChance;
        public static ModConfigSpec.IntValue bredThreshold;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("crystal_controller");
            maxMRU = builder.defineInRange("max_mru", ECConfig.DEVICE_MAX_MRU, 1, Integer.MAX_VALUE);
            mruUsage = builder.comment("MRU used by the idle drain; feeding one essence costs 10 times this.",
                            "空转每次消耗的 MRU；每吃一个精华消耗它的 10 倍")
                    .defineInRange("mru_usage", 100, 0, 100_000);
            useMRUChance = builder.comment("Chance per tick of the idle drain (only next to a growing crystal).",
                            "每 tick 空转耗能的几率（只在旁边有生长中的水晶时）")
                    .defineInRange("use_mru_chance", 0.05D, 0D, 1D);
            mutationChance = builder.comment("Chance per tick to feed one essence = this × (rarity + 1); rarity 0 common … 3 exceptional.",
                            "每 tick 吃一个精华的几率 = 这个值 × (稀有度 + 1)；稀有度 0 普通 …… 3 卓越")
                    .defineInRange("mutation_chance_modifier", 0.001D, 0D, 1D);
            bredThreshold = builder.comment("Research book step \"selective breeding\": done when a feed leaves the fed element at this value or higher.",
                            "研究手册「定向培育」一步：喂完一次后，喂的那种元素到这个值以上就算做成")
                    .defineInRange("bred_threshold", DEFAULT_BRED_THRESHOLD, 1, (int) IElementalCrystal.MAX_ELEMENT);
            builder.pop();
        }
    }

    public enum Status {
        WORKING(0x00FF00),
        NO_CRYSTAL(0xFFFFFF),
        GROWN(0xFFFF00),
        NO_ESSENCE(0xFFFFFF),
        NO_MRU(0xFFFF00),
        ELEMENT_FULL(0xFFFF00),
        POWERED(0xFF0000);

        private static final Status[] VALUES = values();

        public final int color;

        Status(int color) {
            this.color = color;
        }

        public MutableComponent label() {
            return Component.translatable("gui.essentialcraft5.crystal_controller.status." + name().toLowerCase(Locale.ROOT));
        }

        public static Status byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : NO_CRYSTAL;
        }
    }

    public static final int SLOT_GEM = 0;
    public static final int SLOT_ESSENCE = 1;
    public static final int SLOTS = 2;
    // 原作 mruUsage × 10
    public static final int FEED_COST_MULTIPLIER = 10;
    /** 「定向培育」的默认门槛：普通精华喂一颗水晶的整个生长期平均能加约 25 点，两三代就能推到；30 要四五代 */
    public static final int DEFAULT_BRED_THRESHOLD = 20;
    // 同富集仓成形的 16 格
    public static final double GUIDE_RADIUS = 16D;
    // 只由代码发，进度文件被数据包删掉时什么都不做
    public static final ResourceLocation GUIDE_BRED = EssentialCraft5.id("guide/essence/bred_crystal");
    public static final String GUIDE_CRITERION = "awarded_by_code";

    private static final String TAG_ACTIVE = "active";
    /** 原作 REDSTONE 粒子带 (-1, 1, 0) 的颜色参数，实际显示成绿色 */
    private static final DustParticleOptions PARTICLE = new DustParticleOptions(new Vector3f(0.1F, 0.9F, 0.1F), 1F);

    private final AdjacentCrystal crystal = new AdjacentCrystal();
    private Status status = Status.NO_CRYSTAL;

    private boolean hasCrystal;
    private float crystalSize;
    private final float[] crystalElements = new float[4];

    private boolean active;
    private boolean sentActive;
    private int activeCooldown;

    public CrystalControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ECEssence.CRYSTAL_CONTROLLER_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), SLOTS);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        if (slot == SLOT_ESSENCE) {
            return stack.getItem() instanceof EssenceItem;
        }
        return defaultSlotRule(slot, stack);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    public void neighborChanged() {
        crystal.markDirty();
    }

    public static int feedCost() {
        return ECConfig.get(Config.mruUsage) * FEED_COST_MULTIPLIER;
    }

    // 原作 mutateModifier × (稀有度 + 1)
    public static double feedChance(EssenceItem essence) {
        return ECConfig.get(Config.mutationChance) * (essence.rarity() + 1);
    }

    // 原作 rand.nextInt((稀有度 + 1) × 2) 的上界减 1
    public static int maxGain(EssenceItem essence) {
        return 2 * (essence.rarity() + 1) - 1;
    }

    public static Status evaluate(@Nullable IElementalCrystal crystal, ItemStack essence, int storedMRU, int cost) {
        if (crystal == null) {
            return Status.NO_CRYSTAL;
        }
        if (!crystal.isGrowing()) {
            return Status.GROWN;
        }
        if (!(essence.getItem() instanceof EssenceItem item)) {
            return Status.NO_ESSENCE;
        }
        if (storedMRU < cost) {
            return Status.NO_MRU;
        }
        if (crystal.element(item.element()) >= IElementalCrystal.MAX_ELEMENT) {
            return Status.ELEMENT_FULL;
        }
        return Status.WORKING;
    }

    public static float feed(IElementalCrystal crystal, EssenceItem essence, RandomSource random) {
        return crystal.mutate(essence.element(), random.nextInt(2 * (essence.rarity() + 1)));
    }

    public static int bredThreshold() {
        return Config.bredThreshold == null ? DEFAULT_BRED_THRESHOLD : ECConfig.get(Config.bredThreshold);
    }

    // 只看喂的那种：水晶自己随机突变推不到 20
    public static boolean isBred(IElementalCrystal crystal, IElementalCrystal.Element fed) {
        return crystal.element(fed) >= bredThreshold();
    }

    @Override
    protected void serverTick() {
        if (level == null) {
            return;
        }
        IElementalCrystal found = crystal.find(level, worldPosition);
        snapshot(found);
        if (neighborPowered()) {
            status = Status.POWERED;
        } else {
            work(found);
        }
        updateActive(found != null && mru.getMRU() > 0);
    }

    private void work(@Nullable IElementalCrystal found) {
        if (found != null && found.isGrowing()) {
            int usage = ECConfig.get(Config.mruUsage);
            if (level.random.nextDouble() < ECConfig.get(Config.useMRUChance) && mru.getMRU() >= usage) {
                mru.extractMRU(usage, true);
            }
        }
        int cost = feedCost();
        ItemStack essence = inventory.getStackInSlot(SLOT_ESSENCE);
        status = evaluate(found, essence, mru.getMRU(), cost);
        if (status != Status.WORKING) {
            return;
        }
        EssenceItem item = (EssenceItem) essence.getItem();
        if (level.random.nextDouble() < feedChance(item)) {
            feedOne(found, item, level.random, level.players());
        }
    }

    private void feedOne(IElementalCrystal found, EssenceItem item, RandomSource random, List<? extends Player> candidates) {
        mru.extractMRU(feedCost(), true);
        feed(found, item, random);
        inventory.extractItem(SLOT_ESSENCE, 1, false);
        snapshot(found);
        if (isBred(found, item.element())) {
            awardNearby(candidates);
        }
    }

    private void awardNearby(List<? extends Player> candidates) {
        double cx = worldPosition.getX() + 0.5D;
        double cy = worldPosition.getY() + 0.5D;
        double cz = worldPosition.getZ() + 0.5D;
        for (Player player : candidates) {
            if (player instanceof ServerPlayer serverPlayer && !(player instanceof FakePlayer) && player.isAlive()
                    && player.level() == level && player.distanceToSqr(cx, cy, cz) <= GUIDE_RADIUS * GUIDE_RADIUS) {
                PlayerPentacleBlockEntity.award(serverPlayer, GUIDE_BRED, GUIDE_CRITERION);
            }
        }
    }

    // GameTest 造的真玩家不在世界的玩家表里，名单由调用方给
    public boolean feedNow(RandomSource random, List<? extends Player> candidates) {
        if (level == null || level.isClientSide || neighborPowered()) {
            return false;
        }
        IElementalCrystal found = crystal.find(level, worldPosition);
        ItemStack essence = inventory.getStackInSlot(SLOT_ESSENCE);
        status = evaluate(found, essence, mru.getMRU(), feedCost());
        if (status != Status.WORKING) {
            return false;
        }
        feedOne(found, (EssenceItem) essence.getItem(), random, candidates);
        return true;
    }

    private void snapshot(@Nullable IElementalCrystal found) {
        hasCrystal = found != null;
        if (found == null) {
            return;
        }
        crystalSize = found.size();
        for (IElementalCrystal.Element element : IElementalCrystal.Element.values()) {
            crystalElements[element.ordinal()] = found.element(element);
        }
    }

    // 最快 SYNC_INTERVAL tick 发一次：MRU 在 0 附近来回跳时不刷包
    private void updateActive(boolean now) {
        active = now;
        if (activeCooldown > 0) {
            activeCooldown--;
            return;
        }
        if (active != sentActive) {
            sentActive = active;
            activeCooldown = SYNC_INTERVAL;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void clientTick() {
        if (!active || level == null) {
            return;
        }
        for (int i = 0; i < 2; i++) {
            level.addParticle(PARTICLE,
                    worldPosition.getX() + 0.3D + level.random.nextDouble() / 2D,
                    worldPosition.getY() + 0.3D + i / 2D,
                    worldPosition.getZ() + 0.3D + level.random.nextDouble() / 2D, 0D, 0D, 0D);
        }
    }

    public Status getStatus() {
        return status;
    }

    public boolean hasCrystal() {
        return hasCrystal;
    }

    public int displaySize() {
        return hasCrystal ? (int) Mth.clamp(crystalSize, 0F, IElementalCrystal.MAX_SIZE) : 0;
    }

    public int displayElement(IElementalCrystal.Element element) {
        return hasCrystal ? (int) Mth.clamp(crystalElements[element.ordinal()], 0F, IElementalCrystal.MAX_ELEMENT) : 0;
    }

    public double currentChancePercent() {
        return inventory.getStackInSlot(SLOT_ESSENCE).getItem() instanceof EssenceItem essence ? feedChance(essence) * 100D : 0D;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putBoolean(TAG_ACTIVE, active);
        return tag;
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // 只有客户端收到的更新包里有这个键；存档里没有，服务端每 tick 重算
        active = tag.getBoolean(TAG_ACTIVE);
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new CrystalControllerMenu(id, inventory, this);
    }
}
