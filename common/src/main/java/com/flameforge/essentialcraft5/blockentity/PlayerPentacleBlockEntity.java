package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.ambience.AmbienceParticles;
import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.IESPEHandler;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.corruption.CorruptionGate;
import com.flameforge.essentialcraft5.espe.ESPETransfer;
import com.flameforge.essentialcraft5.menu.PlayerPentacleMenu;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECPentacle;
import com.flameforge.essentialcraft5.structure.StructurePattern;
import com.flameforge.essentialcraft5.structure.StructureResult;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

// 4 档同 3 档每根柱子按 2 倍算：4 档多的是 4 根柱子和暗渎柱 ×4 的产能，不再翻倍。
// 原作按钮包带着客户端自报的创造模式就免费清效果，不查坐标、下标、档位；这里只认 clickMenuButton，全在服务端判。
// 按钮按效果本身编号、不按身上第几个：同步有延迟时不会治错。柱子只读已加载的，不触发区块加载。
// 界面的有效 ESPE 由服务端算好同步：1.20 的柱子不同步 ESPE。
public class PlayerPentacleBlockEntity extends MRUBlockEntity {

    public static final int CHECK_INTERVAL = 40;
    /** 原作 consumeModifier：柱子里 1 点 ESPE 只顶 0.36 点 */
    public static final double CONSUME_MODIFIER = 0.36D;
    private static final int PARTICLE_INTERVAL = 2;
    private static final double EPS = 1.0E-6D;
    private static final String TAG_TIER = "tier";

    public static final ResourceLocation GUIDE_CURE = EssentialCraft5.id("guide/pentacle/cure");
    public static final String GUIDE_CURE_CRITERION = "cured";
    public static final ResourceLocation GUIDE_TIER1 = EssentialCraft5.id("guide/pentacle/tier1");
    public static final String GUIDE_TIER1_CRITERION = "formed";
    public static final ResourceLocation GUIDE_TIER2 = EssentialCraft5.id("guide/pentacle/tier2");
    public static final ResourceLocation GUIDE_TIER3 = EssentialCraft5.id("guide/pentacle/tier3");
    public static final ResourceLocation GUIDE_TIER4 = EssentialCraft5.id("guide/pentacle/tier4");
    public static final ResourceLocation MAIN_PLAYER_PENTACLE = EssentialCraft5.id("main/player_pentacle");

    // 原作 GlStateManager.color 的值，下标 = 档位 + 1；4 档是暗渎紫，比 2 档的紫暗、偏蓝，和 3 档的红分得开
    private static final float[][] TIER_COLORS = {
            {0.2F, 0.2F, 0.2F}, {0F, 1F, 0F}, {0F, 0F, 1F}, {0.5F, 0F, 0.5F}, {1F, 0F, 0F}, {0.35F, 0.12F, 0.55F}};

    // 下标 = 档位 + 1；比符文颜色亮，深色背景上看得清（4 档 #A070E0 对黑底约 5.3:1）。
    // 和 TIER_COLORS 一样长，加档要一起加
    private static final int[] TIER_TEXT = {0xAAAAAA, 0x55FF55, 0x5599FF, 0xCC66CC, 0xFF5555, 0xA070E0};

    private int tier = -1;
    private int checkTimer;
    /** 界面每 tick 要读两次（拆成两格同步），同一 tick 里只算一次 */
    private long espeCacheTime = Long.MIN_VALUE;
    private int espeCache;

    public PlayerPentacleBlockEntity(BlockPos pos, BlockState state) {
        super(ECPentacle.PLAYER_PENTACLE_BE.get(), pos, state, () -> 0, 0);
    }

    public int getTier() {
        return tier;
    }

    public static int tierTextColor(int tier) {
        return TIER_TEXT[Math.max(-1, Math.min(ECPentacle.MAX_TIER, tier)) + 1];
    }

    public static float[] tierColor(int tier) {
        return TIER_COLORS[Math.max(-1, Math.min(ECPentacle.MAX_TIER, tier)) + 1];
    }

    @Override
    protected void serverTick() {
        if (--checkTimer <= 0) {
            checkTimer = CHECK_INTERVAL;
            recheckTier();
        }
    }

