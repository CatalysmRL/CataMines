package me.catalysmrl.catamines.runtime;

import org.jetbrains.annotations.Nullable;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * Variables that rules set and read, saved in {@code data/variables.yml}. Four scopes:
 * <ul>
 * <li>{@code global.x}: one value for the whole server</li>
 * <li>{@code mine.x}: one value per mine</li>
 * <li>{@code player.x}: one value per player, the same in every mine</li>
 * <li>{@code mine.player.x}: one value per player in each mine</li>
 * </ul>
 * Values are text; numbers are written without {@code .0}. Changes are saved by {@link #saveIfChanged()}.
 * A value can end after a while ({@link #setFor}); it's gone the first time it's read after that.
 */
public final class Variables {

    public enum Scope {
        GLOBAL("global"), MINE("mine"), PLAYER("player"), MINE_PLAYER("mine.player");

        public final String prefix;

        Scope(String prefix) {
            this.prefix = prefix;
        }

        /** Whether a value belongs to a player. */
        public boolean perPlayer() {
            return this == PLAYER || this == MINE_PLAYER;
        }

        public boolean perMine() {
            return this == MINE || this == MINE_PLAYER;
        }
    }

    /** A variable as written in a rule: {@code mine.player.blocks}. */
    public record Ref(Scope scope, String name) {
        @Override
        public String toString() {
            return scope.prefix + "." + name;
        }
    }

    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]+");

    /**
     * @return the variable {@code written} refers to
     * @throws IllegalArgumentException with a short message if it isn't one
     */
    public static Ref parse(String written) {
        String s = written.trim().toLowerCase(Locale.ROOT);
        for (Scope scope : new Scope[] { Scope.MINE_PLAYER, Scope.GLOBAL, Scope.MINE, Scope.PLAYER }) {
            if (s.startsWith(scope.prefix + ".")) {
                String name = s.substring(scope.prefix.length() + 1);
                if (!NAME.matcher(name).matches())
                    throw new IllegalArgumentException("'" + written + "': variable names may only use a-z, 0-9, _ and -");
                return new Ref(scope, name);
            }
        }
        throw new IllegalArgumentException("'" + written
                + "' needs a scope: global.<name>, mine.<name>, player.<name> or mine.player.<name>");
    }

    private final Path file;
    private final Map<String, String> global = new HashMap<>();
    private final Map<String, Map<String, String>> mines = new HashMap<>();
    private final Map<UUID, Map<String, String>> players = new HashMap<>();
    private final Map<String, Map<UUID, Map<String, String>>> minePlayers = new HashMap<>();
    /** When values set with {@link #setFor} end, in epoch millis. */
    private final Map<Slot, Long> expiries = new HashMap<>();
    private LongSupplier clock = System::currentTimeMillis;
    private boolean changed;

    public Variables(Path file) {
        this.file = file;
    }

    /** Where one value lives. */
    private record Slot(Ref ref, @Nullable String mine, @Nullable UUID player) {
        static Slot of(Ref ref, @Nullable String mine, @Nullable UUID player) {
            return new Slot(ref, ref.scope().perMine() ? mine : null, ref.scope().perPlayer() ? player : null);
        }
    }

    /** For tests. */
    void clock(LongSupplier clock) {
        this.clock = clock;
    }

    /**
     * @param mine   the mine, for {@code mine.} scopes
     * @param player the player, for player scopes
     * @return the value, or null if it isn't set (or a needed mine/player is missing)
     */
    public synchronized @Nullable String get(Ref ref, @Nullable String mine, @Nullable UUID player) {
        expireIfDue(Slot.of(ref, mine, player));
        Map<String, String> values = values(ref.scope(), mine, player, false);
        return values == null ? null : values.get(ref.name());
    }

    /** Sets a value; null removes it. Does nothing if a needed mine/player is missing. */
    public synchronized void set(Ref ref, @Nullable String mine, @Nullable UUID player, @Nullable String value) {
        Map<String, String> values = values(ref.scope(), mine, player, value != null);
        if (values == null)
            return;
        String old = value == null ? values.remove(ref.name()) : values.put(ref.name(), value);
        if (!Objects.equals(old, value)) {
            changed = true;
            if (value == null)
                cleanUp(ref.scope(), mine, player);
        }
        if (value == null)
            changed |= expiries.remove(Slot.of(ref, mine, player)) != null;
    }

    /**
     * Sets a value that ends after {@code lasting} (null: never, removing an end it had). Plain {@link #set} keeps
     * the end, so rules can change a value without making it last forever.
     */
    public synchronized void setFor(Ref ref, @Nullable String mine, @Nullable UUID player, String value,
            @Nullable Duration lasting) {
        if (values(ref.scope(), mine, player, true) == null)
            return;
        set(ref, mine, player, value);
        Slot slot = Slot.of(ref, mine, player);
        if (lasting == null) {
            changed |= expiries.remove(slot) != null;
        } else {
            expiries.put(slot, clock.getAsLong() + lasting.toMillis());
            changed = true;
        }
    }

    /** How long until the value ends, or null if it doesn't (or isn't set). */
    public synchronized @Nullable Duration timeLeft(Ref ref, @Nullable String mine, @Nullable UUID player) {
        Slot slot = Slot.of(ref, mine, player);
        expireIfDue(slot);
        Long end = expiries.get(slot);
        return end == null ? null : Duration.ofMillis(Math.max(0, end - clock.getAsLong()));
    }

    private void expireIfDue(Slot slot) {
        Long end = expiries.get(slot);
        if (end != null && end <= clock.getAsLong())
            set(slot.ref(), slot.mine(), slot.player(), null);
    }

    /** Every variable that has a value somewhere, like {@code mine.player.blocks}. */
    public synchronized SortedSet<String> names() {
        SortedSet<String> names = new TreeSet<>();
        global.keySet().forEach(n -> names.add(Scope.GLOBAL.prefix + "." + n));
        mines.values().forEach(v -> v.keySet().forEach(n -> names.add(Scope.MINE.prefix + "." + n)));
        players.values().forEach(v -> v.keySet().forEach(n -> names.add(Scope.PLAYER.prefix + "." + n)));
        minePlayers.values().forEach(byPlayer -> byPlayer.values().forEach(
                v -> v.keySet().forEach(n -> names.add(Scope.MINE_PLAYER.prefix + "." + n))));
        return names;
    }

    /** Removes every value whose time is up. */
    public synchronized void expire() {
        for (Slot slot : List.copyOf(expiries.keySet()))
            expireIfDue(slot);
    }

    /** Removes a player variable for every player (of {@code mine}, for {@code mine.player.}). */
    public synchronized void clearAllPlayers(Ref ref, @Nullable String mine) {
        Map<UUID, Map<String, String>> byPlayer = ref.scope() == Scope.PLAYER ? players
                : mine == null ? null : minePlayers.get(mine);
        if (byPlayer == null)
            return;
        for (Map<String, String> values : byPlayer.values())
            changed |= values.remove(ref.name()) != null;
        byPlayer.values().removeIf(Map::isEmpty);
        if (byPlayer.isEmpty() && ref.scope() == Scope.MINE_PLAYER)
            minePlayers.remove(mine);
        changed |= expiries.keySet().removeIf(s -> s.ref().equals(ref)
                && (ref.scope() == Scope.PLAYER || Objects.equals(s.mine(), mine)));
    }

    /**
     * Removes a variable everywhere: every mine and every player that has it.
     *
     * @param mine only this mine's values (for {@code mine.} scopes), or null for all mines
     * @return how many values were removed
     */
    public synchronized int clear(Ref ref, @Nullable String mine) {
        int removed = 0;
        switch (ref.scope()) {
            case GLOBAL -> removed += global.remove(ref.name()) != null ? 1 : 0;
            case MINE -> {
                for (Map.Entry<String, Map<String, String>> entry : mines.entrySet())
                    if (mine == null || entry.getKey().equals(mine))
                        removed += entry.getValue().remove(ref.name()) != null ? 1 : 0;
            }
            case PLAYER -> {
                for (Map<String, String> values : players.values())
                    removed += values.remove(ref.name()) != null ? 1 : 0;
            }
            case MINE_PLAYER -> {
                for (Map.Entry<String, Map<UUID, Map<String, String>>> entry : minePlayers.entrySet())
                    if (mine == null || entry.getKey().equals(mine))
                        for (Map<String, String> values : entry.getValue().values())
                            removed += values.remove(ref.name()) != null ? 1 : 0;
                minePlayers.values().forEach(byPlayer -> byPlayer.values().removeIf(Map::isEmpty));
            }
        }
        mines.values().removeIf(Map::isEmpty);
        players.values().removeIf(Map::isEmpty);
        minePlayers.values().removeIf(Map::isEmpty);
        changed |= removed > 0;
        changed |= expiries.keySet().removeIf(s -> s.ref().equals(ref) && (mine == null || mine.equals(s.mine())));
        return removed;
    }

    /** Moves a mine's variables to its new name. */
    public synchronized void renameMine(String from, String to) {
        Map<String, String> values = mines.remove(from);
        if (values != null)
            mines.put(to, values);
        Map<UUID, Map<String, String>> byPlayer = minePlayers.remove(from);
        if (byPlayer != null)
            minePlayers.put(to, byPlayer);
        changed |= values != null || byPlayer != null;
        for (Slot slot : List.copyOf(expiries.keySet()))
            if (from.equals(slot.mine()))
                expiries.put(new Slot(slot.ref(), to, slot.player()), expiries.remove(slot));
    }

    public synchronized void deleteMine(String mine) {
        changed |= mines.remove(mine) != null | minePlayers.remove(mine) != null;
        expiries.keySet().removeIf(s -> mine.equals(s.mine()));
    }

    private @Nullable Map<String, String> values(Scope scope, @Nullable String mine, @Nullable UUID player,
            boolean create) {
        if (scope.perMine() && mine == null || scope.perPlayer() && player == null)
            return null;
        return switch (scope) {
            case GLOBAL -> global;
            case MINE -> create ? mines.computeIfAbsent(mine, k -> new HashMap<>()) : mines.get(mine);
            case PLAYER -> create ? players.computeIfAbsent(player, k -> new HashMap<>()) : players.get(player);
            case MINE_PLAYER -> {
                Map<UUID, Map<String, String>> byPlayer = create
                        ? minePlayers.computeIfAbsent(mine, k -> new HashMap<>()) : minePlayers.get(mine);
                yield byPlayer == null ? null
                        : create ? byPlayer.computeIfAbsent(player, k -> new HashMap<>()) : byPlayer.get(player);
            }
        };
    }

    /** Drops maps that became empty, so the file doesn't fill up with empty entries. */
    private void cleanUp(Scope scope, @Nullable String mine, @Nullable UUID player) {
        switch (scope) {
            case MINE -> mines.values().removeIf(Map::isEmpty);
            case PLAYER -> players.values().removeIf(Map::isEmpty);
            case MINE_PLAYER -> {
                Map<UUID, Map<String, String>> byPlayer = minePlayers.get(mine);
                if (byPlayer != null) {
                    byPlayer.values().removeIf(Map::isEmpty);
                    if (byPlayer.isEmpty())
                        minePlayers.remove(mine);
                }
            }
            default -> {
            }
        }
    }

    // ---- File ----

    public synchronized void load() throws IOException {
        global.clear();
        mines.clear();
        players.clear();
        minePlayers.clear();
        expiries.clear();
        changed = false;
        if (!Files.exists(file))
            return;
        read(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** Writes the file if anything changed since the last save. */
    public synchronized void saveIfChanged() throws IOException {
        String yaml;
        synchronized (this) {
            expire();
            if (!changed)
                return;
            yaml = write();
            changed = false;
        }
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, yaml, StandardCharsets.UTF_8);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    synchronized String write() {
        Map<String, Object> root = new LinkedHashMap<>();
        if (!global.isEmpty())
            root.put("global", new TreeMap<>(global));
        Map<String, Object> mineSection = new TreeMap<>();
        for (Map.Entry<String, Map<String, String>> e : mines.entrySet())
            ((Map<String, Object>) mineSection.computeIfAbsent(e.getKey(), k -> new LinkedHashMap<>()))
                    .put("variables", new TreeMap<>(e.getValue()));
        for (Map.Entry<String, Map<UUID, Map<String, String>>> e : minePlayers.entrySet())
            ((Map<String, Object>) mineSection.computeIfAbsent(e.getKey(), k -> new LinkedHashMap<>()))
                    .put("players", byPlayer(e.getValue()));
        if (!mineSection.isEmpty())
            root.put("mines", mineSection);
        if (!players.isEmpty())
            root.put("players", byPlayer(players));
        if (!expiries.isEmpty()) {
            List<Map<String, Object>> ends = new ArrayList<>();
            expiries.forEach((slot, end) -> {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("variable", slot.ref().toString());
                if (slot.mine() != null)
                    entry.put("mine", slot.mine());
                if (slot.player() != null)
                    entry.put("player", slot.player().toString());
                entry.put("ends", end);
                ends.add(entry);
            });
            ends.sort(Comparator.comparing(Object::toString));
            root.put("ends", ends);
        }
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        return "# Variables set by mine rules. Managed by the plugin.\n" + new Yaml(options).dump(root);
    }

    private static Map<String, Object> byPlayer(Map<UUID, Map<String, String>> values) {
        Map<String, Object> out = new TreeMap<>();
        values.forEach((uuid, map) -> out.put(uuid.toString(), new TreeMap<>(map)));
        return out;
    }

    synchronized void read(String yaml) {
        Object root;
        try {
            root = new Yaml(new SafeConstructor(new LoaderOptions())).load(yaml);
        } catch (RuntimeException e) {
            return;
        }
        if (!(root instanceof Map<?, ?> map))
            return;
        readValues(map.get("global"), global);
        if (map.get("mines") instanceof Map<?, ?> mineSection) {
            mineSection.forEach((mine, section) -> {
                if (!(section instanceof Map<?, ?> s))
                    return;
                Map<String, String> values = new HashMap<>();
                readValues(s.get("variables"), values);
                if (!values.isEmpty())
                    mines.put(String.valueOf(mine), values);
                Map<UUID, Map<String, String>> byPlayer = new HashMap<>();
                readPlayers(s.get("players"), byPlayer);
                if (!byPlayer.isEmpty())
                    minePlayers.put(String.valueOf(mine), byPlayer);
            });
        }
        readPlayers(map.get("players"), players);
        if (map.get("ends") instanceof List<?> ends)
            for (Object e : ends) {
                if (!(e instanceof Map<?, ?> entry) || !(entry.get("ends") instanceof Number end))
                    continue;
                try {
                    Ref ref = parse(String.valueOf(entry.get("variable")));
                    Object player = entry.get("player");
                    expiries.put(Slot.of(ref, entry.get("mine") == null ? null : String.valueOf(entry.get("mine")),
                            player == null ? null : UUID.fromString(String.valueOf(player))), end.longValue());
                } catch (IllegalArgumentException ignored) {
                    // broken entry: the value just stays
                }
            }
    }

    private static void readPlayers(@Nullable Object section, Map<UUID, Map<String, String>> into) {
        if (!(section instanceof Map<?, ?> map))
            return;
        map.forEach((key, value) -> {
            try {
                Map<String, String> values = new HashMap<>();
                readValues(value, values);
                if (!values.isEmpty())
                    into.put(UUID.fromString(String.valueOf(key)), values);
            } catch (IllegalArgumentException ignored) {
                // not a UUID: skip
            }
        });
    }

    private static void readValues(@Nullable Object section, Map<String, String> into) {
        if (section instanceof Map<?, ?> map)
            map.forEach((key, value) -> {
                if (value != null)
                    into.put(String.valueOf(key), String.valueOf(value));
            });
    }
}
