package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IESPEHandler;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.api.WindAffinity;
import com.flameforge.essentialcraft5.espe.ESPEStorage;
import com.flameforge.essentialcraft5.espe.ESPETransfer;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.player.WindWishes;
import com.flameforge.essentialcraft5.recipe.WindImbueRecipe;
import com.flameforge.essentialcraft5.registry.ECWind;
import com.flameforge.essentialcraft5.structure.StructureCache;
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
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.List;

// 已受眷顾再注风灵魂石直接拒绝、什么都不扣：原作照样抽走 4 万 ESPE，还把灵魂石换成空白的，绑定的玩家丢了。
// 右键时立即重判一次结构：原作用 40 tick 的缓存，拆了一块护板以后 2 秒里还能注风。
// ESPE 够不够按抽得出来的量算、留 1e-6：原作 floor 以后比较，4 万整的配方抽到 39999.9999 会失败。
// 祭坛 41 格都要摆对，跨着别人的领地边界搭不起来；右键别人的符文由领地的交互保护管，不另做 canEdit 探测。
public class WindRuneBlockEntity extends BlockEntity {

    public enum Outcome {
        PASS,
        STATUS,
        NOT_FORMED,
        NO_ESPE,
        ALREADY_WINDBOUND,
        NOT_ALLOWED,
        IMBUED,
        WINDBOUND,
        NEEDS_WINDBOUND,
        WISH
    }

    public static final ResourceLocation WINDBOUND_ADVANCEMENT = EssentialCraft5.id("guide/wind/windbound");
    public static final String WINDBOUND_CRITERION = "windbound";

    /** 只在更新包里（存档里没有）：客户端据此画符文、出粒子 */
    private static final String TAG_FORMED = "formed";
    private static final double EPS = 1.0E-6D;
    /** 原作 SmokeFX 的两种颜色：平时 (0.2, 1, 0.45)，注风成功 (0.7, 1, 0.85) */
    private static final DustParticleOptions AMBIENT = new DustParticleOptions(new Vector3f(0.2F, 1F, 0.45F), 1F);
    private static final DustParticleOptions BURST = new DustParticleOptions(new Vector3f(0.7F, 1F, 0.85F), 1.5F);
    /** 原作柱子处的 REDSTONE 粒子传 (-1, 1, 0)：红色为负被截成 0，实际是绿色 */
    private static final DustParticleOptions PILLAR = new DustParticleOptions(new Vector3f(0F, 0.8F, 0F), 1F);

    private static final List<BlockPos> PILLAR_OFFSETS = ECWind.RUNE_STRUCTURE.offsets(ECWind.RUNE_PILLAR);

    private final StructureCache structure = new StructureCache(ECWind.RUNE_STRUCTURE);
    /** 服务端：上次同步给客户端的结果；客户端：更新包里收到的结果 */
    private boolean formed;

