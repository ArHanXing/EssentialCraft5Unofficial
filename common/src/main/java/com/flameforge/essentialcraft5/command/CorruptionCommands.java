package com.flameforge.essentialcraft5.command;

import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.corruption.Afflictions;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECPentacle;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

// 后遗症不是药水效果，/effect clear 和牛奶都清不掉，卡住了用 afflictions clear；tier 可以往下改，不受「只升不降」限制。
// 只改玩家数据，不碰矩阵损伤；失败规则照原版 /effect，一个人都没改成时报错
public final class CorruptionCommands {

    public static final String EFFECT = "effect";
    public static final String TIER = "tier";

    private static final SimpleCommandExceptionType NO_DATA = new SimpleCommandExceptionType(
            Component.translatable("commands.essentialcraft5.no_player_data"));
    private static final DynamicCommandExceptionType UNKNOWN = new DynamicCommandExceptionType(
            id -> Component.translatable("commands.essentialcraft5.corruption.unknown", id));
    private static final SimpleCommandExceptionType ADD_FAILED = new SimpleCommandExceptionType(
            Component.translatable("commands.essentialcraft5.corruption.add.failed"));
    private static final SimpleCommandExceptionType REMOVE_FAILED = new SimpleCommandExceptionType(
            Component.translatable("commands.essentialcraft5.corruption.remove.failed"));
    private static final SimpleCommandExceptionType CLEAR_FAILED = new SimpleCommandExceptionType(
            Component.translatable("commands.essentialcraft5.corruption.clear.failed"));
    private static final SimpleCommandExceptionType AFFLICTIONS_CLEAR_FAILED = new SimpleCommandExceptionType(
            Component.translatable("commands.essentialcraft5.corruption.afflictions.clear.failed"));

    private static final SuggestionProvider<CommandSourceStack> EFFECT_IDS =
            (context, builder) -> SharedSuggestionProvider.suggest(CorruptionEffects.ids(), builder);

    private CorruptionCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> build(CommandBuildContext context) {
        return Commands.literal("corruption")
                .then(Commands.literal("list")
                        .executes(ctx -> list(ctx.getSource(), ECCommands.targets(ctx))))
                .then(Commands.literal("add")
                        .then(Commands.argument(EFFECT, StringArgumentType.word()).suggests(EFFECT_IDS)
                                .executes(ctx -> add(ctx.getSource(), ECCommands.targets(ctx), StringArgumentType.getString(ctx, EFFECT)))))
                .then(Commands.literal("remove")
                        .then(Commands.argument(EFFECT, StringArgumentType.word()).suggests(EFFECT_IDS)
                                .executes(ctx -> remove(ctx.getSource(), ECCommands.targets(ctx), StringArgumentType.getString(ctx, EFFECT)))))
                .then(Commands.literal("clear")
                        .executes(ctx -> clear(ctx.getSource(), ECCommands.targets(ctx))))
                .then(Commands.literal("afflictions")
                        .then(Commands.literal("clear")
                                .executes(ctx -> clearAfflictions(ctx.getSource(), ECCommands.targets(ctx)))))
                .then(Commands.literal("tier")
                        .executes(ctx -> getTier(ctx.getSource(), ECCommands.targets(ctx)))
                        .then(Commands.argument(TIER, IntegerArgumentType.integer(-1, ECPentacle.MAX_TIER))
                                .executes(ctx -> setTier(ctx.getSource(), ECCommands.targets(ctx), IntegerArgumentType.getInteger(ctx, TIER)))));
    }

    public static int list(CommandSourceStack source, Collection<? extends Player> targets) throws CommandSyntaxException {
        int count = 0;
        int last = 0;
        for (Player player : targets) {
            IPlayerData data = PlayerDataEvents.get(player);
            if (data == null) {
                continue;
            }
            List<String> ids = List.copyOf(data.getCorruptionEffects());
            if (ids.isEmpty()) {
                source.sendSuccess(() -> Component.translatable("commands.essentialcraft5.corruption.list.none", player.getDisplayName()), false);
            } else {
                source.sendSuccess(() -> Component.translatable("commands.essentialcraft5.corruption.list",
                        player.getDisplayName(), ids.size(), describe(ids)), false);
            }
            last = ids.size();
            count++;
        }
        if (count == 0) {
            throw NO_DATA.create();
        }
        return count == 1 ? last : count;
    }

    public static int add(CommandSourceStack source, Collection<? extends Player> targets, String id) throws CommandSyntaxException {
        CorruptionEffects.Effect effect = effect(id);
        List<Player> changed = modify(targets, data -> data.addCorruptionEffect(effect.id()));
        if (changed.isEmpty()) {
            throw ADD_FAILED.create();
        }
        feedback(source, changed,
                player -> Component.translatable("commands.essentialcraft5.corruption.add.success",
                        Component.translatable(effect.nameKey()), player.getDisplayName()),
                Component.translatable("commands.essentialcraft5.corruption.add.success.multiple",
                        Component.translatable(effect.nameKey()), changed.size()));
        return changed.size();
    }

