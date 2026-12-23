package me.catalysmrl.catamines.utils.undo;

import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Per-sender undo/redo history. An entry remembers how the affected mines looked before a change: their old
 * definition, or {@code null} if the mine didn't exist (so undoing a create deletes it). Definitions are
 * immutable, so no copying is needed.
 */
public final class UndoManager {

    private static final int MAX_HISTORY = 20;
    private static final UUID CONSOLE = new UUID(0, 0);

    private static final Map<UUID, Deque<Entry>> undo = new HashMap<>();
    private static final Map<UUID, Deque<Entry>> redo = new HashMap<>();

    private record Entry(Map<String, @Nullable MineDefinition> before, String description) {
    }

    public record Result(int restored, String description) {
    }

    private UndoManager() {
    }

    /** @param before mine name → definition before the change, or null if it didn't exist */
    public static void record(CommandSender sender, Map<String, @Nullable MineDefinition> before, String description) {
        if (before.isEmpty())
            return;
        Deque<Entry> history = undo.computeIfAbsent(id(sender), k -> new ArrayDeque<>());
        history.addLast(new Entry(new LinkedHashMap<>(before), description));
        while (history.size() > MAX_HISTORY)
            history.removeFirst();
        redo.remove(id(sender));
    }

    public static @Nullable Result undo(CommandSender sender, MineRegistry registry) throws IOException {
        return move(undo, redo, sender, registry);
    }

    public static @Nullable Result redo(CommandSender sender, MineRegistry registry) throws IOException {
        return move(redo, undo, sender, registry);
    }

    /** Restores the newest entry of {@code from} and records the current state in {@code to}. */
    private static @Nullable Result move(Map<UUID, Deque<Entry>> from, Map<UUID, Deque<Entry>> to,
            CommandSender sender, MineRegistry registry) throws IOException {
        Deque<Entry> history = from.get(id(sender));
        if (history == null || history.isEmpty())
            return null;
        Entry entry = history.removeLast();

        Map<String, @Nullable MineDefinition> current = new LinkedHashMap<>();
        for (String name : entry.before().keySet())
            current.put(name, registry.get(name).map(Mine::definition).orElse(null));

        for (Map.Entry<String, @Nullable MineDefinition> restore : entry.before().entrySet()) {
            MineDefinition definition = restore.getValue();
            if (definition == null) {
                var mine = registry.get(restore.getKey());
                if (mine.isPresent())
                    registry.delete(mine.get());
            } else {
                registry.put(definition);
            }
        }

        to.computeIfAbsent(id(sender), k -> new ArrayDeque<>()).addLast(new Entry(current, entry.description()));
        return new Result(entry.before().size(), entry.description());
    }

    private static UUID id(CommandSender sender) {
        return sender instanceof Player player ? player.getUniqueId() : CONSOLE;
    }
}
