package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Menu items whose name and lore come from the language files: {@code <key>.name} and {@code <key>.lore} (a list,
 * optional). Placeholders work like in {@link Message}. A unit test checks every icon's texts exist.
 */
public final class Icons {

    /** An item text in the language files with its named placeholders. */
    public record Icon(String key, List<String> placeholders) {
    }

    private static final List<Icon> ALL = new ArrayList<>();

    /** The material of every button that deletes or removes what's open. */
    static final Material REMOVE = Material.LAVA_BUCKET;

    // ---- Navigation ----
    public static final Icon BACK = of("gui.back");
    public static final Icon CLOSE = of("gui.close");
    public static final Icon PREVIOUS_PAGE = of("gui.previous-page", "page", "pages");
    public static final Icon NEXT_PAGE = of("gui.next-page", "page", "pages");
    public static final Icon CANCEL = of("gui.cancel");

    // ---- Mine list ----
    public static final Icon LIST_MINE = of("gui.list.mine", "mine", "display-name", "percent", "next");
    public static final Icon LIST_MINE_SUSPENDED = of("gui.list.mine-suspended", "mine", "display-name", "problems");
    public static final Icon LIST_MINE_BROKEN = of("gui.list.mine-broken", "mine");
    public static final Icon LIST_SORT = of("gui.list.sort", "sort");
    public static final Icon LIST_SHOW = of("gui.list.show", "show");
    public static final Icon LIST_SEARCH = of("gui.list.search", "search");
    public static final Icon LIST_SORT_CUSTOM = of("gui.list.sort-custom", "sort");
    public static final Icon LIST_MOVING = of("gui.list.moving", "mine");
    public static final Icon LIST_ADD = of("gui.list.add");

    // ---- Mine ----
    public static final Icon MINE_COMPOSITION = of("gui.mine.composition", "blocks", "variants");
    public static final Icon MINE_TIMER = of("gui.mine.timer", "timer");
    public static final Icon MINE_REMAINING = of("gui.mine.remaining", "remaining");
    public static final Icon MINE_SETTINGS = of("gui.mine.settings", "warnings", "reset-message", "countdown");
    public static final Icon MINE_RESET_CONDITIONS = of("gui.mine.reset-conditions", "timer", "remaining");
    public static final Icon MINE_HEADER = of("gui.mine.header", "display-name", "mine", "left", "total", "percent",
            "next");
    public static final Icon MINE_HEADER_SUSPENDED = of("gui.mine.header-suspended", "display-name", "mine",
            "problems");
    public static final Icon MINE_RESET = of("gui.mine.reset");
    public static final Icon MINE_TELEPORT = of("gui.mine.teleport");
    public static final Icon MINE_DELETE = of("gui.mine.delete", "mine");

