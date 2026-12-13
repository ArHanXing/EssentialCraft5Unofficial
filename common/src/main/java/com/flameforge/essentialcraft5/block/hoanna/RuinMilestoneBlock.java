package com.flameforge.essentialcraft5.block.hoanna;

import com.flameforge.essentialcraft5.hoanna.survey.SurveySearches;
import com.flameforge.essentialcraft5.item.HoannaSurveyMapItem;
import com.flameforge.essentialcraft5.item.InquisitoriumCoordinatesItem;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.flameforge.essentialcraft5.worldgen.hoanna.StructureForecast;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

// 地表的柱子由地物按注册名摆（3 格强化石 + 顶上这一格）。
// 找城镇走结构预测和全服预算，不加载区块。
// 挖掉只掉一块强化石：柱顶本身不给拿走，免得搬回主世界当路标。
public class RuinMilestoneBlock extends Block {

    public static final int RADIUS = 1024;
    public static final int SAMPLE_CAP = 16;
    public static final int COOLDOWN_TICKS = 40;
    private static final int PRUNE_SIZE = 256;

    public static final String MSG_HEADING = "message.essentialcraft5.ruin_milestone.heading";
    public static final String MSG_NOT_FOUND = "message.essentialcraft5.ruin_milestone.not_found";
    public static final String MSG_NOT_HOANNA = "message.essentialcraft5.ruin_milestone.not_hoanna";

    private record Use(UUID player, ResourceKey<Level> dimension, long pos) {
    }

    private static final Map<Use, Long> LAST_USE = new HashMap<>();

    public RuinMilestoneBlock(Properties properties) {
        super(properties);
    }

    @SuppressWarnings("deprecation")
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer serverPlayer) || !ECProtection.isRealPlayer(serverPlayer) || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }
        if (!tryUse(serverPlayer.getUUID(), serverLevel.dimension(), pos, serverLevel.getServer().getTickCount())) {
            return InteractionResult.CONSUME;
        }
        if (!ECHoanna.isHoanna(serverLevel)) {
            serverPlayer.displayClientMessage(Component.translatable(MSG_NOT_HOANNA), true);
            return InteractionResult.CONSUME;
        }
        startSearch(serverPlayer, serverLevel, pos);
        return InteractionResult.CONSUME;
    }

    public static boolean tryUse(UUID player, ResourceKey<Level> dimension, BlockPos pos, long now) {
        Use key = new Use(player, dimension, pos.asLong());
        Long last = LAST_USE.get(key);
        if (last != null && now - last >= 0 && now - last < COOLDOWN_TICKS) {
            return false;
        }
        if (LAST_USE.size() >= PRUNE_SIZE) {
            Iterator<Map.Entry<Use, Long>> it = LAST_USE.entrySet().iterator();
            while (it.hasNext()) {
                long age = now - it.next().getValue();
                if (age < 0 || age >= COOLDOWN_TICKS) {
                    it.remove();
                }
            }
        }
        LAST_USE.put(key, now);
        return true;
    }

    public static void clearCooldowns() {
        LAST_USE.clear();
    }

    // 每人同时只许一个搜索，勘测图和里程碑共用；已有在跑的返回 null
    @Nullable
    public static SurveySearches.Job startSearch(ServerPlayer player, ServerLevel level, BlockPos pos) {
        if (SurveySearches.busy(player.getUUID())) {
            player.displayClientMessage(Component.translatable(HoannaSurveyMapItem.MSG_SEARCHING), true);
            return null;
        }
        StructureForecast.World world = SurveySearches.world(level);
        HoannaSurveyMapItem.Kind town = HoannaSurveyMapItem.TOWN;
        List<StructureForecast.Target> targets = HoannaSurveyMapItem.targets(level, world, town);
        if (targets.isEmpty()) {
            player.displayClientMessage(Component.translatable(MSG_NOT_FOUND, RADIUS), true);
            return null;
        }
        BlockPos from = pos.immutable();
        return SurveySearches.start(player, level, world, targets, from, RADIUS, chunk -> false, SAMPLE_CAP,
                (who, result) -> who.displayClientMessage(line(from, result), true));
    }

    public static MutableComponent line(BlockPos from, Optional<BlockPos> result) {
        if (result.isEmpty()) {
            return Component.translatable(MSG_NOT_FOUND, RADIUS);
        }
        BlockPos to = result.get();
        double dx = to.getX() + 0.5D - (from.getX() + 0.5D);
        double dz = to.getZ() + 0.5D - (from.getZ() + 0.5D);
        int heading = InquisitoriumCoordinatesItem.heading(dx, dz);
        return Component.translatable(MSG_HEADING, Component.translatable(InquisitoriumCoordinatesItem.headingKey(heading)),
                Mth.floor(Math.sqrt(dx * dx + dz * dz))).withStyle(ChatFormatting.LIGHT_PURPLE);
    }
}
