package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.items.ItemHooks;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.HologramLine;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.BaseBlockParser;
import me.catalysmrl.catamines.worldedit.Snbt;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.enginehub.linbus.tree.LinCompoundTag;
import org.enginehub.linbus.tree.LinTag;
import org.jetbrains.annotations.Nullable;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.function.DoubleConsumer;

/** Shared helpers for the mine menus. */
public final class MineMenus {

    private MineMenus() {
    }

    /** Icon of something with nothing in it yet: click to fill it. */
    static final Material EMPTY = Material.BOOK;

    /**
     * A mine's icon: its own {@code icon:}, else the icon of the variant that's picked most often (empty: a book).
     */
    public static ItemStack icon(MineDefinition mine) {
        ItemStack own = own(mine.icon());
        if (own != null)
            return own;
        return mine.variants().values().stream()
                .filter(variant -> variant.icon() != null || icon(variant) != EMPTY)
                .max(Comparator.comparingDouble(Variant::weight))
                .map(MineMenus::iconItem)
                .orElse(new ItemStack(EMPTY));
    }

    /**
     * What a hologram's {@code item: icon}, {@code variant} or {@code next-variant} shows: the mine's icon, or the icon
     * of the variant it has now or the next reset fills (the first, if a reset fills several).
     */
    public static ItemStack hologramIcon(CataMines plugin, Mine mine, String kind) {
        if (kind.equals(HologramLine.Item.ICON))
            return icon(mine.definition());
        List<String> variants = kind.equals(HologramLine.Item.VARIANT)
                ? mine.currentPlan().variants() : plugin.getResetter().nextPlan(mine).variants();
        Variant variant = variants.isEmpty() ? null : mine.definition().variants().get(variants.getFirst());
        return variant == null ? icon(mine.definition()) : iconItem(variant);
    }

    /** A variant's icon: its own {@code icon:}, else the icon of its last step that isn't empty. */
    static ItemStack iconItem(Variant variant) {
        ItemStack own = own(variant.icon());
        if (own != null)
            return own;
        for (int i = variant.steps().size() - 1; i >= 0; i--) {
            if (icon(variant.steps().get(i)) != EMPTY)
                return iconItem(variant.steps().get(i));
        }
        return new ItemStack(EMPTY);
    }

    /** A step's icon as an item: like {@link #icon(Step)}, with the skin of a player head. */
    static ItemStack iconItem(Step step) {
        if (step.content() instanceof Step.Blocks blocks) {
            return blocks.entries().stream()
                    .filter(entry -> material(entry.block()) != Material.STONE || isStone(entry.block()))
                    .min(Comparator.comparingDouble(BlockEntry::weight))
                    .map(entry -> item(entry.block()))
                    .orElseGet(() -> new ItemStack(icon(step)));
        }
        return new ItemStack(icon(step));
    }

    /** Items for block strings, so live menus don't parse the same heads every second. */
    private static final Map<String, ItemStack> ITEMS = new HashMap<>();

    /** The item for a block string, like {@link #material}, with the skin if it's a player head. */
    static ItemStack item(String block) {
        if (BaseBlockParser.isPluginBlock(block)) {
            ItemStack item = ItemHooks.blockItem(block);
            return item != null ? item : new ItemStack(Material.STONE);
        }
        Material material = material(block);
        if (material != Material.PLAYER_HEAD)
            return new ItemStack(material);
        if (ITEMS.size() > 256)
            ITEMS.clear();
        return ITEMS.computeIfAbsent(block, MineMenus::head).clone();
    }

    private static ItemStack head(String block) {
        try {
            LinCompoundTag nbt =
                    BaseBlockParser.parse(block).getNbt();
            LinTag<?> profile = nbt == null ? null : nbt.value().get("profile");
            if (profile != null) {
                return Bukkit.getItemFactory().createItemStack("player_head[profile="
                        + Snbt.write(profile) + "]");
            }
        } catch (Exception e) {
            // Not a head the item can show: the plain head below
        }
        return new ItemStack(Material.PLAYER_HEAD);
    }