    // ---- Composition ----
    public static final Icon VARIANT = of("gui.variants.variant", "variant", "odds", "steps");
    public static final Icon VARIANT_ADD = of("gui.variants.add");
    public static final Icon ODDS_EDIT = of("gui.odds.edit", "what", "odds", "explain");
    public static final Icon ODDS_FIXED = of("gui.odds.fixed", "what", "odds");
    public static final Icon DROPS_ROLL = of("gui.drops.roll", "mode", "description");
    public static final Icon RULE_DELETE = of("gui.rule.delete");
    public static final Icon STEP = of("gui.variant.step", "number", "region", "content", "replace", "odds");
    public static final Icon VARIANTS_ROLL = of("gui.variants.roll", "mode", "description");
    public static final Icon STEPS_ROLL = of("gui.variant.roll", "mode", "description");
    public static final Icon STEP_ADD = of("gui.variant.add-step");
    public static final Icon STEP_TYPE_BLOCKS = of("gui.step-type.blocks");
    public static final Icon STEP_TYPE_PATTERN = of("gui.step-type.pattern");
    public static final Icon STEP_TYPE_SCHEMATIC = of("gui.step-type.schematic");
    public static final Icon REGION = of("gui.regions.region", "region", "type", "world");
    public static final Icon REGION_EDIT = of("gui.regions.edit", "region", "type", "world", "used-by");
    public static final Icon REGION_SPHERE = of("gui.regions.sphere", "region", "world", "used-by", "cut");
    public static final Icon REGION_SCHEMATIC = of("gui.regions.schematic", "region", "file", "world", "used-by",
            "rotate");
    public static final Icon REGION_ADD = of("gui.regions.add");
    public static final Icon REGION_ADD_PICK = of("gui.regions.add-pick");
    public static final Icon MINE_REGIONS = of("gui.mine.regions", "count");
    public static final Icon BLOCK = of("gui.blocks.block", "block", "weight", "percent", "drops", "extras");
    public static final Icon BLOCKS_HELP = of("gui.blocks.help", "total");
    public static final Icon BLOCK_ADD = of("gui.blocks.add");
    public static final Icon BLOCKS_LOOK_AT = of("gui.blocks.look-at-button");
    public static final Icon BLOCK_SETTINGS_BLOCK = of("gui.block-settings.block", "block", "drops", "extras");
    public static final Icon BLOCK_SETTINGS_SUGGESTED = of("gui.block-settings.suggested", "block");
    public static final Icon BLOCK_SETTINGS_HELP = of("gui.block-settings.help");
    public static final Icon DROP = of("gui.drops.drop", "item", "amount", "odds", "fortune", "conditions", "rules",
            "extras");
    public static final Icon DROPS_GLOW = of("gui.drops.glow", "glow", "range", "in-mine");
    public static final Icon DROPS_DEFAULT = of("gui.drops.default", "state", "items", "hint");
    public static final Icon MINE_DROPS_HELP = of("gui.drops.mine-help");
    public static final Icon DROP_ITEM = of("gui.drop.item", "item");
    public static final Icon DROP_ITEM_TABLE = of("gui.drop.item-table", "item");
    public static final Icon DROP_AMOUNT = of("gui.drop.amount", "amount");
    public static final Icon DROP_FORTUNE = of("gui.drop.fortune", "state");
    public static final Icon DROP_CONDITIONS = of("gui.drop.conditions", "count", "conditions");
    public static final Icon DROP_RULES = of("gui.drop.rules", "count");
    public static final Icon DROP_DELETE = of("gui.drop.delete");
    public static final Icon BLOCK_RULES = of("gui.drops.rules", "count");
    public static final Icon STEP_RULES = of("gui.step.rules", "count");
    public static final Icon DROP_OWNER = of("gui.drop.owner", "owner");
    public static final Icon DROP_PITY = of("gui.drop.pity", "pity");
    public static final Icon DROP_TABLE_OPTIONS = of("gui.drop.table");
    public static final Icon DROP_GLOW = of("gui.drop.glow", "glow");
    public static final Icon DROP_BEAM = of("gui.drop.beam", "beam");
    public static final Icon DROP_BEAM_STYLE = of("gui.drop.beam-style", "style");
    public static final Icon DROP_SHOW_NAME = of("gui.drop.show-name", "name");
    public static final Icon DROPS_VANILLA = of("gui.drops.vanilla", "state");
    public static final Icon DROPS_MATCH_BY = of("gui.drops.match-by", "mode", "description");
    public static final Icon DROPS_HARDNESS = of("gui.drops.hardness", "hardness");
    public static final Icon DROPS_HITS = of("gui.drops.hits", "hits");
    public static final Icon DROPS_VEIN = of("gui.drops.vein", "size");
    public static final Icon DROPS_XP = of("gui.drops.xp", "xp");
    public static final Icon DROP_ADD = of("gui.drops.add");

