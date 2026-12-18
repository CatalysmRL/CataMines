package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.BlocksLeft;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.ResetConditions;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import org.jetbrains.annotations.Nullable;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.BiFunction;

/**
 * Converts a mine file of CataMines 2 (a {@code Mine:} section saved by Bukkit) into a mine of the current format.
 * <ul>
 *   <li>region → a cuboid region {@code main}; composition → variant {@code main} with one {@code blocks:} step
 *   (chances become weights, like CataMines 2 used them); replace mode → {@code refill: air}</li>
 *   <li>loot tables → {@code drops:} of the block (kept on top of the vanilla drops if "add loot table" was on)</li>
 *   <li>reset mode, delay and percentage → {@code reset.timer} / {@code reset.remaining}</li>
 *   <li>teleporting, warnings, reset message, action bar and their texts → {@code settings:}</li>
 *   <li>minimum Efficiency level → {@code break-requires}</li>
 * </ul>
 * Items are converted by the caller (it needs the server); everything else here works without one.
 */
public final class V2Migrator {

    /** A converted loot item: vanilla item syntax and how many drop. */
    public record Item(String item, int amount) {
    }

    /** The converted mine and what didn't carry over exactly, for the console. */
    public record Result(MineDefinition definition, List<String> notes) {
    }

    static final String MAIN = "main";
    private static final double ALL_PLAYERS = 100_000;

    private V2Migrator() {
    }

    /** Whether this file was written by CataMines 2. */
    public static boolean isV2(String yaml) {
        return root(yaml) != null;
    }

    private static @Nullable Map<?, ?> root(String yaml) {
        Object loaded;
        try {
            loaded = new Yaml(new SafeConstructor(new LoaderOptions())).load(yaml);
        } catch (RuntimeException e) {
            return null;
        }
        if (loaded instanceof Map<?, ?> map && map.get("Mine") instanceof Map<?, ?> mine && !map.containsKey("format-version"))
            return mine;
        return null;
    }

    /**
     * @param name  the new mine's name
     * @param items converts a saved Bukkit item (its map) into an {@link Item}, given a name for it if it's kept
     *              somewhere ({@code <mine>_<block>_<n>}); throws IllegalArgumentException if it can't
     */
    public static Result migrate(String yaml, String name, BiFunction<Map<?, ?>, String, Item> items)
            throws MineFormatException {
        Map<?, ?> mine = root(yaml);
        if (mine == null)
            throw new MineFormatException(name + ".yml", List.of("isn't a CataMines 2 mine file"));
        List<String> notes = new ArrayList<>();

        // ---- Region ----
        RegionDefinition.Cuboid region = region(mine.get("region"));
        if (region == null)
            throw new MineFormatException(name + ".yml", List.of(
                    "this CataMines 2 mine has no region, so it can't be converted. Delete the file and create the "
                            + "mine again with /cm create"));

        // ---- Composition ----
        Map<String, BlockEntry> blocks = new LinkedHashMap<>();
        if (mine.get("composition") instanceof List<?> composition) {
            for (Object raw : composition) {
                if (!(raw instanceof Map<?, ?> block) || !(block.get("block") instanceof String type))
                    continue;
                String id = type.toLowerCase().startsWith("minecraft:") ? type.substring("minecraft:".length())
                        : type.toLowerCase();
                double chance = number(block.get("chance"), 0);
                if (chance <= 0) {
                    notes.add("left out " + id + ": its chance was 0");
                    continue;
                }
                Drops drops = drops(block, id, name, items, notes);
                BlockEntry existing = blocks.get(id);
                blocks.put(id, existing == null ? new BlockEntry(id, chance, Triggers.NONE, drops)
                        : existing.withWeight(existing.weight() + chance));
            }
        }
        if (blocks.isEmpty())
            notes.add("it had no blocks; add some with /cm set " + name + " <block> <weight>");
        // CataMines 2 told blocks apart by their states: keep that where a block type is in the list more than once
        Map<String, Long> perType = blocks.keySet().stream().collect(java.util.stream.Collectors.groupingBy(
                V2Migrator::typeOf, java.util.stream.Collectors.counting()));
        List<BlockEntry> entries = blocks.values().stream().map(entry -> perType.get(typeOf(entry.block())) > 1
                ? entry.withMatchBy(BlockEntry.MatchBy.STATES) : entry).toList();
        Step.Refill replace = bool(mine.get("replaceMode")) ? Step.Refill.AIR : Step.Refill.ALL;
        Step step = new Step(MAIN, new Step.Blocks(entries), Step.DEFAULT_CHANCE, replace,
                Triggers.NONE);
        Variant variant = new Variant(Variant.DEFAULT_WEIGHT, List.of(step), RollMode.ALL, Triggers.NONE);

        // ---- Reset ----
        String mode = mine.get("resetMode") instanceof String s ? s.toUpperCase() : "TIME";
        long delay = (long) number(mine.get("resetDelay"), 0);
        double percentage = number(mine.get("resetPercentage"), 0);
        Duration timer = null;
        BlocksLeft remaining = null;
        if (!mode.equals("PERCENTAGE") && delay > 0)
            timer = Duration.ofSeconds(delay);
        if (!mode.equals("TIME")) {
            if (percentage > 0 && percentage < 100) {
                remaining = BlocksLeft.percent(percentage);
            } else if (percentage <= 0) {
                remaining = BlocksLeft.blocks(0); // "when empty"
            } else {
                notes.add("its reset percentage " + percentage + "% isn't possible anymore; set one with /cm "
                        + "remaining");
            }
        }
        ResetConditions reset = new ResetConditions(timer, remaining);
        if (bool(mine.get("isStopped")) && (timer != null || remaining != null)) {
            notes.add("it was stopped, so it doesn't reset on its own now (it used to: "
                    + describe(timer, remaining) + ")");
            reset = ResetConditions.NONE;
        }

        // ---- Settings ----
        MineSettings settings = settings(mine, timer, percentage, notes);
        if (mine.get("teleportLocation") instanceof Map<?, ?>)
            notes.add("its own teleport location wasn't taken over: /cm teleport goes to the top of the mine");

        String displayName = mine.get("name") instanceof String s && !s.isBlank() ? s : name;
        MineDefinition definition = new MineDefinition(name, displayName, Map.of(MAIN, region), Map.of(MAIN, variant),
                RollMode.WEIGHTED, reset, Triggers.NONE, settings);
        return new Result(definition, notes);
    }

