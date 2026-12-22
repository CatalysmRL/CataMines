package me.catalysmrl.catamines.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.CustomArgumentType;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.argument.MineTargetArgument;
import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.utils.undo.UndoManager;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * A {@code /cm <name>} subcommand. Subclasses describe their arguments once in {@link #build}; Brigadier
 * derives parsing, validation and tab completion from that tree.
 * <p>
 * Permission: {@code catamines.<name>} for every mine, or {@code catamines.<name>.<mine>} for a single mine.
 */
public abstract class SubCommand {

    public static final String ADMIN_PERMISSION = "catamines.admin";
    public static final String TARGET = "target";

    protected final CataMines plugin;
    private final String name;
    private final String permission;
    private final @Nullable Message usage;
    private final @Nullable Message description;
    private final List<String> aliases;

    protected SubCommand(CataMines plugin, String name, @Nullable Message usage, @Nullable Message description,
            String... aliases) {
        this.plugin = plugin;
        this.name = name;
        this.permission = "catamines." + name;
        this.usage = usage;
        this.description = description;
        this.aliases = List.of(aliases);
    }

    /** Adds this command's arguments and executors to its literal node. */
    protected abstract void build(LiteralArgumentBuilder<CommandSourceStack> node);

    /** Shows how to use a command typed without its arguments (set by the help command). */
    private static @Nullable BiConsumer<CommandSender, SubCommand> incomplete;

    public static void onIncomplete(BiConsumer<CommandSender, SubCommand> handler) {
        incomplete = handler;
    }

    /** One node for the name and one per alias, so aliases behave exactly like the command. */
    public List<LiteralCommandNode<CommandSourceStack>> createNodes() {
        return Stream.concat(Stream.of(name), aliases.stream()).map(literal -> {
            LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal(literal)
                    .requires(source -> hasAccess(source.getSender()));
            build(node);
            if (node.getCommand() == null) {
                // Typed without its arguments: how to use it
                node.executes(ctx -> {
                    showUsage(ctx.getSource().getSender());
                    return Command.SINGLE_SUCCESS;
                });
            }
            return node.build();
        }).toList();
    }

    /** Shows how to use this command. */
    protected void showUsage(CommandSender sender) {
        if (incomplete != null)
            incomplete.accept(sender, this);
    }

    /** Whether the sender may use this command on at least one mine. */
    public boolean hasAccess(CommandSender sender) {
        return sender.hasPermission(permission) || registry().names().stream()
                .anyMatch(mine -> sender.hasPermission(permission + "." + mine));
    }

    public boolean canUse(CommandSender sender, String mineName) {
        return sender.hasPermission(permission) || sender.hasPermission(permission + "." + mineName);
    }

    public String getName() {
        return name;
    }

    public @Nullable Message getUsage() {
        return usage;
    }

    public @Nullable Message getDescription() {
        return description;
    }

    protected MineRegistry registry() {
        return plugin.getMineRegistry();
    }

    // ---- Argument helpers ----

    /** A {@code target} argument; wildcards allowed. */
    protected RequiredArgumentBuilder<CommandSourceStack, CommandTarget> target(MineTargetArgument.Kind kind) {
        return argument(TARGET, new MineTargetArgument(registry(), this, kind, true));
    }

    /** A {@code target} argument of {@code kind} without wildcards: exactly one mine, variant or region. */
    protected RequiredArgumentBuilder<CommandSourceStack, CommandTarget> single(MineTargetArgument.Kind kind) {
        return argument(TARGET, new MineTargetArgument(registry(), this, kind, false));
    }

    /** A {@code target} argument naming exactly one mine (no wildcards). */
    protected RequiredArgumentBuilder<CommandSourceStack, CommandTarget> singleMine() {
        return argument(TARGET, new MineTargetArgument(registry(), this, MineTargetArgument.Kind.MINE, false));
    }

    /** Like {@link Commands#argument}, but makes the client ask the server for custom suggestions. */
    protected static <T> RequiredArgumentBuilder<CommandSourceStack, T> argument(String name, ArgumentType<T> type) {
        RequiredArgumentBuilder<CommandSourceStack, T> builder = Commands.argument(name, type);
        if (type instanceof CustomArgumentType<?, ?>)
            builder.suggests(type::listSuggestions);
        return builder;
    }

    // ---- Execution helpers ----

    protected static CommandSender sender(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getSender();
    }

    protected static Player player(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        if (sender(ctx) instanceof Player player)
            return player;
        throw CommandErrors.create(sender(ctx), Message.ONLY_PLAYERS);
    }

    protected static CommandSyntaxException fail(CommandSender sender, Message message, Object... args) {
        return CommandErrors.create(sender, message, args);
    }

    /**
     * Suggests {@code current} (a mine's name, display name, ...) so it can be edited instead of typed again, while
     * what is typed so far still matches it.
     */
    protected static void suggestCurrent(SuggestionsBuilder builder, @Nullable String current) {
        if (current != null && current.toLowerCase(Locale.ROOT).startsWith(builder.getRemainingLowerCase()))
            builder.suggest(current);
    }

    /** The {@code target} argument while suggesting later arguments, or null if it isn't there. */
    protected static @Nullable CommandTarget typedTarget(CommandContext<CommandSourceStack> ctx) {
        try {
            return ctx.getArgument(TARGET, CommandTarget.class);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The single mine named by the {@code target} argument. */
    protected Mine mine(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandTarget target = ctx.getArgument(TARGET, CommandTarget.class);
        Mine mine = registry().get(target.mine()).orElseThrow(() -> fail(sender(ctx), Message.MINE_NOT_EXISTS));
        if (!canUse(sender(ctx), mine.name()))
            throw fail(sender(ctx), Message.NO_PERMISSION);
        return mine;
    }

    @FunctionalInterface
    public interface TargetAction {
        /**
         * @return the mine's new definition, or the same instance if nothing changed. Changes are saved and
         *         can be undone.
         */
        MineDefinition apply(CommandSender sender, Mine mine, CommandTarget target) throws CommandSyntaxException;
    }

    /**
     * Runs {@code action} for every mine the {@code target} argument covers. Handles per-mine permissions,
     * confirmation for {@code *}, saving changed definitions and undo history.
     */
    protected int forEachTarget(CommandContext<CommandSourceStack> ctx, TargetAction action)
            throws CommandSyntaxException {
        CommandSender sender = sender(ctx);
        CommandTarget target = ctx.getArgument(TARGET, CommandTarget.class);
        String description = "/" + ctx.getInput();

        if (!target.isGlobal()) {
            run(sender, List.of(mine(ctx)), target, action, description, true);
            return Command.SINGLE_SUCCESS;
        }

        if (!sender.hasPermission(ADMIN_PERMISSION))
            throw fail(sender, Message.NO_PERMISSION);
        List<Mine> preview = permitted(sender, target);
        if (preview.isEmpty())
            throw fail(sender, Message.NO_MINES);
        ConfirmationManager.request(sender, preview.size(), () -> {
            try {
                // Re-resolved: the confirmation may come a while after the command was typed.
                run(sender, permitted(sender, target), target, action, description, false);
            } catch (CommandSyntaxException e) {
                CommandErrors.send(sender, e); // not reached: errors are reported per mine
            }
        });
        return Command.SINGLE_SUCCESS;
    }

    private List<Mine> permitted(CommandSender sender, CommandTarget target) {
        return target.mines(registry()).stream().filter(mine -> canUse(sender, mine.name())).toList();
    }

    /**
     * @param rethrow true for a single mine: errors propagate so Brigadier reports them. For several mines each
     *                failure is reported and the rest still run.
     */
    private void run(CommandSender sender, List<Mine> mines, CommandTarget target, TargetAction action,
            String description, boolean rethrow) throws CommandSyntaxException {
        Map<String, @Nullable MineDefinition> before = new LinkedHashMap<>();
        try {
            for (Mine mine : mines) {
                MineDefinition old = mine.definition();
                MineDefinition updated;
                try {
                    updated = action.apply(sender, mine, target);
                } catch (CommandSyntaxException e) {
                    if (rethrow)
                        throw e;
                    CommandErrors.send(sender, e);
                    continue;
                } catch (RuntimeException e) {
                    if (rethrow)
                        throw e;
                    plugin.getLogger().log(Level.SEVERE, "Failed to run " + description + " on " + mine.name(), e);
                    Message.COMMAND_ERROR.send(sender, mine.name());
                    continue;
                }
                if (updated == old)
                    continue;
                try {
                    registry().update(mine, updated);
                    before.put(mine.name(), old);
                } catch (IOException e) {
                    plugin.getLogger().log(Level.SEVERE, "Could not save mine " + mine.name(), e);
                    Message.SAVE_FAILED.send(sender, mine.name());
                }
            }
        } finally {
            UndoManager.record(sender, before, description);
        }
    }
}