    // ---- Rules ----
    public static final Icon MINE_RULES = of("gui.mine.rules", "count");
    public static final Icon MINE_DROPS = of("gui.mine.drops", "count");
    public static final Icon MINE_BLOCK_SETTINGS = of("gui.mine.block-settings", "count");
    public static final Icon MINE_HOLOGRAMS = of("gui.mine.holograms", "count");
    public static final Icon HOLOGRAM = of("gui.holograms.hologram", "number", "where", "lines", "preset");
    public static final Icon HOLOGRAM_ADD = of("gui.holograms.add");
    public static final Icon HOLOGRAM_LINE_ADD = of("gui.holograms.line-add");
    public static final Icon HOLOGRAM_SIZE = of("gui.hologram.size", "value", "align", "source");
    public static final Icon HOLOGRAM_OUTLINE = of("gui.hologram.outline", "color", "width", "shadow", "source");
    public static final Icon HOLOGRAM_VISIBILITY = of("gui.hologram.visibility", "opacity", "brightness",
            "see-through", "source");
    public static final Icon HOLOGRAM_ANIMATION = of("gui.hologram.animation", "height", "time", "spin", "source");
    public static final Icon HOLOGRAM_LAYOUT = of("gui.hologram.layout", "range", "spacing", "source");
    public static final Icon HOLOGRAM_BACKGROUND = of("gui.hologram.background", "value", "source");
    public static final Icon HOLOGRAM_BRIGHTNESS = of("gui.hologram.brightness", "value");
    public static final Icon HOLOGRAM_LINES = of("gui.hologram.lines", "count", "source");
    public static final Icon HOLOGRAM_FACING = of("gui.hologram.facing", "facing", "source");
    public static final Icon HOLOGRAM_SPIN = of("gui.hologram.spin", "time");
    public static final Icon HOLOGRAM_PLACE = of("gui.hologram.place", "where");
    public static final Icon HOLOGRAM_PRESET = of("gui.hologram.preset", "preset", "presets");
    public static final Icon HOLOGRAM_LINES_FROM = of("gui.hologram.lines-from", "source");
    public static final Icon HOLOGRAM_REMOVE = of("gui.hologram.remove");
    public static final Icon HOLOGRAM_HELP = of("gui.hologram.help");
    public static final Icon HOLOGRAM_WHEN = of("gui.hologram.when", "when", "state");
    public static final Icon HOLOGRAM_WHEN_VARIANT = of("gui.hologram.when-variant", "variant", "mode");
    public static final Icon HOLOGRAM_WHEN_HELP = of("gui.hologram.when-help");
    public static final Icon HOLOGRAM_LINES_HELP = of("gui.hologram.lines-help");
    public static final Icon HOLOGRAM_TEXT_LINE = of("gui.hologram.text-line", "number", "text", "frames");
    public static final Icon HOLOGRAM_ITEM_LINE = of("gui.hologram.item-line", "number", "item", "size");
    public static final Icon HOLOGRAM_FRAMES = of("gui.hologram.frames", "count");
    public static final Icon HOLOGRAM_FRAME_ADD = of("gui.hologram.frame-add");
    public static final Icon HOLOGRAM_FRAME_TIME = of("gui.hologram.frame-time", "time");
    public static final Icon HOLOGRAM_ITEM = of("gui.hologram.item", "item", "kind");
    public static final Icon HOLOGRAM_ITEM_SIZE = of("gui.hologram.item-size", "value");
    public static final Icon HOLOGRAM_ITEM_GLOW = of("gui.hologram.item-glow", "color");
    public static final Icon VARIANT_RULES = of("gui.variant.rules", "count");
    public static final Icon VARIANT_ICON = of("gui.variant.icon", "variant", "source");
    public static final Icon RULES_BREAK = of("gui.rules.break", "count");
    public static final Icon RULES_BREAK_DENIED = of("gui.rules.break-denied", "count");
    public static final Icon RULES_HIT = of("gui.rules.hit", "count");
    public static final Icon RULES_RESET = of("gui.rules.reset", "count");
    public static final Icon RULES_RESET_MINE = of("gui.rules.reset-mine", "count");
    public static final Icon RULES_WARNING = of("gui.rules.warning", "count");
    public static final Icon RULES_PLACE = of("gui.rules.place", "count");
    public static final Icon RULES_INTERACT = of("gui.rules.interact", "count");
    public static final Icon RULES_ENTER = of("gui.rules.enter", "count");
    public static final Icon RULES_LEAVE = of("gui.rules.leave", "count");
    public static final Icon RULES_KILL = of("gui.rules.kill", "count");
    public static final Icon RULES_DEATH = of("gui.rules.death", "count");
    public static final Icon RULES_REMAINING = of("gui.rules.remaining", "count");
    public static final Icon RULES_TIMER = of("gui.rules.timer", "count");
    public static final Icon RULES_HELP = of("gui.rules.help");
    public static final Icon RULES_DEFAULT = of("gui.rules.default", "state", "count", "hint");
    public static final Icon RULE_ADD = of("gui.rules.add");
    public static final Icon RULE = of("gui.rules.rule", "number", "actions", "conditions", "extras");
    public static final Icon RULE_ACTIONS = of("gui.rule.actions", "count", "actions");
    public static final Icon RULE_CONDITIONS = of("gui.rule.conditions", "count", "conditions");
    public static final Icon RULE_ELSE = of("gui.rule.else", "count", "actions");
    public static final Icon RULE_AT = of("gui.rule.at", "times");
    public static final Icon RULE_AT_REMAINING = of("gui.rule.at-remaining", "amounts");
    public static final Icon RULE_EVERY = of("gui.rule.every", "time");
    public static final Icon RULE_MATCH = of("gui.rule.match", "match");
    public static final Icon RULE_FINAL = of("gui.rule.final", "state");
    public static final Icon RULE_DISTANCE = of("gui.rule.distance", "distance");
    public static final Icon RULE_REGIONS = of("gui.rule.regions", "regions");
    public static final Icon RULE_COOLDOWN = of("gui.rule.cooldown", "time");
    public static final Icon LINE = of("gui.lines.line", "number", "line");
    public static final Icon ACTION_ADD = of("gui.lines.add-action");
    public static final Icon CONDITION_ADD = of("gui.lines.add-condition");

