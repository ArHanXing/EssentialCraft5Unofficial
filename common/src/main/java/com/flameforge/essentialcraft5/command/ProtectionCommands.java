package com.flameforge.essentialcraft5.command;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.UUID;

// 不改方块，但会以目标玩家的身份发一次破坏事件，日志插件会记下一条「破坏」，所以服务端日志另写一行谁以谁的身份查了哪一格。
// 查之前先清掉他的探测缓存（ECProtection#forget），看到的是现在的结论，代价是他的机器下次要重新探测。
// 机器那一行：主人在线用主人真身探测（刚查过，命中缓存），不在线时按 protection.require_owner_online 给「不确定」或「允许」
public final class ProtectionCommands {

    public static final String POS = "pos";

    /** 两行各自的探测预算（ECProtection 按调用方分每 tick 的新探测数），和别的机器、物品互不挤占 */
    private static final Object PLAYER_CALLER = new Object();
    private static final Object MACHINE_CALLER = new Object();

    private ProtectionCommands() {
    }

    public record Report(ECProtection.Verdict self, ECProtection.Verdict machine) {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> build(CommandBuildContext context) {
        return Commands.literal("protection_check")
                .then(Commands.argument(POS, BlockPosArgument.blockPos())
                        .executes(ctx -> check(ctx.getSource(), ECCommands.targets(ctx), BlockPosArgument.getLoadedBlockPos(ctx, POS))));
    }

    public static int check(CommandSourceStack source, Collection<ServerPlayer> targets, BlockPos pos) {
        ServerLevel level = source.getLevel();
        String where = level.dimension().location() + " " + pos.toShortString();
        int allowed = 0;
        for (ServerPlayer target : targets) {
            String name = target.getGameProfile().getName();
            EssentialCraft5.LOGGER.info("[权限] {} 以 {} 的身份查了 {}", source.getTextName(), name, where);
            Report report = inspect(level, target, pos);
            Component who = target.getDisplayName();
            source.sendSuccess(() -> Component.translatable("commands.essentialcraft5.protection_check.self",
                    who, where, verdict(report.self())), false);
            source.sendSuccess(() -> Component.translatable("commands.essentialcraft5.protection_check.machine",
                    who, verdict(report.machine())), false);
            if (report.self() == ECProtection.Verdict.ALLOW) {
                allowed++;
            }
        }
        return allowed;
    }

    // player 必须是真玩家
    public static Report inspect(ServerLevel level, ServerPlayer player, BlockPos pos) {
        ECProtection.forget(player.getUUID());
        ECProtection.Verdict self = ECProtection.check(player, level, pos, PLAYER_CALLER);
        return new Report(self, machineVerdict(level, player.getUUID(), pos));
    }

    // 没有机器，所以不查「没有主人」
    public static ECProtection.Verdict machineVerdict(ServerLevel level, UUID owner, BlockPos pos) {
        ServerPlayer online = ECProtection.onlinePlayer(level.getServer(), owner);
        if (online != null) {
            return ECProtection.check(online, level, pos, MACHINE_CALLER);
        }
        return ECProtection.Config.requireOwnerOnline() ? ECProtection.Verdict.UNKNOWN : ECProtection.Verdict.ALLOW;
    }

    private static Component verdict(ECProtection.Verdict verdict) {
        return Component.translatable("commands.essentialcraft5.protection_check." + switch (verdict) {
            case ALLOW -> "allow";
            case DENY -> "deny";
            case UNKNOWN -> "unknown";
        });
    }
}
