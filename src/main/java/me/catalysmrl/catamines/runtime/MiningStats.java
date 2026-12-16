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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** Blocks mined per player, in total and per mine. Stored in {@code stats.yml}. Thread-safe. */
public final class MiningStats {

    /** One player's place in a top list. */
    public record Entry(UUID player, String name, long blocks) {
    }

    private static final class Player {
        String name;
        long total;
        final Map<String, Long> mines = new HashMap<>();

        Player(String name) {
            this.name = name;
        }
    }

    /** How long a top list is kept before it is sorted again. */
    private static final long TOP_MILLIS = 10_000;

    private final Path file;
    private final Map<UUID, Player> players = new HashMap<>();
    private final Map<String, Top> tops = new HashMap<>();
    private boolean changed;

    private record Top(long made, List<Entry> entries) {
    }

    public MiningStats(Path file) {
        this.file = file;
    }

    public synchronized void blockMined(UUID player, String name, String mine) {
        Player stats = players.computeIfAbsent(player, p -> new Player(name));
        stats.name = name;
        stats.total++;
        stats.mines.merge(mine, 1L, Long::sum);
        changed = true;
    }

    /** Blocks the player mined in every mine, or in {@code mine}. */
    public synchronized long blocks(UUID player, @Nullable String mine) {
        Player stats = players.get(player);
        if (stats == null)
            return 0;
        return mine == null ? stats.total : stats.mines.getOrDefault(mine, 0L);
    }

    /** Blocks the player mined per mine, most first. */
    public synchronized Map<String, Long> mines(UUID player) {
        Player stats = players.get(player);
        Map<String, Long> result = new LinkedHashMap<>();
        if (stats != null) {
            stats.mines.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                    .thenComparing(Map.Entry.comparingByKey())).forEach(e -> result.put(e.getKey(), e.getValue()));
        }
        return result;
    }

    /** Blocks everyone mined in {@code mine}, or everywhere. */
    public synchronized long total(@Nullable String mine) {
        long sum = 0;
        for (Player stats : players.values())
            sum += mine == null ? stats.total : stats.mines.getOrDefault(mine, 0L);
        return sum;
    }

    /** The players who mined the most, in every mine or in {@code mine}; sorted again at most every 10 seconds. */
    public synchronized List<Entry> top(@Nullable String mine, int size, long now) {
        String key = mine == null ? "" : mine;
        Top top = tops.get(key);
        if (top == null || now - top.made() > TOP_MILLIS) {
            List<Entry> entries = new ArrayList<>();
            players.forEach((id, stats) -> {
                long blocks = mine == null ? stats.total : stats.mines.getOrDefault(mine, 0L);
                if (blocks > 0)
                    entries.add(new Entry(id, stats.name, blocks));
            });
            entries.sort(Comparator.comparingLong(Entry::blocks).reversed().thenComparing(Entry::name));
            top = new Top(now, List.copyOf(entries.subList(0, Math.min(100, entries.size()))));
            tops.put(key, top);
        }
        return top.entries().subList(0, Math.min(size, top.entries().size()));
    }

    /** A mine was renamed: its counts move along. */
    public synchronized void renameMine(String from, String to) {
        for (Player stats : players.values()) {
            Long blocks = stats.mines.remove(from);
            if (blocks != null)
                stats.mines.merge(to, blocks, Long::sum);
        }
        tops.clear();
        changed = true;
    }

    // ---- File ----

    @SuppressWarnings("unchecked")
    public synchronized void load() throws IOException {
        players.clear();
        tops.clear();
        changed = false;
        if (!Files.exists(file))
            return;
        Object root = new Yaml(new SafeConstructor(new LoaderOptions()))
                .load(Files.readString(file, StandardCharsets.UTF_8));
        if (!(root instanceof Map<?, ?> all))
            return;
        all.forEach((id, data) -> {
            UUID uuid;
            try {
                uuid = UUID.fromString(String.valueOf(id));
            } catch (IllegalArgumentException e) {
                return;
            }
            if (!(data instanceof Map<?, ?> map))
                return;
            Player stats = new Player(String.valueOf(map.get("name") instanceof String s ? s : uuid));
            if (map.get("mines") instanceof Map<?, ?> mines) {
                mines.forEach((mine, blocks) -> {
                    if (blocks instanceof Number n && n.longValue() > 0)
                        stats.mines.put(String.valueOf(mine), n.longValue());
                });
            }
            stats.total = map.get("blocks") instanceof Number n ? n.longValue()
                    : stats.mines.values().stream().mapToLong(Long::longValue).sum();
            players.put(uuid, stats);
        });
    }

    /** Writes the file if anything changed since the last save. */
    public void saveIfChanged() throws IOException {
        String yaml;
        synchronized (this) {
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
        Map<String, Object> root = new TreeMap<>();
        players.forEach((id, stats) -> {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("name", stats.name);
            map.put("blocks", stats.total);
            map.put("mines", new TreeMap<>(stats.mines));
            root.put(id.toString(), map);
        });
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        return "# Blocks mined per player. Managed by the plugin.\n" + new Yaml(options).dump(root);
    }
}