    private static @Nullable RegionDefinition.Cuboid region(Object raw) {
        if (!(raw instanceof Map<?, ?> region) || !(region.get("p1") instanceof Map<?, ?> p1)
                || !(region.get("p2") instanceof Map<?, ?> p2))
            return null;
        Object world = region.get("world") != null ? region.get("world") : p1.get("world");
        if (world == null)
            return null;
        int[] a = point(p1);
        int[] b = point(p2);
        if (a == null || b == null)
            return null;
        return new RegionDefinition.Cuboid(String.valueOf(world),
                new RegionDefinition.Vec3(Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.min(a[2], b[2])),
                new RegionDefinition.Vec3(Math.max(a[0], b[0]), Math.max(a[1], b[1]), Math.max(a[2], b[2])));
    }

    private static int @Nullable [] point(Map<?, ?> location) {
        if (!(location.get("x") instanceof Number x) || !(location.get("y") instanceof Number y)
                || !(location.get("z") instanceof Number z))
            return null;
        return new int[] { (int) Math.floor(x.doubleValue()), (int) Math.floor(y.doubleValue()),
                (int) Math.floor(z.doubleValue()) };
    }

    private static Drops drops(Map<?, ?> block, String id, String mineName,
            BiFunction<Map<?, ?>, String, Item> items, List<String> notes) {
        if (!(block.get("lootTable") instanceof List<?> loot) || loot.isEmpty())
            return Drops.NONE;
        List<Drops.Item> converted = new ArrayList<>();
        for (Object raw : loot) {
            if (!(raw instanceof Map<?, ?> entry) || !(entry.get("item") instanceof Map<?, ?> stack))
                continue;
            double chance = number(entry.get("chance"), 100);
            if (chance <= 0)
                continue;
            Item item;
            try {
                String itemName = (mineName + "_" + id + "_" + (converted.size() + 1)).toLowerCase()
                        .replaceAll("[^a-z0-9_-]", "_");
                item = items.apply(stack, itemName);
            } catch (RuntimeException e) {
                notes.add("left out a drop of " + id + ": " + e.getMessage());
                continue;
            }
            int amount = Math.clamp(item.amount(), 1, 6400);
            converted.add(new Drops.Item(item.item(), amount, amount, Math.min(chance, 100),
                    bool(entry.get("fortune")), List.of()));
        }
        boolean keepVanilla = bool(block.get("addLootTable"));
        // Without "add loot table", CataMines 2 replaced the vanilla drops even when nothing of the loot rolled
        return converted.isEmpty() && keepVanilla ? Drops.NONE : new Drops(!keepVanilla, converted);
    }

