package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Custom drops of a block entry, of a whole mine, or a drop table of {@code drop-tables.yml}.
 *
 * @param replace whether the vanilla drops are replaced (true) or kept (false); only block entries replace
 * @param roll    how items are picked: {@code each} (every item rolls its own chance) or {@code weighted} (that many
 *                items, picked with their chances as weights)
 * @param items   the items (and tables) that may drop
 * @param chance  how often (in percent) the list rolls at all; 100 = every time
 */
public record Drops(boolean replace, RollMode roll, List<Item> items, double chance) {

    public static final double DEFAULT_CHANCE = 100;
    public static final Drops NONE = new Drops(false, List.of());

    public Drops {
        Objects.requireNonNull(roll);
        items = List.copyOf(items);
    }

    public Drops(boolean replace, RollMode roll, List<Item> items) {
        this(replace, roll, items, DEFAULT_CHANCE);
    }

    public Drops(boolean replace, List<Item> items) {
        this(replace, RollMode.EACH, items);
    }

    public boolean isEmpty() {
        return items.isEmpty() && !replace;
    }

    public Drops withReplace(boolean replace) {
        return new Drops(replace, roll, items, chance);
    }

    public Drops withRoll(RollMode roll) {
        return new Drops(replace, roll, items, chance);
    }

    public Drops withChance(double chance) {
        return new Drops(replace, roll, items, chance);
    }

    /** With {@code item} added at the end. A first custom drop replaces the vanilla drops, like a {@code drops:} list. */
    public Drops withAdded(Item item) {
        List<Item> copy = new ArrayList<>(items);
        copy.add(item);
        return new Drops(isEmpty() || replace, roll, copy, chance);
    }

    public Drops withItem(int index, Item item) {
        List<Item> copy = new ArrayList<>(items);
        copy.set(index, item);
        return new Drops(replace, roll, copy, chance);
    }

    /** Without the item at {@code index}; with no items and vanilla drops kept, there are no custom drops anymore. */
    public Drops without(int index) {
        List<Item> copy = new ArrayList<>(items);
        copy.remove(index);
        return copy.isEmpty() && !replace ? NONE : new Drops(replace, roll, copy, chance);
    }

