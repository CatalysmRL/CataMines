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

    public Drops withReplace(boolean replace) {
        return new Drops(replace, items);
    }

    /** With {@code item} added at the end. A first custom drop replaces the vanilla drops, like a {@code drops:} list. */
    public Drops withAdded(Item item) {
        java.util.List<Item> copy = new java.util.ArrayList<>(items);
        copy.add(item);
        return new Drops(isEmpty() || replace, copy);
    }

    public Drops withItem(int index, Item item) {
        java.util.List<Item> copy = new java.util.ArrayList<>(items);
        copy.set(index, item);
        return new Drops(replace, copy);
    }

    /** Without the item at {@code index}; with no items and vanilla drops kept, there are no custom drops anymore. */
    public Drops without(int index) {
        java.util.List<Item> copy = new java.util.ArrayList<>(items);
        copy.remove(index);
        return copy.isEmpty() && !replace ? NONE : new Drops(replace, copy);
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

        public Item withAmount(int min, int max) {
            return new Item(item, min, max, chance, fortune, conditions);
        }

        public Item withChance(double chance) {
            return new Item(item, min, max, chance, fortune, conditions);
        }

        public Item withFortune(boolean fortune) {
            return new Item(item, min, max, chance, fortune, conditions);
        }
    }
}
