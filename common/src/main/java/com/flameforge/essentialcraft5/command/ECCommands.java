package com.flameforge.essentialcraft5.command;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

// 原作是 5 条各自独立的指令（权限 3 或默认 4），统一收进 /ec5、权限 2、不留旧名别名。
// 别的模块挂子命令：在自己注册类的 init() 里调 addSubcommand / addPlayerSubcommand，之后每次服务器启动、/reload 重建指令树时都会用上。
// 同名字面量会被 Brigadier 合并，也能往已有的节点下加；权限已经在根上判过（2 级），子命令要更高权限时自己再加 requires。
// 反馈文字的键放 commands.essentialcraft5.*
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ECCommands {

    public static final String ROOT = "ec5";
    /** 整棵指令树要的权限等级（原版 2 = 命令方块、/give 那一级；原作是 3） */
    public static final int PERMISSION_LEVEL = 2;
    public static final String TARGETS = "targets";

    @FunctionalInterface
    public interface Subcommand {
        ArgumentBuilder<CommandSourceStack, ?> build(CommandBuildContext context);
    }

    // mod 构造期各模块并行调 init()，所以用线程安全的列表
    private static final List<Subcommand> ROOT_SUBCOMMANDS = new CopyOnWriteArrayList<>();
    private static final List<Subcommand> PLAYER_SUBCOMMANDS = new CopyOnWriteArrayList<>();

    private ECCommands() {
    }

    // 只在模块 init() 里调一次
    public static void addSubcommand(Subcommand subcommand) {
        ROOT_SUBCOMMANDS.add(subcommand);
    }

    // 只在模块 init() 里调一次
    public static void addPlayerSubcommand(Subcommand subcommand) {
        PLAYER_SUBCOMMANDS.add(subcommand);
    }

    public static Collection<ServerPlayer> targets(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return EntityArgument.getPlayers(context, TARGETS);
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(build(event.getBuildContext()));
    }

    public static LiteralArgumentBuilder<CommandSourceStack> build(CommandBuildContext context) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(ROOT)
                .requires(source -> source.hasPermission(PERMISSION_LEVEL));
        root.then(MRUCUCommands.build());

        RequiredArgumentBuilder<CommandSourceStack, EntitySelector> targets = Commands.argument(TARGETS, EntityArgument.players());
        PlayerCommands.addTo(targets);
        targets.then(ProtectionCommands.build(context));
        for (Subcommand subcommand : PLAYER_SUBCOMMANDS) {
            targets.then(subcommand.build(context));
        }
        root.then(Commands.literal("player").then(targets));

        for (Subcommand subcommand : ROOT_SUBCOMMANDS) {
            root.then(subcommand.build(context));
        }
        return root;
    }
}
