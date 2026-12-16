package me.catalysmrl.catamines.runtime;

import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Tries without a drop for drops with {@code pity}, per player and item (the same item counts together in every
 * mine). Stored in {@code pity.yml}. Thread-safe.
 */
public final class PityCounters {

    private final Path file;
    private final Map<UUID, Map<String, Integer>> misses = new HashMap<>();
    private boolean changed;

    public PityCounters(Path file) {
        this.file = file;
    }

    /**
     * Counts one try of {@code key} for {@code player}.
     *
     * @param pity    the try it drops on at the latest
     * @param dropped whether its chance hit on this try
     * @return the number of this try (1 = right away) if it drops now, because its chance hit or pity made it, or 0
     *         if it doesn't
     */
    public synchronized int roll(UUID player, String key, int pity, boolean dropped) {
        Map<String, Integer> counts = misses.computeIfAbsent(player, p -> new HashMap<>());
        int tries = counts.getOrDefault(key, 0) + 1;
        changed = true;
        if (dropped || tries >= pity) {
            counts.remove(key);
            if (counts.isEmpty())
                misses.remove(player);
            return tries;
        }
        counts.put(key, tries);
        return 0;
    }

    /** Tries without a drop so far. */
    public synchronized int misses(UUID player, String key) {
        return misses.getOrDefault(player, Map.of()).getOrDefault(key, 0);
    }

    // ---- File ----

    @SuppressWarnings("unchecked")
    public synchronized void load() throws IOException {
        misses.clear();
        changed = false;
        if (!Files.exists(file))
            return;
        Object root = new Yaml(new SafeConstructor(new LoaderOptions()))
                .load(Files.readString(file, StandardCharsets.UTF_8));
        if (!(root instanceof Map<?, ?> players))
            return;
        players.forEach((id, counts) -> {
            UUID uuid;
            try {
                uuid = UUID.fromString(String.valueOf(id));
            } catch (IllegalArgumentException e) {
                return;
            }
            if (counts instanceof Map<?, ?> map) {
                map.forEach((key, value) -> {
                    if (value instanceof Number n && n.intValue() > 0)
                        misses.computeIfAbsent(uuid, p -> new HashMap<>()).put(String.valueOf(key), n.intValue());
                });
            }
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
        misses.forEach((player, counts) -> root.put(player.toString(), new TreeMap<>(counts)));
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        return "# Tries without a drop for drops with pity, per player. Managed by the plugin.\n"
                + new Yaml(options).dump(root);
    }
}
