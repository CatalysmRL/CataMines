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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * How each player sorts the mine list in the menus, with the order they made themselves. Stored in
 * {@code mine-orders.yml}. Thread-safe.
 */
public final class MineOrders {

    public enum Sort { NEWEST, OLDEST, NAME, CUSTOM }

    private record Order(Sort sort, List<String> custom) {
        static final Order DEFAULT = new Order(Sort.NEWEST, List.of());
    }

    private final Path file;
    private final Map<UUID, Order> orders = new HashMap<>();
    private boolean changed;

    public MineOrders(Path file) {
        this.file = file;
    }

    private Order of(UUID player) {
        return orders.getOrDefault(player, Order.DEFAULT);
    }

    private void put(UUID player, Order order) {
        if (order.equals(Order.DEFAULT))
            orders.remove(player);
        else
            orders.put(player, order);
        changed = true;
    }

    public synchronized Sort sort(UUID player) {
        return of(player).sort();
    }

    /** Changes how {@code player} sorts. An own order starts as the order they had before. */
    public synchronized void sort(UUID player, Sort sort, List<String> newestFirst) {
        Order order = of(player);
        List<String> custom = sort == Sort.CUSTOM && order.custom().isEmpty() ? sorted(player, newestFirst)
                : order.custom();
        put(player, new Order(sort, custom));
    }

    /** The mines in the player's order. In an own order, mines that aren't in it yet come last. */
    public synchronized List<String> sorted(UUID player, List<String> newestFirst) {
        Order order = of(player);
        List<String> mines = new ArrayList<>(newestFirst);
        switch (order.sort()) {
            case NEWEST -> {
            }
            case OLDEST -> mines = new ArrayList<>(mines.reversed());
            case NAME -> mines.sort(String.CASE_INSENSITIVE_ORDER);
            case CUSTOM -> {
                List<String> own = new ArrayList<>(order.custom());
                own.retainAll(newestFirst);
                mines.removeAll(own);
                own.addAll(mines);
                mines = own;
            }
        }
        return List.copyOf(mines);
    }

    /** Puts a mine where another one is in the player's own order; the ones in between move up. */
    public synchronized void move(UUID player, String mine, String to, List<String> newestFirst) {
        if (of(player).sort() != Sort.CUSTOM)
            return;
        List<String> mines = new ArrayList<>(sorted(player, newestFirst));
        int target = mines.indexOf(to);
        if (target < 0 || !mines.remove(mine))
            return;
        mines.add(target, mine);
        put(player, new Order(Sort.CUSTOM, List.copyOf(mines)));
    }

    /** A renamed mine keeps its place. */
    public synchronized void renameMine(String from, String to) {
        orders.replaceAll((player, order) -> {
            if (!order.custom().contains(from))
                return order;
            changed = true;
            return new Order(order.sort(), order.custom().stream().map(m -> m.equals(from) ? to : m).toList());
        });
    }

    // ---- File ----

    public synchronized void load() throws IOException {
        orders.clear();
        changed = false;
        if (!Files.exists(file))
            return;
        Object root = new Yaml(new SafeConstructor(new LoaderOptions()))
                .load(Files.readString(file, StandardCharsets.UTF_8));
        if (!(root instanceof Map<?, ?> players))
            return;
        players.forEach((id, value) -> {
            if (!(value instanceof Map<?, ?> map))
                return;
            try {
                Sort sort = Sort.valueOf(String.valueOf(map.get("sort")).toUpperCase(Locale.ROOT));
                List<String> custom = map.get("custom") instanceof List<?> list
                        ? list.stream().map(String::valueOf).distinct().toList() : List.of();
                orders.put(UUID.fromString(String.valueOf(id)), new Order(sort, custom));
            } catch (IllegalArgumentException ignored) {
                // Not a player or an unknown order: they get the default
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

    private String write() {
        Map<String, Object> root = new TreeMap<>();
        orders.forEach((player, order) -> {
            Map<String, Object> values = new LinkedHashMap<>();
            values.put("sort", order.sort().name().toLowerCase(Locale.ROOT));
            if (!order.custom().isEmpty())
                values.put("custom", new ArrayList<>(order.custom()));
            root.put(player.toString(), values);
        });
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        return "# How players sort the mine list in the menus. Managed by the plugin.\n" + new Yaml(options).dump(root);
    }
}