    private static MineSettings settings(Map<?, ?> mine, @Nullable Duration timer, double percentage,
            List<String> notes) {
        // Teleporting
        MineSettings.ResetTeleport teleport = MineSettings.ResetTeleport.NONE;
        MineSettings.Position location = null;
        if (bool(mine.get("teleportPlayers"))) {
            teleport = MineSettings.ResetTeleport.TOP;
            if (bool(mine.get("teleportPlayersToResetLocation"))) {
                location = position(mine.get("teleportResetLocation"));
                if (location != null)
                    teleport = MineSettings.ResetTeleport.LOCATION;
                else
                    notes.add("its reset teleport location was missing; players go to the top of the mine");
            }
        }

        // Messages
        Map<?, ?> warn = mine.get("warn") instanceof Map<?, ?> w ? w : Map.of();
        boolean messages = bool(warn.get("enableWarn"));
        boolean actionbar = bool(warn.get("warnHotbar"));
        boolean global = bool(warn.get("warnGlobal"));
        double distance = global ? ALL_PLAYERS : number(warn.get("warnDistance"), 5);
        if (global && (messages || actionbar))
            notes.add("its messages went to all players; now they go to all players in the mine's world");

        List<Duration> times = null;
        if (warn.get("warnSeconds") instanceof List<?> seconds) {
            TreeSet<Long> sorted = new TreeSet<>(java.util.Comparator.reverseOrder());
            for (Object s : seconds) {
                if (s instanceof Number n && n.longValue() > 0)
                    sorted.add(n.longValue());
            }
            if (!sorted.isEmpty())
                times = sorted.stream().map(Duration::ofSeconds).toList();
        }

        String warningText = text(warn.get("warnMessage"), percentage);
        String resetText = text(warn.get("resetMessage"), percentage);
        String actionbarText = warn.get("warnHotbarMessage") instanceof String s && !s.equals("&a%seconds%")
                ? text(s, percentage) : null;

        // Efficiency
        List<String> breakRequires = null;
        long efficiency = (long) number(mine.get("minEfficiencyLvl"), 0);
        if (efficiency > 0)
            breakRequires = List.of("enchant{e=efficiency, min=" + efficiency + "}");

        return new MineSettings(teleport, location, null, breakRequires, null, messages,
                messages ? times : null, messages,
                actionbar ? MineSettings.Countdown.ACTIONBAR : MineSettings.Countdown.NONE, distance,
                warningText, resetText, actionbarText, null, null, null, null, null, null, null, null, null, null);
    }

    private static MineSettings.@Nullable Position position(Object raw) {
        if (!(raw instanceof Map<?, ?> location) || location.get("world") == null)
            return null;
        if (!(location.get("x") instanceof Number x) || !(location.get("y") instanceof Number y)
                || !(location.get("z") instanceof Number z))
            return null;
        return new MineSettings.Position(String.valueOf(location.get("world")), x.doubleValue(), y.doubleValue(),
                z.doubleValue(), (float) number(location.get("yaw"), 0), (float) number(location.get("pitch"), 0));
    }

    /**
     * A CataMines 2 message in the current syntax, or null for "default" (the language file's text). {@code /n}
     * becomes a line break, {@code %placeholders%} their current form.
     */
    static @Nullable String text(Object raw, double percentage) {
        if (!(raw instanceof String s) || s.isBlank() || s.equalsIgnoreCase("default"))
            return null;
        return s.replace("/n", "<newline>")
                .replaceAll("(?i)%seconds%\\s*%(formattedtime|time)%", "<time-long>")
                .replaceAll("(?i)%(formattedseconds|seconds)%", "<time>")
                .replaceAll("(?i)\\s*%(formattedtime|time)%", "")
                .replaceAll("(?i)%mine%", "<mine>")
                .replaceAll("(?i)%cm%", "<prefix>")
                .replaceAll("(?i)%remainingblocksper%", "<mine.remaining-percent>")
                .replaceAll("(?i)%resetpercentage%", MineWriter.percent(percentage).replace("%", ""));
    }

    private static String describe(@Nullable Duration timer, @Nullable BlocksLeft remaining) {
        List<String> parts = new ArrayList<>();
        if (timer != null)
            parts.add("every " + Durations.format(timer));
        if (remaining != null)
            parts.add("at " + remaining + " blocks left");
        return String.join(", ", parts);
    }

    private static String typeOf(String block) {
        int states = block.indexOf('[');
        return states < 0 ? block : block.substring(0, states);
    }

    private static boolean bool(Object value) {
        return Boolean.TRUE.equals(value);
    }

    private static double number(Object value, double fallback) {
        return value instanceof Number n ? n.doubleValue() : fallback;
    }

    /** For tests and servers without the item: the item's type, lower case, and its amount. */
    public static Item plainItem(Map<?, ?> stack, String name) {
        Object type = stack.get("type") != null ? stack.get("type") : stack.get("id");
        if (type == null)
            throw new IllegalArgumentException("unknown item");
        String id = String.valueOf(type).toLowerCase();
        if (id.startsWith("minecraft:"))
            id = id.substring("minecraft:".length());
        Object amount = stack.get("amount") != null ? stack.get("amount") : stack.get("count");
        return new Item(id, (int) number(amount, 1));
    }
}
