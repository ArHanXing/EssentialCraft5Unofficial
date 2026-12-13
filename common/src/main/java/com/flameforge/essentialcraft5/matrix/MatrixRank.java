package com.flameforge.essentialcraft5.matrix;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.api.MatrixRanks;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// 门只挡进、不挡出，永远不会把人困在海纳尔；创造、旁观不挡，只看本人的阶。
// 从海纳尔以外进海纳尔的入口都调 mayEnterHoanna，以后加的入口也调；别的模组和指令的跨维度传送由 MatrixRankGateEvents 兜底。
// 回报按阶写在代码里、不进数据；关掉矩阵阶时已有的阶照给回报，只是门全开、升不了新阶。
// 和平难度不刷敌对生物，图谱条件按已满足算；改回别的难度后照实际图谱算，已升的阶不收回。
public final class MatrixRank {

    public static final int MAX = MatrixRanks.MAX;
    public static final int STABILITY_RANK = 7;
    public static final int VISION_RANK = 1;
    public static final float RADIATION_RESISTANCE = 0.05F;
    public static final int RADIATION_RANK = 5;
    public static final String FLOOR_ACTION = "matrix_rank_floor_";
    public static final String RANK_STEP = "guide/matrix/rank_";

    @Nullable
    private static Boolean testEnabled;
    @Nullable
    private static Integer testHoannaGate;
    @Nullable
    private static Integer testHolopadGate;
    @Nullable
    private static Integer testCalamityGate;
    @Nullable
    private static Boolean testPeaceful;
    @Nullable
    private static Boolean testBlockAllEntries;

    private MatrixRank() {
    }

    public enum Gate {
        HOANNA_PORTAL("hoanna"),
        HOLOPAD("holopad"),
        CALAMITY_BEACON("calamity_beacon");

        private final String key;

        Gate(String key) {
            this.key = key;
        }

        public int required() {
            return switch (this) {
                case HOANNA_PORTAL -> testHoannaGate != null ? testHoannaGate : MatrixConfig.gateHoannaPortal();
                case HOLOPAD -> testHolopadGate != null ? testHolopadGate : MatrixConfig.gateHolopad();
                case CALAMITY_BEACON -> testCalamityGate != null ? testCalamityGate : MatrixConfig.gateCalamityBeacon();
            };
        }

        public String messageKey() {
            return "message." + EssentialCraft5.MODID + ".matrix_rank.gate." + key;
        }
    }

    public static boolean enabled() {
        return testEnabled != null ? testEnabled : MatrixConfig.enabled();
    }

    // 假玩家照阶算，它们是 0 阶，过不去
    public static boolean mayPass(@Nullable Player player, Gate gate) {
        if (player == null || !enabled()) {
            return true;
        }
        int required = gate.required();
        if (required <= 0 || player.isCreative() || player.isSpectator()) {
            return true;
        }
        return MatrixRanks.get(player) >= required;
    }

    // 进海纳尔的入口统一调它；出海纳尔、在海纳尔修门、换门不用调
    public static boolean mayEnterHoanna(@Nullable Player player) {
        return mayPass(player, Gate.HOANNA_PORTAL);
    }

    public static boolean blockAllEntries() {
        return testBlockAllEntries != null ? testBlockAllEntries : MatrixConfig.gateBlockAllEntries();
    }

    public static boolean blocksTravel(Entity entity, ResourceKey<Level> destination) {
        if (!(entity instanceof ServerPlayer player) || !ECProtection.isRealPlayer(player) || !ECHoanna.isHoanna(destination)
                || ECHoanna.isHoanna(player.level()) || !blockAllEntries()) {
            return false;
        }
        return !mayEnterHoanna(player);
    }

    public static boolean mayUseHolopad(@Nullable Player player) {
        return mayPass(player, Gate.HOLOPAD);
    }

    public static boolean mayUseCalamityBeacon(@Nullable Player player) {
        return mayPass(player, Gate.CALAMITY_BEACON);
    }

    public static MutableComponent gateMessage(Player player, Gate gate) {
        return Component.translatable(gate.messageKey(), rankName(gate.required()), rankName(MatrixRanks.get(player)))
                .withStyle(ChatFormatting.RED);
    }

    public static int get(@Nullable Player player) {
        return MatrixRanks.get(player);
    }

    // 关掉矩阵阶时已有的阶照给回报，所以不看开关
    public static boolean atLeast(@Nullable Player player, int rank) {
        return MatrixRanks.get(player) >= rank;
    }

    public static MutableComponent rankName(int rank) {
        int clamped = Math.max(0, Math.min(MAX, rank));
        return Component.translatable("matrix_rank." + EssentialCraft5.MODID + ".rank." + clamped);
    }

    public static MutableComponent title(int rank) {
        int clamped = Math.max(1, Math.min(MAX, rank));
        return Component.translatable("matrix_rank." + EssentialCraft5.MODID + ".title." + clamped);
    }

