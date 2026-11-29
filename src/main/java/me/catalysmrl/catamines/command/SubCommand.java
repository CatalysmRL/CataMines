package me.catalysmrl.catamines.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.CustomArgumentType;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.mine.CataMine;
import me.catalysmrl.catamines.command.argument.MineTargetArgument;
import me.catalysmrl.catamines.command.target.CommandTarget;
import me.catalysmrl.catamines.command.target.MineTarget;
import me.catalysmrl.catamines.managers.ConfirmationManager;
import me.catalysmrl.catamines.utils.message.Message;
import me.catalysmrl.catamines.utils.undo.UndoManager;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
        this(plugin, name, "catamines." + name, usage, description, aliases);
    }

    protected SubCommand(CataMines plugin, String name, String permission, @Nullable Message usage,
            @Nullable Message description, String... aliases) {
        this.plugin = plugin;
        this.name = name;
        this.permission = permission;
        this.usage = usage;
        this.description = description;
        this.aliases = List.of(aliases);
    }

    /** Adds this command's arguments and executors to its literal node. */
    protected abstract void build(LiteralArgumentBuilder<CommandSourceStack> node);

    /** One node for the name and one per alias, so aliases behave exactly like the command. */
    public List<LiteralCommandNode<CommandSourceStack>> createNodes() {
        return Stream.concat(Stream.of(name), aliases.stream()).map(literal -> {
            LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal(literal)
                    .requires(source -> hasAccess(source.getSender()));
            build(node);
            return node.build();
        }).toList();
    }

    /** Whether the sender may use this command on at least one mine. */
    public boolean hasAccess(CommandSender sender) {
        return sender.hasPermission(permission) || plugin.getMineManager().getMines().stream()
                .anyMatch(mine -> sender.hasPermission(permission + "." + mine.getName()));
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

    // ---- Argument helpers ----

    /** A {@code target} argument; wildcards allowed. */
    protected RequiredArgumentBuilder<CommandSourceStack, CommandTarget> target(MineTargetArgument.Depth depth) {
        return argument(TARGET, new MineTargetArgument(plugin, this, depth, true));
    }

    /** A {@code target} argument naming exactly one mine (no wildcards, no regions). */
    protected RequiredArgumentBuilder<CommandSourceStack, CommandTarget> singleMine() {
        return argument(TARGET, new MineTargetArgument(plugin, this, MineTargetArgument.Depth.MINE, false));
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

    /** What an action did to its target's mine. Decides undo history and saving. */
    public enum Outcome {
        /** Nothing changed. */
        UNCHANGED,
        /** The mine changed and should be saved. */
        CHANGED,
        /** The mine changed but the action already persisted it (rename, delete). */
        PERSISTED
    }

    @FunctionalInterface
    public interface TargetAction {
        Outcome apply(CommandSender sender, MineTarget target) throws CommandSyntaxException;
    }

    /**
     * Runs {@code action} for every mine/region/composition the {@code target} argument resolves to.
     * Handles per-mine permissions, confirmation for global ({@code *}) targets, undo history and saving.
     */
    protected int forEachTarget(CommandContext<CommandSourceStack> ctx, TargetAction action)
            throws CommandSyntaxException {
        return forEachTarget(ctx, true, action);
    }

    /** @param undoable false for actions that never change a mine (teleport, reset), to skip snapshots */
    protected int forEachTarget(CommandContext<CommandSourceStack> ctx, boolean undoable, TargetAction action)
            throws CommandSyntaxException {
        CommandSender sender = sender(ctx);
        CommandTarget target = ctx.getArgument(TARGET, CommandTarget.class);
        String description = "/" + ctx.getInput();

        if (!target.isMultiple()) {
            MineTarget single = target.expand(plugin.getMineManager()).stream().findFirst()
                    .orElseThrow(() -> fail(sender, Message.INVALID_TARGET, target.raw()));
            if (!canUse(sender, single.getMine().getName()))
                throw fail(sender, Message.NO_PERMISSION);
            run(sender, List.of(single), undoable, action, description, true);
            return Command.SINGLE_SUCCESS;
        }

        if (target.isGlobal()) {
            if (!sender.hasPermission(ADMIN_PERMISSION))
                throw fail(sender, Message.NO_PERMISSION);
            List<MineTarget> preview = permitted(sender, target);
            if (preview.isEmpty())
                throw fail(sender, Message.NO_MINES);
            ConfirmationManager.request(sender, preview.size(),
                    () -> runMultiple(sender, target, undoable, action, description));
            return Command.SINGLE_SUCCESS;
        }

        runMultiple(sender, target, undoable, action, description);
        return Command.SINGLE_SUCCESS;
    }

    private List<MineTarget> permitted(CommandSender sender, CommandTarget target) {
        return target.expand(plugin.getMineManager()).stream()
                .filter(t -> canUse(sender, t.getMine().getName()))
                .toList();
    }

    private void runMultiple(CommandSender sender, CommandTarget target, boolean undoable, TargetAction action,
            String description) {
        // Re-resolved here: a confirmation may run a while after the command was typed.
        List<MineTarget> targets = permitted(sender, target);
        if (targets.isEmpty()) {
            Message.INVALID_TARGET.send(sender, target.raw());
            return;
        }
        try {
            run(sender, targets, undoable, action, description, false);
        } catch (CommandSyntaxException e) {
            CommandErrors.send(sender, e); // not reached: errors are reported per target below
        }
    }

    /**
     * @param rethrow true for a single target: errors propagate so Brigadier reports them. For multiple
     *                targets each failure is reported and the rest still run.
     */
    private void run(CommandSender sender, List<MineTarget> targets, boolean undoable, TargetAction action,
            String description, boolean rethrow) throws CommandSyntaxException {
        Map<String, CataMine> snapshots = undoable
                ? UndoManager.snapshot(targets.stream().map(MineTarget::getMine).toList())
                : Map.of();
        Map<String, CataMine> changed = new LinkedHashMap<>();
        Set<CataMine> toSave = new LinkedHashSet<>();

        try {
            for (MineTarget target : targets) {
                String mineName = target.getMine().getName(); // before the action, which may rename it
                Outcome outcome;
                try {
                    outcome = action.apply(sender, target);
                } catch (CommandSyntaxException e) {
                    if (rethrow)
                        throw e;
                    CommandErrors.send(sender, e);
                    continue;
                } catch (RuntimeException e) {
                    if (rethrow)
                        throw e;
                    plugin.getLogger().log(Level.SEVERE, "Failed to run " + description + " on " + target.toPath(), e);
                    Message.COMMAND_ERROR.send(sender, target.toPath());
                    continue;
                }
                if (outcome != Outcome.UNCHANGED && snapshots.containsKey(mineName))
                    changed.put(mineName, snapshots.get(mineName));
                if (outcome == Outcome.CHANGED)
                    toSave.add(target.getMine());
            }
        } finally {
            UndoManager.commit(sender, changed, description);
            for (CataMine mine : new ArrayList<>(toSave)) {
                try {
                    plugin.getMineManager().saveMine(mine);
                } catch (IOException e) {
                    plugin.getLogger().log(Level.SEVERE, "Could not save mine " + mine.getName(), e);
                    Message.MINE_SAVE_EXCEPTION.send(sender, mine.getName());
                }
            }
        }
    }
}
