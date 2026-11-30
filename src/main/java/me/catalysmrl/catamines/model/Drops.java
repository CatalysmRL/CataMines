package me.catalysmrl.catamines.model;

import java.util.List;
import java.util.Objects;

/**
 * Custom drops of a block entry.
 *
 * @param replace whether the vanilla drops are replaced (true) or kept (false)
 * @param items   the items that may drop, each rolled on its own
 */
public record Drops(boolean replace, List<Item> items) {

    public static final Drops NONE = new Drops(false, List.of());

    public Drops {
        items = List.copyOf(items);
    }

    public boolean isEmpty() {
        return items.isEmpty() && !replace;
    }

    /**
     * One item that may drop.
     *
     * @param item       vanilla item syntax ({@code diamond}, {@code diamond_sword[enchantments={sharpness:5}]})
     * @param min        least amount dropped
     * @param max        most amount dropped (equal to {@code min} for a fixed amount)
     * @param chance     percent chance (0-100] that it drops at all
     * @param fortune    whether Fortune multiplies the amount, like vanilla ores
     * @param conditions conditions (rule syntax) that must all hold for it to drop
     */
    public record Item(String item, int min, int max, double chance, boolean fortune, List<String> conditions) {

        public static final double DEFAULT_CHANCE = 100;

        public Item {
            Objects.requireNonNull(item);
            conditions = List.copyOf(conditions);
        }
    }
}