    /** An own {@code icon:} as an item, or null if there's none or it doesn't work (an item since removed). */
    private static @Nullable ItemStack own(@Nullable String icon) {
        if (icon == null)
            return null;
        try {
            ItemStack item = CataMines.getInstance().getItemLibrary().create(icon);
            return item.getType().isAir() ? null : item;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * A variant's icon: the icon of its last step that isn't empty. Later steps fill over earlier ones, so the last
     * one is usually what makes the variant special (the jackpot's diamond core over the glass).
     */
    static Material icon(Variant variant) {
        for (int i = variant.steps().size() - 1; i >= 0; i--) {
            Material material = icon(variant.steps().get(i));
            if (material != EMPTY)
                return material;
        }
        return EMPTY;
    }

    /**
     * A step's icon: its rarest block (the one worth mining, like the ores in stone), paper for a pattern, a
     * structure block for a schematic, a book when empty.
     */
    static Material icon(Step step) {
        return switch (step.content()) {
            case Step.Blocks blocks -> blocks.entries().stream()
                    .filter(entry -> material(entry.block()) != Material.STONE || isStone(entry.block()))
                    .min(Comparator.comparingDouble(BlockEntry::weight))
                    .map(entry -> material(entry.block()))
                    .orElse(blocks.entries().isEmpty() ? EMPTY : Material.STONE);
            case Step.Pattern ignored -> Material.PAPER;
            case Step.Schematic ignored -> Material.STRUCTURE_BLOCK;
        };
    }

    private static boolean isStone(String block) {
        return block.split("[\\[{|]", 2)[0].trim().toLowerCase(Locale.ROOT).replace("minecraft:", "").equals("stone");
    }

    /**
     * The item for a block string like {@code oak_log[axis=y]} or {@code player_head{...}} (a block of another
     * plugin: the material of its item), else stone.
     */
    static Material material(String block) {
        if (BaseBlockParser.isPluginBlock(block)) {
            ItemStack item = ItemHooks.blockItem(block);
            return item != null ? item.getType() : Material.STONE;
        }
        String id = block.split("[\\[{|]", 2)[0].trim().toLowerCase(Locale.ROOT);
        Material material = Material.matchMaterial(id);
        if (material != null && material.isBlock() && !material.isItem() && !material.isAir())
            material = material.createBlockData().getPlacementMaterial(); // wall heads, wall signs, ...
        return material != null && material.isItem() && !material.isAir() ? material : Material.STONE;
    }

    static Component displayName(Mine mine, Player viewer) {
        return Lang.get().parseName(mine.definition().displayName(), viewer);
    }

    /** Time until the next timer reset as a clock, or "-". */
    static String nextReset(CataMines plugin, Mine mine) {
        if (mine.isResetting())
            return "...";
        OptionalLong seconds = plugin.getResetScheduler().secondsUntilReset(mine, System.currentTimeMillis());
        return seconds.isEmpty() ? "-" : Lang.get().time(seconds.getAsLong(), "clock", null);
    }

    /** A typed number above 0 ("25", "2.5", "25%"), or null. */
    static @Nullable Double parsePositive(String input) {
        try {
            double value = Double.parseDouble(input.replace("%", "").replace(',', '.').trim());
            return value > 0 && Double.isFinite(value) ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** What is rolled: the roll modes offered and how they're described differ a bit. */
    enum Group {
        VARIANTS(List.of(RollMode.Kind.WEIGHTED, RollMode.Kind.EACH, RollMode.Kind.ALL, RollMode.Kind.CYCLE)),
        // For steps, "each" works like "all" (every step rolls its own chance), so it isn't offered
        STEPS(List.of(RollMode.Kind.ALL, RollMode.Kind.WEIGHTED, RollMode.Kind.CYCLE)),
        // Drops roll on every break, without remembering anything, so there's no "cycle"
        DROPS(List.of(RollMode.Kind.EACH, RollMode.Kind.WEIGHTED));

        final List<RollMode.Kind> kinds;

        Group(List<RollMode.Kind> kinds) {
            this.kinds = kinds;
        }
    }

    /** What a roll mode does for a group. */
    static Component rollDescription(RollMode mode, Group group, Player viewer) {
        return switch (group) {
            case VARIANTS -> switch (mode.kind()) {
                case WEIGHTED -> mode.isRange()
                        ? Message.GUI_ROLL_VARIANTS_WEIGHTED_RANGE.component(viewer, mode.count(), mode.maxCount())
                        : Message.GUI_ROLL_VARIANTS_WEIGHTED.component(viewer, mode.count());
                case EACH -> Message.GUI_ROLL_VARIANTS_EACH.component(viewer);
                case ALL -> Message.GUI_ROLL_VARIANTS_ALL.component(viewer);
                case CYCLE -> Message.GUI_ROLL_VARIANTS_CYCLE.component(viewer);
            };
            case STEPS -> switch (mode.kind()) {
                case WEIGHTED -> mode.isRange()
                        ? Message.GUI_ROLL_STEPS_WEIGHTED_RANGE.component(viewer, mode.count(), mode.maxCount())
                        : Message.GUI_ROLL_STEPS_WEIGHTED.component(viewer, mode.count());
                case EACH, ALL -> Message.GUI_ROLL_STEPS_ALL.component(viewer);
                case CYCLE -> Message.GUI_ROLL_STEPS_CYCLE.component(viewer);
            };
            case DROPS -> mode.kind() == RollMode.Kind.WEIGHTED && mode.isRange()
                    ? Message.GUI_ROLL_DROPS_WEIGHTED_RANGE.component(viewer, mode.count(), mode.maxCount())
                    : mode.kind() == RollMode.Kind.WEIGHTED
                    ? Message.GUI_ROLL_DROPS_WEIGHTED.component(viewer, mode.count())
                    : Message.GUI_ROLL_DROPS_EACH.component(viewer);
        };
    }

    /**
     * The roll mode after a click on its button: left/right click switches the mode, shift click changes how many
     * {@code weighted} picks (at most {@code entries}). A range ({@code count=2-4}) becomes a fixed number, starting
     * from its most.
     */
    static RollMode nextRoll(RollMode mode, ClickType type, Group group, int entries) {
        RollMode.Kind kind = group.kinds.contains(mode.kind()) ? mode.kind() : group.kinds.getFirst();
        return switch (type) {
            case LEFT, RIGHT -> {
                int index = group.kinds.indexOf(kind) + (type == ClickType.LEFT ? 1 : -1);
                yield new RollMode(group.kinds.get(Math.floorMod(index, group.kinds.size())), 1);
            }
            case SHIFT_LEFT, SHIFT_RIGHT -> kind != RollMode.Kind.WEIGHTED ? mode : new RollMode(kind,
                    Math.clamp(mode.maxCount() + (type == ClickType.SHIFT_LEFT ? 1 : -1), 1,
                            Math.max(1, Math.min(entries, RollMode.MAX_COUNT))));
            default -> mode;
        };
    }

    /** What an entry's number (variant weight, step or drop chance) means under its group's roll mode. */
    enum Odds {
        /** Relative weight: higher is picked more often. */
        WEIGHT,
        /** Percent chance, rolled for the entry alone. */
        CHANCE,
        /** Not used: every entry runs. */
        ALWAYS,
        /** Not used: one entry after another. */
        IN_TURN;

        static Odds of(RollMode mode, Group group) {
            return switch (mode.kind()) {
                case WEIGHTED -> WEIGHT;
                case EACH -> CHANCE;
                case ALL -> group == Group.VARIANTS ? ALWAYS : CHANCE;
                case CYCLE -> IN_TURN;
            };
        }

        boolean used() {
            return this == WEIGHT || this == CHANCE;
        }

        /** The number as players read it: "3 weight, 30% of picks", "25% of the time", "always". */
        Component text(double value, double total, Player viewer) {
            return switch (this) {
                case WEIGHT -> Message.GUI_ODDS_WEIGHT.component(viewer, number(value),
                        number(total <= 0 ? 0 : Math.round(value / total * 1000) / 10.0));
                case CHANCE -> Message.GUI_ODDS_CHANCE.component(viewer, number(Math.min(value, 100)));
                case ALWAYS -> Message.GUI_ODDS_ALWAYS.component(viewer);
                case IN_TURN -> Message.GUI_ODDS_IN_TURN.component(viewer);
            };
        }
    }

    /**
     * Shift clicks (+/- {@code step}) and number keys (type it) on an entry's number. Chances stay at most 100,
     * numbers above 0 and at most {@code max} (100 for steps and drops, whose file values are percentages). When the
     * roll mode doesn't use numbers, the player is told so.
     *
     * @return whether the click was one of those
     */
    static boolean editOdds(Menu menu, Player player, String mine, Odds odds, double value, ClickType type,
            double step, double max, DoubleConsumer set) {
        if (type != ClickType.SHIFT_LEFT && type != ClickType.SHIFT_RIGHT && type != ClickType.NUMBER_KEY)
            return false;
        if (!odds.used()) {
            Message.GUI_ODDS_UNUSED.send(player);
            return true;
        }
        if (type == ClickType.NUMBER_KEY) {
            askOdds(menu, mine, odds, max, set);
            return true;
        }
        double changed = value + (type == ClickType.SHIFT_LEFT ? step : -step);
        changed = Math.min(changed, odds == Odds.CHANCE ? Math.min(max, 100) : max);
        if (changed > 0 && changed != value)
            set.accept(changed);
        return true;
    }

    /** Asks for a weight or a percent chance, then sets it. */
    static void askOdds(Menu menu, String mine, Odds odds, double max,
            DoubleConsumer set) {
        if (!menu.allowed("set", mine))
            return;
        menu.ask(odds == Odds.WEIGHT ? Message.GUI_PROMPT_WEIGHT : Message.GUI_PROMPT_PERCENT, answer -> {
            Double typed = parsePositive(answer);
            if (typed == null || typed > (odds == Odds.CHANCE ? Math.min(max, 100) : max))
                Message.GUI_INVALID_NUMBER.send(menu.player, answer);
            else
                set.accept(typed);
        });
    }

    /**
     * The anvil of a menu: the number of the thing the menu shows (a variant, a step, a block), said the way its
     * roll mode reads it.
     */
    static ItemStack oddsButton(Player viewer, Message what, Odds odds, double value, double total) {
        Component text = odds.text(value, total, viewer);
        if (!odds.used())
            return Icons.item(Material.ANVIL, Icons.ODDS_FIXED, viewer, what.component(viewer), text);
        return Icons.item(Material.ANVIL, Icons.ODDS_EDIT, viewer, what.component(viewer), text,
                (odds == Odds.WEIGHT ? Message.GUI_ODDS_EXPLAIN_WEIGHT : Message.GUI_ODDS_EXPLAIN_CHANCE)
                        .component(viewer));
    }

    /** A click on the anvil: left click types the number, shift click changes it by {@code step}. */
    static void oddsButtonClick(Menu menu, Player player, String mine, Odds odds, double value, ClickType type,
            double step, double max, DoubleConsumer set) {
        if (type == ClickType.LEFT) {
            if (odds.used())
                askOdds(menu, mine, odds, max, set);
            else
                Message.GUI_ODDS_UNUSED.send(player);
        } else {
            editOdds(menu, player, mine, odds, value, type, step, max, set);
        }
    }

    /** How many rules a level has, over all triggers. */
    static int ruleCount(Triggers triggers) {
        return triggers.rules().values().stream().mapToInt(List::size).sum();
    }

    /** 5 → "5", 2.5 → "2.5". */
    static String number(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value)
                : BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