    // 不发进度、不发标题，由调用方做
    public static int set(Player player, int rank) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            return -1;
        }
        int before = data.getMatrixRank();
        data.setMatrixRank(rank);
        return before;
    }

    // 手册迁移补阶下限用：只往上补，不碰图谱
    public static void raiseTo(Player player, int rank) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data != null && data.getMatrixRank() < rank) {
            data.setMatrixRank(rank);
        }
    }

    // 指令设阶时用，免得手册首页还指着已经过了的阶；进度文件还没建就跳过
    public static int grantRankSteps(ServerPlayer player, int upTo) {
        int granted = 0;
        for (int rank = 1; rank <= Math.min(MAX, upTo); rank++) {
            ResourceLocation id = EssentialCraft5.id(RANK_STEP + rank);
            AdvancementHolder advancement = player.server.getAdvancements().get(id);
            if (advancement == null) {
                continue;
            }
            AdvancementProgress progress = player.getAdvancements().getOrStartProgress(advancement);
            if (progress.isDone()) {
                continue;
            }
            for (String criterion : progress.getRemainingCriteria()) {
                player.getAdvancements().award(advancement, criterion);
            }
            granted++;
        }
        return granted;
    }

    // 只给新加的矩阵损伤来源打折（试炼成功、虹吸、新怪的命中、矩阵之影），原有的来源不走这里；零阶原样返回
    public static long scaleNewDamage(int rank, long amount) {
        if (amount <= 0L || rank <= 0) {
            return amount;
        }
        double scaled = amount / (1D + MatrixConfig.tolerancePerRank() * Math.min(rank, MAX));
        if (rank >= STABILITY_RANK) {
            scaled *= MatrixConfig.stabilityMatrixDamageMultiplier();
        }
        return Math.max(0L, Math.round(scaled));
    }

    public record Condition(String kind, String key, int have, int need, boolean ok) {
    }

    public static boolean peaceful(@Nullable Level level) {
        if (testPeaceful != null) {
            return testPeaceful;
        }
        return level != null && level.getDifficulty() == Difficulty.PEACEFUL;
    }

    public static List<Condition> conditions(IPlayerData data, MatrixRankData.Entry entry, boolean peaceful) {
        List<Condition> out = new ArrayList<>();
        MatrixCodex.Counts counts = MatrixCodex.counts(data);
        for (MatrixCodex.Group group : MatrixCodex.Group.values()) {
            int need = entry.codex().required(group);
            if (need > 0) {
                int have = counts.get(group);
                out.add(new Condition("codex", group.key(), have, need, peaceful || have >= need));
            }
        }
        for (ResourceLocation id : entry.codex().include()) {
            boolean has = data.getMatrixCodex().contains(id.toString());
            out.add(new Condition("include", id.toString(), has ? 1 : 0, 1, peaceful || has));
        }
        if (entry.requiresAlignment()) {
            boolean aligned = data.getMatrixType() != 0;
            out.add(new Condition("alignment", "not_neutral", aligned ? 1 : 0, 1, aligned));
        }
        return out;
    }

    public static boolean codexSatisfied(IPlayerData data, MatrixRankData.Entry entry, boolean peaceful) {
        for (Condition condition : conditions(data, entry, peaceful)) {
            if (!condition.ok()) {
                return false;
            }
        }
        return true;
    }

    public static boolean codexSatisfied(Player player, MatrixRankData.Entry entry) {
        IPlayerData data = PlayerDataEvents.get(player);
        return data != null && codexSatisfied(data, entry, peaceful(player.level()));
    }

    public static boolean isRealPlayer(@Nullable Player player) {
        return player instanceof ServerPlayer && !(player instanceof FakePlayer);
    }

    // 只许在同一段同步代码里设、测，测完调 clearTestOverrides；测试不能用 ConfigValue.set 改真配置
    public static void setTestOverrides(@Nullable Boolean enabled, @Nullable Integer hoannaGate, @Nullable Integer holopadGate, @Nullable Integer calamityGate) {
        testEnabled = enabled;
        testHoannaGate = hoannaGate;
        testHolopadGate = holopadGate;
        testCalamityGate = calamityGate;
    }

    public static void setTestPeaceful(@Nullable Boolean peaceful) {
        testPeaceful = peaceful;
    }

    public static void setTestBlockAllEntries(@Nullable Boolean block) {
        testBlockAllEntries = block;
    }

    public static void clearTestOverrides() {
        setTestOverrides(null, null, null, null);
        testPeaceful = null;
        testBlockAllEntries = null;
    }

    public static String floorAction(int rank) {
        return EssentialCraft5.id(FLOOR_ACTION + rank).toString().toLowerCase(Locale.ROOT);
    }

    // 纯 NeoForge 下 teleportTo 换维度、changeDimension 都发 EntityTravelToDimensionEvent，别的模组的传送都会经过这里。
    // 只挡进、不挡出，不会把人困在海纳尔。
    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class MatrixRankGateEvents {

        private MatrixRankGateEvents() {
        }

        @SubscribeEvent
        public static void matrixRankTravelGate(EntityTravelToDimensionEvent event) {
            Entity entity = event.getEntity();
            if (entity.level().isClientSide || !blocksTravel(entity, event.getDimension())) {
                return;
            }
            event.setCanceled(true);
            if (entity instanceof ServerPlayer player) {
                player.displayClientMessage(gateMessage(player, Gate.HOANNA_PORTAL), true);
            }
        }
    }
}