    public static int remove(CommandSourceStack source, Collection<? extends Player> targets, String id) throws CommandSyntaxException {
        // 身上可能留着以后版本去掉了的 id：表里没有也照样能删
        CorruptionEffects.Effect effect = CorruptionEffects.byId(id);
        List<Player> changed = modify(targets, data -> data.removeCorruptionEffect(id));
        if (changed.isEmpty()) {
            if (effect == null) {
                throw UNKNOWN.create(id);
            }
            throw REMOVE_FAILED.create();
        }
        Component name = effect == null ? Component.literal(id) : Component.translatable(effect.nameKey());
        feedback(source, changed,
                player -> Component.translatable("commands.essentialcraft5.corruption.remove.success", name, player.getDisplayName()),
                Component.translatable("commands.essentialcraft5.corruption.remove.success.multiple", name, changed.size()));
        return changed.size();
    }

    public static int clear(CommandSourceStack source, Collection<? extends Player> targets) throws CommandSyntaxException {
        int[] removed = new int[1];
        List<Player> changed = modify(targets, data -> {
            int n = data.clearCorruptionEffects();
            removed[0] += n;
            return n > 0;
        });
        if (changed.isEmpty()) {
            throw CLEAR_FAILED.create();
        }
        int total = removed[0];
        feedback(source, changed,
                player -> Component.translatable("commands.essentialcraft5.corruption.clear.success", total, player.getDisplayName()),
                Component.translatable("commands.essentialcraft5.corruption.clear.success.multiple", total, changed.size()));
        return changed.size();
    }

    public static int clearAfflictions(CommandSourceStack source, Collection<? extends Player> targets) throws CommandSyntaxException {
        int[] removed = new int[1];
        List<Player> changed = new ArrayList<>();
        boolean any = false;
        for (Player player : targets) {
            if (PlayerDataEvents.get(player) == null) {
                continue;
            }
            any = true;
            int n = Afflictions.clear(player);
            if (n > 0) {
                removed[0] += n;
                changed.add(player);
            }
        }
        if (!any) {
            throw NO_DATA.create();
        }
        if (changed.isEmpty()) {
            throw AFFLICTIONS_CLEAR_FAILED.create();
        }
        int total = removed[0];
        feedback(source, changed,
                player -> Component.translatable("commands.essentialcraft5.corruption.afflictions.clear.success", total, player.getDisplayName()),
                Component.translatable("commands.essentialcraft5.corruption.afflictions.clear.success.multiple", total, changed.size()));
        return changed.size();
    }

    public static int getTier(CommandSourceStack source, Collection<? extends Player> targets) throws CommandSyntaxException {
        int count = 0;
        int last = 0;
        for (Player player : targets) {
            IPlayerData data = PlayerDataEvents.get(player);
            if (data == null) {
                continue;
            }
            int tier = data.getPentacleTier();
            source.sendSuccess(() -> tier < 0
                    ? Component.translatable("commands.essentialcraft5.corruption.tier.none", player.getDisplayName())
                    : Component.translatable("commands.essentialcraft5.corruption.tier.get", player.getDisplayName(), tier), false);
            last = tier;
            count++;
        }
        if (count == 0) {
            throw NO_DATA.create();
        }
        return count == 1 ? last : count;
    }

    public static int setTier(CommandSourceStack source, Collection<? extends Player> targets, int tier) throws CommandSyntaxException {
        List<Player> changed = modify(targets, data -> {
            data.setPentacleTier(tier);
            return true;
        });
        feedback(source, changed,
                player -> Component.translatable("commands.essentialcraft5.corruption.tier.set", player.getDisplayName(), tier),
                Component.translatable("commands.essentialcraft5.corruption.tier.set.multiple", changed.size(), tier));
        return changed.size();
    }

    private static CorruptionEffects.Effect effect(String id) throws CommandSyntaxException {
        CorruptionEffects.Effect effect = CorruptionEffects.byId(id);
        if (effect == null) {
            throw UNKNOWN.create(id);
        }
        return effect;
    }

    private static Component describe(List<String> ids) {
        List<Component> parts = new ArrayList<>(ids.size());
        for (String id : ids) {
            CorruptionEffects.Effect effect = CorruptionEffects.byId(id);
            parts.add(effect == null ? Component.literal(id)
                    : Component.translatable("commands.essentialcraft5.corruption.list.entry", Component.translatable(effect.nameKey()), id));
        }
        return ComponentUtils.formatList(parts, Component.translatable("commands.essentialcraft5.corruption.list.separator"));
    }

    private static List<Player> modify(Collection<? extends Player> targets, Predicate<IPlayerData> action) throws CommandSyntaxException {
        List<Player> changed = new ArrayList<>();
        boolean any = false;
        for (Player player : targets) {
            IPlayerData data = PlayerDataEvents.get(player);
            if (data != null) {
                any = true;
                if (action.test(data)) {
                    changed.add(player);
                }
            }
        }
        if (!any) {
            throw NO_DATA.create();
        }
        return changed;
    }

    /** 只改了一个人时说名字，多个时说人数（原版 /effect 的写法） */
    private static void feedback(CommandSourceStack source, List<Player> changed,
                                 Function<Player, MutableComponent> single, MutableComponent multiple) {
        if (changed.size() == 1) {
            Player player = changed.get(0);
            source.sendSuccess(() -> single.apply(player), true);
        } else {
            source.sendSuccess(() -> multiple, true);
        }
    }
}