    /**
     * One item (or drop table) that may drop.
     *
     * @param item       vanilla item syntax ({@code diamond}, {@code diamond_sword[enchantments={sharpness:5}]}), or
     *                   the name of a drop table if {@code table}
     * @param table      whether {@code item} names a drop table, rolled {@code amount} times
     * @param min        least amount dropped
     * @param max        most amount dropped (equal to {@code min} for a fixed amount)
     * @param amountMath the amount as math with placeholders instead of {@code min}/{@code max}, or null
     * @param chance     percent chance (0-100] that it drops at all
     * @param chanceMath the chance as math with placeholders instead of {@code chance}, or null
     * @param fortune    whether Fortune multiplies the amount, like vanilla ores
     * @param owner      how long only the player who mined it can pick it up ({@link #OWNER_FOREVER} for always), or
     *                   null for anyone
     * @param pity       drops at the latest on this try (per player and item, see {@link #pityKey()}), 0 for no pity
     * @param effects    how it shows on the ground: a glow, a beam, its name
     * @param conditions conditions (rule syntax) that must all hold for it to drop
     * @param triggers   {@code on-drop}: rules that run when it drops (a sound or title for a rare drop)
     */
    public record Item(String item, boolean table, int min, int max, @Nullable String amountMath, double chance,
            @Nullable String chanceMath, boolean fortune, @Nullable Duration owner, int pity, Effects effects,
            List<String> conditions, Triggers triggers) {

        public static final double DEFAULT_CHANCE = 100;

        /** The only trigger of a drop. */
        public static final String DROP = "drop";

        /** {@code owner: true}: the item stays the miner's until it's picked up or despawns. */
        public static final Duration OWNER_FOREVER = ChronoUnit.FOREVER.getDuration();

        public Item {
            Objects.requireNonNull(item);
            Objects.requireNonNull(effects);
            conditions = List.copyOf(conditions);
            Objects.requireNonNull(triggers);
        }

        public Item(String item, int min, int max, double chance, boolean fortune, List<String> conditions,
                Triggers triggers) {
            this(item, false, min, max, null, chance, null, fortune, null, 0, Effects.NONE, conditions, triggers);
        }

        public Item(String item, int min, int max, double chance, boolean fortune, List<String> conditions) {
            this(item, min, max, chance, fortune, conditions, Triggers.NONE);
        }

        /** A drop table, rolled once. */
        public static Item ofTable(String name) {
            return new Item(name, true, 1, 1, null, DEFAULT_CHANCE, null, false, null, 0, Effects.NONE, List.of(),
                    Triggers.NONE);
        }

        /** The same drop (amount, chance, rules, effects, ...) of another item. */
        public Item withId(String item) {
            return new Item(item, table, min, max, amountMath, chance, chanceMath, fortune, owner, pity, effects,
                    conditions, triggers);
        }

        public Item withAmount(int min, int max) {
            return new Item(item, table, min, max, null, chance, chanceMath, fortune, owner, pity, effects,
                    conditions, triggers);
        }

        public Item withAmountMath(String amountMath) {
            return new Item(item, table, min, max, amountMath, chance, chanceMath, fortune, owner, pity, effects,
                    conditions, triggers);
        }

        public Item withChance(double chance) {
            return new Item(item, table, min, max, amountMath, chance, null, fortune, owner, pity, effects,
                    conditions, triggers);
        }

        public Item withChanceMath(String chanceMath) {
            return new Item(item, table, min, max, amountMath, chance, chanceMath, fortune, owner, pity, effects,
                    conditions, triggers);
        }

        public Item withFortune(boolean fortune) {
            return new Item(item, table, min, max, amountMath, chance, chanceMath, fortune, owner, pity, effects,
                    conditions, triggers);
        }

        public Item withOwner(@Nullable Duration owner) {
            return new Item(item, table, min, max, amountMath, chance, chanceMath, fortune, owner, pity, effects,
                    conditions, triggers);
        }

        public Item withPity(int pity) {
            return new Item(item, table, min, max, amountMath, chance, chanceMath, fortune, owner, pity, effects,
                    conditions, triggers);
        }

        public Item withEffects(Effects effects) {
            return new Item(item, table, min, max, amountMath, chance, chanceMath, fortune, owner, pity, effects,
                    conditions, triggers);
        }

        public Item withConditions(List<String> conditions) {
            return new Item(item, table, min, max, amountMath, chance, chanceMath, fortune, owner, pity, effects,
                    conditions, triggers);
        }

        public Item withTriggers(Triggers triggers) {
            return new Item(item, table, min, max, amountMath, chance, chanceMath, fortune, owner, pity, effects,
                    conditions, triggers);
        }

        /** What pity is counted by: the item as written, or {@code table:<name>}. The same in every mine. */
        public String pityKey() {
            return table ? "table:" + item : item;
        }

        /** The amount as written: {@code 2}, {@code 1-3} or the math. */
        public String amountText() {
            return amountMath != null ? amountMath : min == max ? String.valueOf(min) : min + "-" + max;
        }
    }

    /**
     * How a dropped item shows while it lies on the ground, to make rare drops easy to spot. Each is null for off,
     * {@link #AUTO} for the color (or text) of the item's name, or the value as written.
     *
     * @param glow a glowing outline: {@link #AUTO} or a color ({@link #COLORS} or {@code #rrggbb}, which glows in the
     *             nearest of those)
     * @param beam a column of particles above the item: {@link #AUTO} or a color ({@link #COLORS} or {@code #rrggbb})
     * @param name   a name floating above the item: {@link #AUTO} for the item's own name, or a text (MiniMessage)
     * @param pillar whether the beam is a pillar like a beacon's ({@code beam-style: pillar}) instead of particles
     */
    public record Effects(@Nullable String glow, @Nullable String beam, @Nullable String name, boolean pillar) {

        public static final Effects NONE = new Effects(null, null, null);

        public Effects(@Nullable String glow, @Nullable String beam, @Nullable String name) {
            this(glow, beam, name, false);
        }

        /** Written as {@code true}: the item's own color or name. */
        public static final String AUTO = "true";

        /** The colors a glow can have (team colors). */
        public static final List<String> COLORS = List.of("black", "dark_blue", "dark_green", "dark_aqua", "dark_red",
                "dark_purple", "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow",
                "white");

        public boolean isNone() {
            return glow == null && beam == null && name == null;
        }

        /** Whether {@code value} is {@code true}, a glow color name or {@code #rrggbb}. */
        public static boolean isColor(String value) {
            return value.equals(AUTO) || COLORS.contains(value.toLowerCase(Locale.ROOT))
                    || value.matches("#[0-9a-fA-F]{6}");
        }
    }
}
