package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.engine.rules.Expression;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.yaml.Durations;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.Variables;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.SortedSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * {@code /cm var set|add|delete|get|clear <variable> ...}: the variables rules use, for the console, other plugins or a
 * store. Last come the mine and/or player the value belongs to, as its scope needs:
 * <ul>
 *   <li>{@code /cm var set global.booster 1 for 1h}</li>
 *   <li>{@code /cm var set player.booster 0.5 for 30m Steve}</li>
 *   <li>{@code /cm var add mine.player.tokens 5 gold Steve}</li>
 * </ul>
 * Values are single words (numbers, names), so a value set here can't add arguments to a rule's command.
 */
public class VarCommand extends SubCommand {

    public VarCommand(CataMines plugin) {
        super(plugin, "var", Message.VAR_USAGE, Message.VAR_DESCRIPTION, "variable");
    }

    /** One value: the variable, and the mine and player it belongs to (when its scope needs them). */
    private record Where(Variables.Ref ref, @Nullable String mine, @Nullable UUID player, String label) {
    }

    private interface Action {
        void run(CommandContext<CommandSourceStack> ctx, CommandSender sender, Where where)
                throws CommandSyntaxException;
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        RequiredArgumentBuilder<CommandSourceStack, String> value = owners(
                argument("value", StringArgumentType.word()), this::set);
        value.then(Commands.literal("for").then(owners(argument("time", StringArgumentType.word())
                .suggests((ctx, b) -> suggest(b, "30m", "1h", "1d")), this::set)));
        node.then(Commands.literal("set").then(variable().then(value)))
                .then(Commands.literal("add").then(variable().then(
                        owners(argument("amount", DoubleArgumentType.doubleArg()), this::add))))
                .then(Commands.literal("delete").then(owners(variable(), this::delete)))
                .then(Commands.literal("get").then(owners(variable(), this::get)))
                .then(Commands.literal("clear").then(variable()
                        .executes(ctx -> clear(ctx, null))
                        .then(argument("mine", StringArgumentType.word())
                                .suggests((ctx, b) -> suggestOwners(b, true))
                                .executes(ctx -> clear(ctx, StringArgumentType.getString(ctx, "mine"))))));
    }

    private RequiredArgumentBuilder<CommandSourceStack, String> variable() {
        return argument("variable", StringArgumentType.word())
                .suggests((ctx, b) -> {
                    // Variables that have a value, the boosters of the default drop-multiplier, then the scopes
                    SortedSet<String> names = variables().names();
                    names.add("global.booster");
                    names.add("player.booster");
                    names.addAll(List.of("global.", "mine.", "player.", "mine.player."));
                    return suggest(b, names.toArray(String[]::new));
                });
    }

    /** {@code node} runs {@code action} as it is, with a mine or player after it, and with a mine and a player. */
    private <T extends ArgumentBuilder<CommandSourceStack, T>> T owners(T node, Action action) {
        return node.executes(ctx -> run(ctx, action))
                .then(argument("owner", StringArgumentType.word())
                        .suggests((ctx, b) -> suggestOwners(b, true))
                        .executes(ctx -> run(ctx, action))
                        .then(argument("player", StringArgumentType.word())
                                .suggests((ctx, b) -> suggestOwners(b, false))
                                .executes(ctx -> run(ctx, action))));
    }

    private int run(CommandContext<CommandSourceStack> ctx, Action action) throws CommandSyntaxException {
        CommandSender sender = sender(ctx);
        action.run(ctx, sender, where(ctx, sender));
        return Command.SINGLE_SUCCESS;
    }

    // ---- Actions ----

    private void set(CommandContext<CommandSourceStack> ctx, CommandSender sender, Where where)
            throws CommandSyntaxException {
        String value = StringArgumentType.getString(ctx, "value");
        String time = optional(ctx, "time");
        Duration lasting = null;
        if (time != null) {
            lasting = Durations.parse(time).filter(d -> !d.isZero()).orElse(null);
            if (lasting == null)
                throw fail(sender, Message.VAR_BAD_TIME, time);
        }
        variables().setFor(where.ref(), where.mine(), where.player(), value, lasting);
        if (lasting == null)
            Message.VAR_SET.send(sender, where.label(), value);
        else
            Message.VAR_SET_FOR.send(sender, where.label(), value, Durations.format(lasting));
    }

    private void add(CommandContext<CommandSourceStack> ctx, CommandSender sender, Where where)
            throws CommandSyntaxException {
        double amount = DoubleArgumentType.getDouble(ctx, "amount");
        String old = variables().get(where.ref(), where.mine(), where.player());
        Object current = Expression.value(old == null ? "0" : old);
        if (!(current instanceof Double number))
            throw fail(sender, Message.VAR_NOT_A_NUMBER, where.label(), old);
        String value = Expression.format(number + amount);
        variables().set(where.ref(), where.mine(), where.player(), value);
        Message.VAR_SET.send(sender, where.label(), value);
    }