    public WindRuneBlockEntity(BlockPos pos, BlockState state) {
        super(ECWind.WIND_RUNE_BE.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, WindRuneBlockEntity be) {
        be.structure.check(level, pos, Direction.NORTH);
        be.syncFormed();
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, WindRuneBlockEntity be) {
        if (!be.formed) {
            return;
        }
        RandomSource random = level.random;
        level.addParticle(AMBIENT, pos.getX() + 0.5D + spread(random) * 1.6D, pos.getY(), pos.getZ() + 0.5D + spread(random) * 1.6D,
                0D, random.nextDouble() * 0.3D, 0D);
        long time = level.getGameTime();
        int movement = (int) (time % 60L);
        if (movement > 30) {
            movement = 60 - movement;
        }
        double lift = movement / 30D + ((time & 1L) == 0L ? 0D : 2D);
        for (BlockPos offset : PILLAR_OFFSETS) {
            level.addParticle(PILLAR, pos.getX() + offset.getX() + 0.5D, pos.getY() + offset.getY() + lift, pos.getZ() + offset.getZ() + 0.5D,
                    0D, 0D, 0D);
        }
    }

    /** 原作 MathUtils.randomDouble：[-1, 1) */
    private static double spread(RandomSource random) {
        return random.nextDouble() * 2D - 1D;
    }

    private void syncFormed() {
        boolean now = structure.formed();
        if (now != formed && level != null && !level.isClientSide) {
            formed = now;
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public boolean isFormed() {
        return formed;
    }

    public StructureCache structure() {
        return structure;
    }

    public boolean wouldHandle(Player player) {
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty() || isWishSwap(player, held)) {
            return true;
        }
        return level != null && WindImbueRecipe.find(level, held) != null;
    }

    // 两端判断要一致；WindWishEvents.windWishSwapClick 在 RightClickBlock 里放行了方块交互，否则原版会去喝药水
    private static boolean isWishSwap(Player player, ItemStack held) {
        return player.isShiftKeyDown() && held.is(ECWind.AIR_POTION.get()) && WindWishes.swapApplies(player);
    }

    public Outcome imbue(Player player) {
        Level level = this.level;
        if (level == null || level.isClientSide) {
            return Outcome.PASS;
        }
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            if (player.isShiftKeyDown() && WindWishes.Config.enabled() && player instanceof ServerPlayer serverPlayer
                    && ECProtection.isRealPlayer(serverPlayer)) {
                if (!checkNow()) {
                    player.displayClientMessage(structureProblem(), true);
                    return Outcome.NOT_FORMED;
                }
                WindWishes.ask(serverPlayer);
                return Outcome.WISH;
            }
            reportStatus(player);
            return Outcome.STATUS;
        }
        if (isWishSwap(player, held) && player instanceof ServerPlayer serverPlayer && ECProtection.isRealPlayer(serverPlayer)) {
            if (!checkNow()) {
                player.displayClientMessage(structureProblem(), true);
                return Outcome.NOT_FORMED;
            }
            WindWishes.swap(serverPlayer, held);
            return Outcome.WISH;
        }
        WindImbueRecipe recipe = WindImbueRecipe.find(level, held);
        if (recipe == null) {
            return Outcome.PASS;
        }
        if (!checkNow()) {
            player.displayClientMessage(structureProblem(), true);
            return Outcome.NOT_FORMED;
        }
        if (recipe.requiresWindbound() && !WindAffinity.isWindbound(player)) {
            player.displayClientMessage(Component.translatable("message.essentialcraft5.wind_rune.needs_windbound")
                    .withStyle(ChatFormatting.DARK_AQUA), true);
            return Outcome.NEEDS_WINDBOUND;
        }
        IPlayerData data = null;
        if (recipe.grantsWindbound()) {
            data = player instanceof FakePlayer ? null : PlayerDataEvents.get(player);
            if (data == null) {
                return Outcome.NOT_ALLOWED;
            }
            if (data.isWindbound()) {
                player.displayClientMessage(Component.translatable("message.essentialcraft5.wind_rune.already_windbound")
                        .withStyle(ChatFormatting.DARK_AQUA), true);
                return Outcome.ALREADY_WINDBOUND;
            }
        }
        // 创造模式看服务端的能力位（原作 capabilities.isCreativeMode 同理）
        if (!player.getAbilities().instabuild) {
            double cost = recipe.getEspe();
            double available = availableESPE();
            if (available + EPS < cost) {
                player.displayClientMessage(Component.translatable("message.essentialcraft5.wind_rune.no_espe",
                        ESPEStorage.format(available), ESPEStorage.format(cost)).withStyle(ChatFormatting.RED), true);
                return Outcome.NO_ESPE;
            }
            if (!drain(cost)) {
                // 刚算过够，同一刻里不会不够；万一（柱子的实现不守规矩）已经原样还回去了
                return Outcome.NO_ESPE;
            }
        }
        burst();
        if (data != null) {
            data.setWindbound(true);
            player.sendSystemMessage(Component.translatable("message.essentialcraft5.wind_rune.windbound").withStyle(ChatFormatting.AQUA));
            awardWindbound(player);
            return Outcome.WINDBOUND;
        }
        ItemStack result = recipe.assemble(held);
        held.shrink(1);
        if (held.isEmpty()) {
            // 原作：这一格用完了就把产物直接放进这一格
            player.setItemInHand(InteractionHand.MAIN_HAND, result);
        } else {
            ItemHandlerHelper.giveItemToPlayer(player, result);
        }
        return Outcome.IMBUED;
    }

    private boolean checkNow() {
        StructureResult result = structure.checkNow(level, worldPosition, Direction.NORTH);
        syncFormed();
        return result == StructureResult.MATCH;
    }

    private Component structureProblem() {
        if (structure.status() == StructureResult.UNKNOWN) {
            return Component.translatable("structure.essentialcraft5.unknown").withStyle(ChatFormatting.RED);
        }
        StructurePattern.Mismatch mismatch = structure.mismatch();
        return mismatch != null ? mismatch.message().copy().withStyle(ChatFormatting.RED)
                : Component.translatable("structure.essentialcraft5.incomplete").withStyle(ChatFormatting.RED);
    }

    private void reportStatus(Player player) {
        if (checkNow()) {
            player.displayClientMessage(Component.translatable("message.essentialcraft5.wind_rune.status",
                    ESPEStorage.format(availableESPE())).withStyle(ChatFormatting.DARK_AQUA), true);
        } else {
            player.displayClientMessage(structureProblem(), true);
        }
    }

    private List<BlockPos> pillars() {
        return PILLAR_OFFSETS.stream().map(worldPosition::offset).toList();
    }

    public double availableESPE() {
        if (level == null) {
            return 0D;
        }
        double total = 0D;
        for (BlockPos pillar : pillars()) {
            IESPEHandler handler = ESPETransfer.loadedHandler(level, pillar, ESPETransfer.sideFacing(pillar, worldPosition));
            if (handler != null) {
                double amount = handler.extractESPE(Double.MAX_VALUE, false);
                if (amount > 0) {
                    total += amount;
                }
            }
        }
        return total;
    }

    private boolean drain(double cost) {
        if (!(cost > 0)) {
            return true;
        }
        ESPEStorage buffer = new ESPEStorage(() -> cost, 0);
        ESPETransfer.pullFromAround(level, worldPosition, buffer, PILLAR_OFFSETS);
        double got = buffer.getESPE();
        if (got + EPS >= cost) {
            return true;
        }
        for (BlockPos pillar : pillars()) {
            if (!(got > 0)) {
                break;
            }
            IESPEHandler handler = ESPETransfer.loadedHandler(level, pillar, ESPETransfer.sideFacing(pillar, worldPosition));
            if (handler != null) {
                got = handler.addESPE(got, true);
            }
        }
        return false;
    }

    /** 注风成功的一团风（原作客户端 300 个 SmokeFX；这里服务端发一个粒子包，客户端按数量散开） */
    private void burst() {
        if (level instanceof ServerLevel server) {
            server.sendParticles(BURST, worldPosition.getX() + 0.5D, worldPosition.getY() + 0.1D, worldPosition.getZ() + 0.5D,
                    80, 0.8D, 0.1D, 0.8D, 0.05D);
        }
    }

    private static void awardWindbound(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            AdvancementHolder advancement = serverPlayer.server.getAdvancements().get(WINDBOUND_ADVANCEMENT);
            if (advancement != null) {
                serverPlayer.getAdvancements().award(advancement, WINDBOUND_CRITERION);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        structure.save(tag);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains(TAG_FORMED)) {
            formed = tag.getBoolean(TAG_FORMED);
        } else {
            // 存档：读档后缓存标脏，第一次判定之前沿用存档里的结果
            structure.load(tag);
            formed = structure.formed();
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(TAG_FORMED, formed);
        return tag;
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** 原作 getRenderBoundingBox：地上的符文图案盖住周围 3×3 */
    public AABB getRenderBoundingBox() {
        return new AABB(Vec3.atLowerCornerOf(worldPosition.offset(-1, 0, -1)), Vec3.atLowerCornerOf(worldPosition.offset(2, 1, 2)));
    }
}