    // ---- Settings ----
    public static final Icon SETTINGS_TOPIC_RESETS = of("gui.settings.topics.resets");
    public static final Icon SETTINGS_TOPIC_DISPLAY = of("gui.settings.topics.display");
    public static final Icon SETTINGS_TOPIC_MINING = of("gui.settings.topics.mining");
    public static final Icon SETTINGS_TOPIC_DROPS = of("gui.settings.topics.drops");
    public static final Icon SETTINGS_GLOW = of("gui.settings.glow", "range", "limit", "state", "source");
    public static final Icon SETTINGS_DROP_MULTIPLIER = of("gui.settings.drop-multiplier", "multiplier", "source");
    public static final Icon SETTINGS_COUNTDOWN = of("gui.settings.countdown", "mode", "text", "who", "color",
            "style", "source");
    public static final Icon SETTINGS_WARNINGS = of("gui.settings.warnings", "state", "times", "warning",
            "reset-state", "reset", "who", "source");
    public static final Icon SETTINGS_TELEPORT = of("gui.settings.reset-teleport", "mode", "source");
    public static final Icon SETTINGS_RESET_STYLE = of("gui.settings.reset-style", "style", "time", "source");
    public static final Icon SETTINGS_DROPS_TO = of("gui.settings.drops-to", "mode", "full", "text", "source");
    public static final Icon SETTINGS_HIT_DISPLAY = of("gui.settings.hit-display", "mode", "text", "range", "source");
    public static final Icon SETTINGS_XP = of("gui.settings.xp", "xp", "source");
    public static final Icon REGENERATE = of("gui.settings.regenerate", "regenerate", "block", "placeholder", "source");
    public static final Icon SETTINGS_BREAK_REQUIRES = of("gui.settings.break-requires", "count", "source");
    public static final Icon SETTINGS_BREAK_DENIED = of("gui.settings.break-denied", "text", "mode", "time",
            "source");
    public static final Icon STEP_REGION = of("gui.step.region", "region");
    public static final Icon STEP_REFILL = of("gui.step.refill", "refill");
    public static final Icon DROPS_BLOCK = of("gui.drops.block", "block");
    public static final Icon STEP_FILL = of("gui.step.fill", "content");
    public static final Icon STEP_PATTERN = of("gui.step.pattern", "pattern");
    public static final Icon STEP_SCHEMATIC = of("gui.step.schematic");
    public static final Icon STEP_BLOCK_SETTINGS = of("gui.step.block-settings", "count");

    // ---- Confirm ----
    public static final Icon CONFIRM_DELETE = of("gui.confirm.delete", "mine");

    private Icons() {
    }

    private static Icon of(String key, String... placeholders) {
        Icon icon = new Icon(key, List.of(placeholders));
        ALL.add(icon);
        return icon;
    }

    public static List<Icon> all() {
        return Collections.unmodifiableList(ALL);
    }

    /** An item with the icon's name and lore in {@code viewer}'s language. */
    public static ItemStack item(Material material, Icon icon, Player viewer, Object... args) {
        return item(new ItemStack(material), icon, viewer, args);
    }

    public static ItemStack item(ItemStack base, Icon icon, Player viewer, Object... args) {
        TagResolver[] placeholders = Message.placeholders(icon.key(), icon.placeholders(), args);
        Component name = Lang.get().text(icon.key() + ".name", viewer, placeholders);
        List<Component> lore = Lang.get().translations().has(icon.key() + ".lore")
                ? Lang.get().lines(icon.key() + ".lore", viewer, placeholders) : List.of();
        return named(base, name, lore);
    }

    /** Makes an item glint, e.g. for a switch that is on. */
    public static ItemStack glow(ItemStack item, boolean glow) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null && glow) {
            meta.setEnchantmentGlintOverride(true);
            item.setItemMeta(meta);
        }
        return item;
    }

    public static ItemStack filler() {
        return named(new ItemStack(Material.GRAY_STAINED_GLASS_PANE), Component.empty(), List.of());
    }

    /** Glass between the name of a row and its buttons, gray or black so rows are easy to tell apart. */
    static ItemStack divider(boolean black) {
        return black ? named(new ItemStack(Material.BLACK_STAINED_GLASS_PANE), Component.empty(), List.of()) : filler();
    }

    /** Adds a line to an item's lore before the line at {@code index}, or at the end. */
    static void addLore(ItemStack item, int index, Component line) {
        List<Component> lore = new ArrayList<>(Objects.requireNonNullElse(item.lore(), List.of()));
        lore.add(Math.min(index, lore.size()),
                line.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
        item.lore(lore);
    }

    private static ItemStack named(ItemStack base, Component name, List<Component> lore) {
        ItemStack item = base.clone();
        item.setAmount(1);
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return item;
        // Item texts are italic unless said otherwise
        meta.displayName(name.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
        meta.lore(lore.stream()
                .map(line -> line.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE))
                .toList());
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }
}