    private void delete(CommandContext<CommandSourceStack> ctx, CommandSender sender, Where where) {
        variables().set(where.ref(), where.mine(), where.player(), null);
        Message.VAR_DELETED.send(sender, where.label());
    }

    /** Removes a variable for every mine and player (or every player of one mine). */
    private int clear(CommandContext<CommandSourceStack> ctx, @Nullable String mineName)
            throws CommandSyntaxException {
        CommandSender sender = sender(ctx);
        Variables.Ref ref;
        try {
            ref = Variables.parse(StringArgumentType.getString(ctx, "variable"));
        } catch (IllegalArgumentException e) {
            throw fail(sender, Message.VAR_INVALID, e.getMessage());
        }
        String mine = null;
        if (mineName != null) {
            if (!ref.scope().perMine())
                throw fail(sender, Message.VAR_TOO_MANY, ref);
            mine = registry().get(mineName).map(Mine::name).orElse(null);
            if (mine == null)
                throw fail(sender, Message.MINE_NOT_EXISTS);
            if (!canUse(sender, mine))
                throw fail(sender, Message.NO_PERMISSION);
        }
        int removed = variables().clear(ref, mine);
        Message.VAR_CLEARED.send(sender, mine == null ? ref.toString() : ref + " (" + mine + ")", removed);
        return Command.SINGLE_SUCCESS;
    }

    private void get(CommandContext<CommandSourceStack> ctx, CommandSender sender, Where where) {
        String value = variables().get(where.ref(), where.mine(), where.player());
        Duration left = variables().timeLeft(where.ref(), where.mine(), where.player());
        if (value == null)
            Message.VAR_NOT_SET.send(sender, where.label());
        else if (left == null)
            Message.VAR_VALUE.send(sender, where.label(), value);
        else
            Message.VAR_VALUE_FOR.send(sender, where.label(), value,
                    Durations.format(Duration.ofSeconds(Math.max(1, left.toSeconds()))));
    }

    // ---- Helpers ----

    /** The variable and its owners from the arguments, checked against its scope. */
    private Where where(CommandContext<CommandSourceStack> ctx, CommandSender sender) throws CommandSyntaxException {
        String written = StringArgumentType.getString(ctx, "variable");
        Variables.Ref ref;
        try {
            ref = Variables.parse(written);
        } catch (IllegalArgumentException e) {
            throw fail(sender, Message.VAR_INVALID, e.getMessage());
        }
        String owner = optional(ctx, "owner");
        String playerName = optional(ctx, "player");
        Variables.Scope scope = ref.scope();
        int needed = (scope.perMine() ? 1 : 0) + (scope.perPlayer() ? 1 : 0);
        int given = owner == null ? 0 : playerName == null ? 1 : 2;
        if (given < needed)
            throw fail(sender, scope == Variables.Scope.MINE ? Message.VAR_NEEDS_MINE
                    : scope == Variables.Scope.PLAYER ? Message.VAR_NEEDS_PLAYER : Message.VAR_NEEDS_BOTH, ref);
        if (given > needed)
            throw fail(sender, Message.VAR_TOO_MANY, ref);

        String mine = null;
        if (scope.perMine()) {
            mine = registry().get(owner).map(Mine::name).orElse(null);
            if (mine == null)
                throw fail(sender, Message.MINE_NOT_EXISTS);
            if (!canUse(sender, mine))
                throw fail(sender, Message.NO_PERMISSION);
        }
        UUID player = null;
        String name = null;
        if (scope.perPlayer()) {
            name = scope == Variables.Scope.PLAYER ? owner : playerName;
            OfflinePlayer found = Bukkit.getPlayerExact(name);
            if (found == null)
                found = Bukkit.getOfflinePlayerIfCached(name);
            if (found == null)
                throw fail(sender, Message.VAR_UNKNOWN_PLAYER, name);
            player = found.getUniqueId();
            if (found.getName() != null)
                name = found.getName();
        }
        String label = ref + (mine == null && name == null ? ""
                : " (" + (mine == null ? name : name == null ? mine : mine + ", " + name) + ")");
        return new Where(ref, mine, player, label);
    }

    private static @Nullable String optional(CommandContext<CommandSourceStack> ctx, String name) {
        try {
            return StringArgumentType.getString(ctx, name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private Variables variables() {
        return plugin.getVariables();
    }

    private static CompletableFuture<Suggestions> suggest(SuggestionsBuilder builder, String... options) {
        String partial = builder.getRemainingLowerCase();
        for (String option : options)
            if (option.startsWith(partial))
                builder.suggest(option);
        return builder.buildFuture();
    }

    private CompletableFuture<Suggestions> suggestOwners(SuggestionsBuilder builder, boolean mines) {
        String partial = builder.getRemainingLowerCase();
        if (mines)
            registry().names().stream().filter(n -> n.startsWith(partial)).forEach(builder::suggest);
        for (Player p : Bukkit.getOnlinePlayers())
            if (p.getName().toLowerCase(Locale.ROOT).startsWith(partial))
                builder.suggest(p.getName());
        return builder.buildFuture();
    }
}