    public int recheckTier() {
        if (level == null || level.isClientSide) {
            return tier;
        }
        int now = computeTier(level, worldPosition, tier);
        if (now != tier) {
            tier = now;
            espeCacheTime = Long.MIN_VALUE;
            level.blockEntityChanged(worldPosition);
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
        return tier;
    }

    public static int computeTier(Level level, BlockPos pos, int previous) {
        int result = -1;
        for (int t = 0; t < ECPentacle.TIER_PATTERNS.size(); t++) {
            StructurePattern pattern = ECPentacle.TIER_PATTERNS.get(t);
            StructureResult match = pattern.match(level, pos, Direction.NORTH).result();
            if (match == StructureResult.UNKNOWN) {
                return previous;
            }
            if (match == StructureResult.MISMATCH) {
                break;
            }
            result = t;
        }
        return result;
    }

    private List<IESPEHandler> pillars() {
        List<IESPEHandler> out = new ArrayList<>();
        if (level == null) {
            return out;
        }
        for (BlockPos offset : ECPentacle.pillarOffsets(tier)) {
            BlockPos at = worldPosition.offset(offset);
            IESPEHandler handler = ESPETransfer.loadedHandler(level, at, ESPETransfer.sideFacing(at, worldPosition));
            if (handler != null) {
                out.add(handler);
            }
        }
        return out;
    }

    private int multiplier() {
        return multiplier(tier);
    }

    // 3 档起 2 倍同原作；4 档同 3 档，不再往上翻
    public static int multiplier(int tier) {
        return tier >= 3 ? 2 : 1;
    }

    // CorruptionGate 按它判这一档治不治得了，两端都会调：柱子上限是 SERVER 配置，会同步
    public static long maxEffectiveESPE(int tier) {
        if (tier < 0) {
            return 0L;
        }
        int clamped = Math.min(tier, ECPentacle.MAX_TIER);
        int pillars = 0;
        for (int t = 0; t <= clamped; t++) {
            pillars += ECPentacle.PILLAR_OFFSETS.get(t).size();   // 每次发作都要判，不建 pillarOffsets 那张新表
        }
        double perPillar = ECConfig.get(MithrilineCrystalPillarBlockEntity.Config.maxESPE);
        double sum = pillars * perPillar * multiplier(clamped);
        return (long) Math.min(Long.MAX_VALUE, Math.floor(sum * CONSUME_MODIFIER));
    }

    public int effectiveESPE() {
        if (level == null || level.isClientSide || tier < 0) {
            return 0;
        }
        long now = level.getGameTime();
        if (espeCacheTime != now) {
            double sum = 0D;
            for (IESPEHandler handler : pillars()) {
                sum += handler.getESPE() * multiplier();
            }
            espeCacheTime = now;
            espeCache = (int) Math.min(Integer.MAX_VALUE, Math.floor(sum * CONSUME_MODIFIER));
        }
        return espeCache;
    }

    // 同原作 consumed /= consumeModifier，int 截断
    public static int rawCost(int cost) {
        return (int) (cost / CONSUME_MODIFIER);
    }

    // 只在服务端调，档位由调用方先判好
    public boolean consumeESPE(int cost) {
        if (level == null || level.isClientSide || tier < 0 || cost < 0) {
            return false;
        }
        int mult = multiplier();
        double needed = rawCost(cost);
        List<IESPEHandler> handlers = pillars();
        double available = 0D;
        for (IESPEHandler handler : handlers) {
            available += handler.getESPE() * mult;
        }
        if (available + EPS < needed) {
            return false;
        }
        double remaining = needed;
        for (IESPEHandler handler : handlers) {
            if (remaining <= EPS) {
                break;
            }
            remaining -= handler.extractESPE(remaining / mult, true) * mult;
        }
        espeCacheTime = Long.MIN_VALUE;
        return true;
    }

    // 只在服务端调，按钮号、距离由菜单的 clickMenuButton 校验；free 只给服务端判定的创造模式玩家
    public boolean cure(ServerPlayer player, @Nullable CorruptionEffects.Effect effect, boolean free) {
        if (effect == null || level == null || level.isClientSide) {
            return false;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null || !data.hasCorruptionEffect(effect.id())) {
            return false;
        }
        if (!free) {
            int now = recheckTier();
            if (now < effect.category().minPentacleTier() || !consumeESPE(effect.cost())) {
                return false;
            }
        }
        data.removeCorruptionEffect(effect.id());
        level.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.8F, 1.2F);
        player.displayClientMessage(Component.translatable("message.essentialcraft5.player_pentacle.cured",
                Component.translatable(effect.nameKey())).withStyle(ChatFormatting.AQUA), true);
        award(player, GUIDE_CURE, GUIDE_CURE_CRITERION);
        return true;
    }

    /** 发进度（进度文件不存在时什么都不做，整合包删了它也不报错） */
    public static void award(ServerPlayer player, ResourceLocation id, String criterion) {
        AdvancementHolder advancement = player.server.getAdvancements().get(id);
        if (advancement != null) {
            player.getAdvancements().award(advancement, criterion);
        }
    }

    /**
     * 打开界面时当场重判一次档位（刚搭完不用等 2 秒）。打勾、记档位不在这里做，等界面真的打开（{@link #onMenuOpened}）：
     * 混合端先调这里、再发插件的打开容器事件，插件拦下打开时界面没开。
     */
    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        if (player instanceof ServerPlayer) {
            recheckTier();
        }
        return new PlayerPentacleMenu(id, inventory, this);
    }

    // 打开过一次成形的五芒星，腐化效果才会抽到这名玩家；只记自己能动的五芒星，见 mayRecordTier
    public void onMenuOpened(ServerPlayer player) {
        int now = tier;
        if (now >= 1) {
            award(player, GUIDE_TIER1, GUIDE_TIER1_CRITERION);
        }
        if (now >= 2) {
            award(player, GUIDE_TIER2, GUIDE_TIER1_CRITERION);
        }
        if (now >= 3) {
            award(player, GUIDE_TIER3, GUIDE_TIER1_CRITERION);
            award(player, MAIN_PLAYER_PENTACLE, GUIDE_TIER1_CRITERION);
        }
        if (now >= 4) {
            award(player, GUIDE_TIER4, GUIDE_TIER1_CRITERION);
        }
        if (now >= 0 && mayRecordTier(player, now)) {
            CorruptionGate.recordPentacle(player, now);
        }
    }

    // 档位只升不降，别人的高档五芒星（被骗去打开、之后不让用了）会让人提前抽到自己还治不了的效果。
    // 所以只认主人；别人以他的身份问一次那一格能不能动，能动才记，只在档位真会升时才问。
    public boolean mayRecordTier(ServerPlayer player, int now) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null || level == null || Math.min(now, ECPentacle.MAX_TIER) <= data.getPentacleTier()) {
            return false;
        }
        if (!CorruptionEffects.respectClaims()) {
            return true;
        }
        ServerPlayer owner = ECProtection.onlineOwner(this);
        if (owner != null && owner.getUUID().equals(player.getUUID())) {
            return true;
        }
        return ECProtection.check(player, level, worldPosition, this) == ECProtection.Verdict.ALLOW;
    }

    @Override
    protected void clientTick() {
        if (level == null || tier < 0 || innerRotation % PARTICLE_INTERVAL != 0) {
            return;
        }
        // 原作 movement：60 tick 一个来回的三角波，粒子在柱子底座、+2 两处上下走
        int movement = (int) (level.getGameTime() % 60);
        if (movement > 30) {
            movement = 60 - movement;
        }
        for (int t = 0; t <= Math.min(tier, ECPentacle.MAX_TIER); t++) {
            float[] color = tierColor(t);
            DustParticleOptions dust = new DustParticleOptions(new Vector3f(color[0], color[1], color[2]), 1F);
            for (BlockPos offset : ECPentacle.PILLAR_OFFSETS.get(t)) {
                BlockPos at = worldPosition.offset(offset);
                if (!(level.getBlockEntity(at) instanceof MithrilineCrystalPillarBlockEntity)) {
                    continue;
                }
                double x = at.getX() + 0.5D;
                double z = at.getZ() + 0.5D;
                AmbienceParticles.add(level, dust, x, at.getY() + movement / 30D, z, 0D, 0D, 0D);
                AmbienceParticles.add(level, dust, x, at.getY() + 2D + movement / 30D, z, 0D, 0D, 0D);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putByte(TAG_TIER, (byte) tier);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // 旧数据没有这个键时是 −1；读档后第一个服务端 tick 就重判
        tier = tag.contains(TAG_TIER) ? Math.max(-1, Math.min(ECPentacle.MAX_TIER, tag.getByte(TAG_TIER))) : -1;
        checkTimer = 0;
    }

    /** 符文是 3×3 的方形斜放、转着画（对角 4.24 格），比方块本身大 */
    public AABB getRenderBoundingBox() {
        return new AABB(Vec3.atLowerCornerOf(worldPosition.offset(-2, 0, -2)), Vec3.atLowerCornerOf(worldPosition.offset(3, 1, 3)));
    }
}
