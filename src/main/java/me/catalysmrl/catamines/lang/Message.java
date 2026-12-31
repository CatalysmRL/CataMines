package me.catalysmrl.catamines.lang;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A text in the language files ({@code lang/en.yml}) with its named placeholders. Arguments are given in the order
 * the placeholders are declared; a {@link Component} argument keeps its formatting, anything else is inserted as
 * plain text (so player input can't inject formatting). A unit test checks every key exists in the bundled files.
 */
public final class Message {

    private static final List<Message> ALL = new ArrayList<>();

    // ---- Errors ----
    public static final Message SAVE_FAILED = of("error.save-failed", "mine");
    public static final Message DELETE_FAILED = of("error.delete-failed", "mine");
    public static final Message ONLY_PLAYERS = of("error.only-players");
    public static final Message NO_PERMISSION = of("error.no-permission");
    public static final Message NO_NBT_PERMISSION = of("error.no-nbt-permission");
    public static final Message NO_MINES = of("error.no-mines");
    public static final Message MINE_NOT_EXISTS = of("error.mine-not-found");
    public static final Message INVALID_TARGET = of("error.invalid-target", "target");
    public static final Message NO_PENDING_CONFIRMATION = of("error.no-pending-confirmation");
    public static final Message COMMAND_ERROR = of("error.command-failed", "target");

    // ---- Generic commands ----
    public static final Message HELP_HEADER = of("command.help.header");
    public static final Message HELP_VERSION_HOVER = of("command.help.version-hover", "version");
    public static final Message HELP_ENTRY = of("command.help.entry", "command", "description");
    public static final Message HELP_ENTRY_HOVER = of("command.help.entry-hover");
    public static final Message HELP_FOOTER = of("command.help.footer", "previous", "page", "pages", "next");
    public static final Message HELP_PREVIOUS = of("command.help.previous");
    public static final Message PAGES_FOOTER = of("command.pages.footer", "previous", "page", "pages", "next");
    public static final Message HELP_NEXT = of("command.help.next");
    public static final Message HELP_PAGE_HOVER = of("command.help.page-hover", "page");
    public static final Message HELP_NO_ACCESS = of("command.help.no-access", "version");
    public static final Message HELP_UNKNOWN_COMMAND = of("command.help.unknown-command", "command");
    public static final Message HELP_COMMAND_DESCRIPTION = of("command.help.command-description", "description");
    public static final Message HELP_DESCRIPTION = of("command.help.description");
    public static final Message HELP_USAGE = of("command.help.usage");

    public static final Message LIST_HEADER = of("command.list.header", "count");
    public static final Message LIST_ENTRY_HOVER = of("command.list.entry-hover", "mine");
    public static final Message LIST_BROKEN_HOVER = of("command.list.broken-hover", "mine");
    public static final Message LIST_ENTRY = of("command.list.entry", "mine", "display-name", "percent");
    public static final Message LIST_ENTRY_SUSPENDED = of("command.list.entry-suspended", "mine", "display-name",
            "problems");
    public static final Message LIST_ENTRY_BROKEN = of("command.list.entry-broken", "mine");
    public static final Message LIST_DESCRIPTION = of("command.list.description");
    public static final Message LIST_USAGE = of("command.list.usage");

    public static final Message STATS_HEADER = of("command.stats.header", "player", "blocks");
    public static final Message STATS_ENTRY = of("command.stats.entry", "mine", "blocks");
    public static final Message STATS_NONE = of("command.stats.none", "player");
    public static final Message STATS_UNKNOWN_PLAYER = of("command.stats.unknown-player", "player");
    public static final Message STATS_DESCRIPTION = of("command.stats.description");
    public static final Message STATS_USAGE = of("command.stats.usage");

    public static final Message TOP_HEADER = of("command.top.header");
    public static final Message TOP_HEADER_MINE = of("command.top.header-mine", "mine");
    public static final Message TOP_ENTRY = of("command.top.entry", "place", "player", "blocks");
    public static final Message TOP_EMPTY = of("command.top.empty");
    public static final Message TOP_DESCRIPTION = of("command.top.description");
    public static final Message TOP_USAGE = of("command.top.usage");

    public static final Message RELOAD_SUCCESS = of("command.reload.success", "count");
    public static final Message UPDATE_AVAILABLE = of("update.available", "version", "current");
    public static final Message RELOAD_PROBLEMS = of("command.reload.problems", "count", "files");
    public static final Message RELOAD_SUSPENDED = of("command.reload.suspended", "mine");
    public static final Message RELOAD_BROKEN = of("command.reload.broken", "mine");
    public static final Message RELOAD_PROBLEM = of("command.reload.problem", "problem");
    public static final Message RELOAD_MORE = of("command.reload.more", "count");
    public static final Message RELOAD_MINE_LOADED = of("command.reload.mine-loaded", "mine");
    public static final Message RELOAD_MINE_REMOVED = of("command.reload.mine-removed", "mine");
    public static final Message RELOAD_MINE_NOT_FOUND = of("command.reload.mine-not-found", "mine");
    public static final Message RELOAD_DEFAULTS = of("command.reload.defaults");
    public static final Message RELOAD_ITEMS = of("command.reload.items");
    public static final Message RELOAD_RULES = of("command.reload.rules");
    public static final Message RELOAD_TABLES = of("command.reload.tables");
    public static final Message RELOAD_LANG = of("command.reload.lang");
    public static final Message VERSION_HEADER = of("command.version.header");
    public static final Message VERSION_LINE = of("command.version.line", "name", "value");
    public static final Message VERSION_COPY = of("command.version.copy");
    public static final Message VERSION_DESCRIPTION = of("command.version.description");
    public static final Message VERSION_USAGE = of("command.version.usage");
    public static final Message RELOAD_DESCRIPTION = of("command.reload.description");
    public static final Message RELOAD_USAGE = of("command.reload.usage");

    public static final Message ITEM_LIST_HEADER = of("command.item.list-header", "count");
    public static final Message ITEM_LIST_ENTRY = of("command.item.list-entry", "name", "item");
    public static final Message ITEM_LIST_EMPTY = of("command.item.list-empty");
    public static final Message ITEM_SAVED = of("command.item.saved", "name");
    public static final Message ITEM_REPLACED = of("command.item.replaced", "name");
    public static final Message ITEM_DELETED = of("command.item.deleted", "name");
    public static final Message ITEM_GIVEN = of("command.item.given", "amount", "name", "player");
    public static final Message ITEM_NOT_FOUND = of("command.item.not-found", "name");
    public static final Message ITEM_INVALID_NAME = of("command.item.invalid-name", "name");
    public static final Message ITEM_EMPTY_HAND = of("command.item.empty-hand");
    public static final Message ITEM_DESCRIPTION = of("command.item.description");
    public static final Message ITEM_USAGE = of("command.item.usage");

    public static final Message CONFIRM_HEADER = of("command.confirm.header", "count");
    public static final Message CONFIRM_FOOTER = of("command.confirm.footer");
    public static final Message CONFIRM_DESCRIPTION = of("command.confirm.description");
    public static final Message CONFIRM_USAGE = of("command.confirm.usage");

    public static final Message UNDO_EMPTY = of("command.undo.empty");
    public static final Message UNDO_SUCCESS = of("command.undo.success", "count", "change");
    public static final Message UNDO_DESCRIPTION = of("command.undo.description");
    public static final Message UNDO_USAGE = of("command.undo.usage");

    public static final Message REDO_EMPTY = of("command.redo.empty");
    public static final Message REDO_SUCCESS = of("command.redo.success", "count", "change");
    public static final Message REDO_DESCRIPTION = of("command.redo.description");
    public static final Message REDO_USAGE = of("command.redo.usage");

    // ---- Mine commands ----
    public static final Message CREATE_MINE_EXISTS = of("command.create.mine-exists", "mine");
    public static final Message CREATE_INCOMPLETE_REGION = of("command.create.incomplete-region");
    public static final Message CREATE_UNSUPPORTED_SELECTION = of("command.create.unsupported-selection");
    public static final Message CREATE_INVALID_NAME = of("command.create.invalid-name");
    public static final Message CREATE_INVALID_SCHEMATIC = of("command.create.invalid-schematic", "schematic");
    public static final Message CREATE_SCHEMATIC_COPY_FAILED = of("command.create.schematic-copy-failed", "schematic");
    public static final Message CREATE_CLIPBOARD_EMPTY = of("command.create.clipboard-empty");
    public static final Message CREATE_CLIPBOARD_TRANSFORM = of("command.create.clipboard-transform");
    public static final Message CREATE_CLIPBOARD_SAVE_FAILED = of("command.create.clipboard-save-failed");
    public static final Message CREATE_CLIPBOARD_SAVED = of("command.create.clipboard-saved", "file");
    public static final Message CREATE_SUCCESS = of("command.create.success", "mine");
    public static final Message CREATE_DESCRIPTION = of("command.create.description");
    public static final Message CREATE_USAGE = of("command.create.usage");

    public static final Message DELETE_SUCCESS = of("command.delete.success", "mine");
    public static final Message DELETE_DESCRIPTION = of("command.delete.description");
    public static final Message DELETE_USAGE = of("command.delete.usage");

    public static final Message RENAME_SUCCESS = of("command.rename.success", "mine", "new-name");
    public static final Message RENAME_VARIANT_SUCCESS = of("command.rename.variant-success", "mine", "variant",
            "new-name");
    public static final Message RENAME_VARIANT_EXISTS = of("command.rename.variant-exists", "variant");
    public static final Message RENAME_DESCRIPTION = of("command.rename.description");
    public static final Message RENAME_USAGE = of("command.rename.usage");

    public static final Message DISPLAYNAME_SUCCESS = of("command.displayname.success", "mine", "display-name");
    public static final Message DISPLAYNAME_DESCRIPTION = of("command.displayname.description");
    public static final Message DISPLAYNAME_USAGE = of("command.displayname.usage");

    public static final Message INFO_HEADER = of("command.info.header", "mine", "display-name");
    public static final Message INFO_REGION = of("command.info.region", "region", "shape", "world");
    public static final Message INFO_REGION_HOVER = of("command.info.region-hover", "region");
    public static final Message INFO_REGION_HERE = of("command.info.region-here");
    public static final Message INFO_HERE_HEADER = of("command.info.here-header");
    public static final Message INFO_NOT_IN_MINE = of("command.info.not-in-mine");
    public static final Message INFO_VARIANT = of("command.info.variant", "variant", "weight", "steps");
    public static final Message INFO_STEP = of("command.info.step", "region", "content");
    public static final Message INFO_RESET = of("command.info.reset", "conditions");
    public static final Message INFO_STATE = of("command.info.state", "left", "total", "percent", "next");
    public static final Message INFO_NEXT_VARIANT = of("command.info.next-variant", "variant");
    public static final Message INFO_PROBLEM = of("command.info.problem", "problem");
    public static final Message INFO_TIME_IN = of("command.info.time.in", "time");
    public static final Message INFO_TIME_RESETTING = of("command.info.time.resetting");
    public static final Message INFO_TIME_NONE = of("command.info.time.none");
    public static final Message INFO_RESET_MANUAL = of("command.info.reset-conditions.manual");
    public static final Message INFO_RESET_TIMER = of("command.info.reset-conditions.timer", "time");
    public static final Message INFO_RESET_REMAINING = of("command.info.reset-conditions.remaining", "amount");
    public static final Message INFO_CONTENT_EMPTY = of("command.info.content.empty");
    public static final Message INFO_CONTENT_PATTERN = of("command.info.content.pattern", "pattern");
    public static final Message INFO_CONTENT_SCHEMATIC = of("command.info.content.schematic");
    public static final Message INFO_DESCRIPTION = of("command.info.description");
    public static final Message INFO_USAGE = of("command.info.usage");

    public static final Message RESET_SUCCESS = of("command.reset.success", "mine");
    public static final Message RESET_ALREADY = of("command.reset.already-resetting", "mine");
    public static final Message RESET_CANCELLED = of("command.reset.cancelled", "mine");
    public static final Message RESET_FAILED = of("command.reset.failed", "mine", "reason");
    public static final Message RESET_DESCRIPTION = of("command.reset.description");
    public static final Message RESET_USAGE = of("command.reset.usage");

    public static final Message SET_INVALID_BLOCKSTATE = of("command.set.invalid-block", "block");
    public static final Message SET_PATTERN_STEP = of("command.set.pattern-step", "target");
    public static final Message SET_NO_STEP = of("command.set.no-step", "target");
    public static final Message SET_SUCCESS = of("command.set.success", "target", "block", "weight", "total");
    public static final Message SET_DESCRIPTION = of("command.set.description");
    public static final Message SET_USAGE = of("command.set.usage");

    public static final Message UNSET_NOT_FOUND = of("command.unset.not-found", "target", "block");
    public static final Message UNSET_SUCCESS = of("command.unset.success", "target", "block");
    public static final Message UNSET_ALL = of("command.unset.all", "target");
    public static final Message UNSET_EMPTY = of("command.unset.empty", "target");
    public static final Message UNSET_DESCRIPTION = of("command.unset.description");
    public static final Message UNSET_USAGE = of("command.unset.usage");

    public static final Message REGION_ADDED = of("command.region.added", "mine", "region", "type");
    public static final Message REGION_REMOVED = of("command.region.removed", "mine", "region");
    public static final Message REGION_EXISTS = of("command.region.exists", "mine", "region");
    public static final Message REGION_RENAMED = of("command.region.renamed", "mine", "region", "new-name");
    public static final Message REGION_LAST = of("command.region.last", "mine");
    public static final Message REGION_IN_USE = of("command.region.in-use", "region", "variants");
    public static final Message COPY_SUCCESS = of("command.copy.success", "mine", "copy");
    public static final Message COPY_FAILED = of("command.copy.failed", "mine", "reason");
    public static final Message COPY_SCHEMATIC = of("command.copy.schematic", "mine");
    public static final Message COPY_DESCRIPTION = of("command.copy.description");
    public static final Message COPY_USAGE = of("command.copy.usage");
    public static final Message HOLOGRAM_ADDED = of("command.hologram.added", "mine");
    public static final Message HOLOGRAM_REMOVED = of("command.hologram.removed", "mine");
    public static final Message HOLOGRAM_NONE_NEAR = of("command.hologram.none-near", "mine", "distance");
    public static final Message HOLOGRAM_TEXT = of("command.hologram.text", "mine");
    public static final Message HOLOGRAM_TEXT_DEFAULT = of("command.hologram.text-default", "mine");
    public static final Message HOLOGRAM_MOVED = of("command.hologram.moved", "mine");
    public static final Message HOLOGRAM_NO_NUMBER = of("command.hologram.no-number", "mine", "number", "count");
    public static final Message HOLOGRAM_CLICK_HINT = of("command.hologram.click-hint");
    public static final Message HOLOGRAM_PRESET = of("command.hologram.preset", "mine", "preset");
    public static final Message HOLOGRAM_PRESET_NONE = of("command.hologram.preset-none", "mine");
    public static final Message HOLOGRAM_UNKNOWN_PRESET = of("command.hologram.unknown-preset", "preset", "presets");
    public static final Message HOLOGRAM_DESCRIPTION = of("command.hologram.description");
    public static final Message HOLOGRAM_USAGE = of("command.hologram.usage");
    public static final Message SELECT_SUCCESS = of("command.select.success", "mine", "region");
    public static final Message SELECT_BOX = of("command.select.box", "mine", "region");
    public static final Message SELECT_CUT = of("command.select.cut", "mine", "region", "from", "to");
    public static final Message SELECT_FAILED = of("command.select.failed", "mine", "reason");
    public static final Message SELECT_DESCRIPTION = of("command.select.description");
    public static final Message SELECT_USAGE = of("command.select.usage");
    public static final Message SHOW_SHOWN = of("command.show.shown", "target", "seconds");
    public static final Message SHOW_HIDDEN = of("command.show.hidden");
    public static final Message SHOW_FAILED = of("command.show.failed", "mine", "reason");
    public static final Message SHOW_DESCRIPTION = of("command.show.description");
    public static final Message SHOW_USAGE = of("command.show.usage");
    public static final Message VAR_SET = of("command.var.set", "variable", "value");
    public static final Message VAR_SET_FOR = of("command.var.set-for", "variable", "value", "time");
    public static final Message VAR_VALUE = of("command.var.value", "variable", "value");
    public static final Message VAR_VALUE_FOR = of("command.var.value-for", "variable", "value", "time");
    public static final Message VAR_NOT_SET = of("command.var.not-set", "variable");
    public static final Message VAR_DELETED = of("command.var.deleted", "variable");
    public static final Message VAR_CLEARED = of("command.var.cleared", "variable", "count");
    public static final Message VAR_INVALID = of("command.var.invalid", "reason");
    public static final Message VAR_NEEDS_MINE = of("command.var.needs-mine", "variable");
    public static final Message VAR_NEEDS_PLAYER = of("command.var.needs-player", "variable");
    public static final Message VAR_NEEDS_BOTH = of("command.var.needs-both", "variable");
    public static final Message VAR_TOO_MANY = of("command.var.too-many", "variable");
    public static final Message VAR_UNKNOWN_PLAYER = of("command.var.unknown-player", "player");
    public static final Message VAR_BAD_TIME = of("command.var.bad-time", "time");
    public static final Message VAR_NOT_A_NUMBER = of("command.var.not-a-number", "variable", "value");
    public static final Message VAR_DESCRIPTION = of("command.var.description");
    public static final Message VAR_USAGE = of("command.var.usage");
    public static final Message REGION_CUT = of("command.region.cut", "mine", "region", "from", "to");
    public static final Message REGION_UNCUT = of("command.region.uncut", "mine", "region");
    public static final Message REGION_CUT_NOT_SPHERE = of("command.region.cut-not-sphere");
    public static final Message REGION_CUT_EVERYTHING = of("command.region.cut-everything", "region", "from", "to");
    public static final Message VARIANT_ADDED = of("command.variant.added", "mine", "variant");
    public static final Message VARIANT_COPIED = of("command.variant.copied", "mine", "variant", "copy-of");
    public static final Message VARIANT_NOT_FOUND = of("command.variant.not-found", "mine", "variant");
    public static final Message VARIANT_LAST = of("command.variant.last", "mine");
    public static final Message VARIANT_REMOVED = of("command.variant.removed", "mine", "variant");
    public static final Message VARIANT_WEIGHT = of("command.variant.weight", "target", "weight");
    public static final Message VARIANT_DESCRIPTION = of("command.variant.description");
    public static final Message VARIANT_USAGE = of("command.variant.usage");
    public static final Message REGION_DESCRIPTION = of("command.region.description");
    public static final Message REGION_USAGE = of("command.region.usage");
    public static final Message PATTERN_SUCCESS = of("command.pattern.success", "target", "pattern");
    public static final Message PATTERN_ADDED = of("command.pattern.added", "mine", "variant", "region", "pattern");
    public static final Message PATTERN_INVALID = of("command.pattern.invalid", "pattern", "reason");
    public static final Message PATTERN_DESCRIPTION = of("command.pattern.description");
    public static final Message PATTERN_USAGE = of("command.pattern.usage");

    public static final Message REDEFINE_SUCCESS = of("command.redefine.success", "region");
    public static final Message REDEFINE_DESCRIPTION = of("command.redefine.description");
    public static final Message REDEFINE_USAGE = of("command.redefine.usage");

    public static final Message TIMER_INVALID_FORMAT = of("command.timer.invalid-time", "time");
    public static final Message TIMER_SUCCESS = of("command.timer.success", "mine", "time");
    public static final Message TIMER_OFF = of("command.timer.disabled", "mine");
    public static final Message TIMER_DESCRIPTION = of("command.timer.description");
    public static final Message TIMER_USAGE = of("command.timer.usage");

    public static final Message REMAINING_SUCCESS = of("command.remaining.success", "mine", "amount");
    public static final Message REMAINING_INVALID = of("command.remaining.invalid", "input");
    public static final Message REMAINING_OFF = of("command.remaining.disabled", "mine");
    public static final Message REMAINING_DESCRIPTION = of("command.remaining.description");
    public static final Message REMAINING_USAGE = of("command.remaining.usage");

    public static final Message WORLDGUARD_CREATED = of("command.worldguard.created", "mine", "regions");
    public static final Message WORLDGUARD_UPDATED = of("command.worldguard.updated", "mine", "regions");
    public static final Message WORLDGUARD_REMOVED = of("command.worldguard.removed", "mine", "regions");
    public static final Message WORLDGUARD_NONE = of("command.worldguard.none", "mine");
    public static final Message WORLDGUARD_FAILED = of("command.worldguard.failed", "mine", "problem");
    public static final Message WORLDGUARD_NOT_INSTALLED = of("command.worldguard.not-installed");
    public static final Message WORLDGUARD_DESCRIPTION = of("command.worldguard.description");
    public static final Message WORLDGUARD_USAGE = of("command.worldguard.usage");

    public static final Message TELEPORT_SUCCESS = of("command.teleport.success", "mine");
    public static final Message TELEPORT_SUCCESS_OTHER = of("command.teleport.success-other", "player", "mine");
    public static final Message TELEPORT_FAILED = of("command.teleport.failed", "mine", "reason");
    public static final Message TELEPORT_DESCRIPTION = of("command.teleport.description");
    public static final Message TELEPORT_USAGE = of("command.teleport.usage");


    // ---- GUI (item texts are in gui/Icons) ----
    public static final Message GUI_TITLE_LIST = of("gui.list.title");
    public static final Message GUI_TITLE_MINE = of("gui.mine.title", "mine");
    public static final Message GUI_TITLE_RESET_CONDITIONS = of("gui.reset-conditions.title", "mine");
    public static final Message GUI_SORT_NEWEST = of("gui.value.sort-newest");
    public static final Message GUI_SORT_OLDEST = of("gui.value.sort-oldest");
    public static final Message GUI_SORT_NAME = of("gui.value.sort-name");
    public static final Message GUI_SORT_CUSTOM = of("gui.value.sort-custom");
    public static final Message GUI_WINDOW_SAVE = of("gui.window.save");
    public static final Message GUI_WINDOW_CANCEL = of("gui.window.cancel");
    public static final Message GUI_WINDOW_TYPE = of("gui.window.type");
    public static final Message GUI_WINDOW_MIX = of("gui.window.mix");
    public static final Message GUI_WINDOW_PREVIEW = of("gui.window.preview");
    public static final Message GUI_WINDOW_BACK = of("gui.window.back");
    public static final Message GUI_WINDOW_MIXING = of("gui.window.mixing", "color");
    public static final Message GUI_WINDOW_PART = of("gui.window.part", "field", "part");
    public static final Message GUI_WINDOW_VALUE = of("gui.window.value");
    public static final Message GUI_WINDOW_AT_LEAST = of("gui.window.at-least");
    public static final Message GUI_WINDOW_AT_MOST = of("gui.window.at-most");
    public static final Message GUI_WINDOW_HOURS = of("gui.window.hours");
    public static final Message GUI_WINDOW_MINUTES = of("gui.window.minutes");
    public static final Message GUI_WINDOW_SECONDS = of("gui.window.seconds");
    public static final Message GUI_WINDOW_RED = of("gui.window.red");
    public static final Message GUI_WINDOW_GREEN = of("gui.window.green");
    public static final Message GUI_WINDOW_BLUE = of("gui.window.blue");
    public static final Message GUI_WINDOW_SOLID = of("gui.window.solid");
    public static final Message GUI_WINDOW_DEFAULT = of("gui.window.default");
    public static final Message GUI_WINDOW_NONE = of("gui.window.none");
    public static final Message GUI_WINDOW_OFF = of("gui.window.switched-off");
    public static final Message GUI_WINDOW_VANILLA = of("gui.window.vanilla");
    public static final Message GUI_WINDOW_NO_XP = of("gui.window.no-xp");
    public static final Message GUI_WINDOW_ITEM_COLOR = of("gui.window.item-color");
    public static final Message GUI_WINDOW_ITEM_NAME = of("gui.window.item-name");
    public static final Message GUI_WINDOW_UNTIL_TAKEN = of("gui.window.until-taken");
    public static final Message GUI_WINDOW_SCATTERED = of("gui.window.scattered");
    public static final Message GUI_WINDOW_FULLY_MINED = of("gui.window.fully-mined");
    public static final Message GUI_WINDOW_MINE_ICON = of("gui.window.mine-icon");
    public static final Message GUI_WINDOW_VARIANT_ICON = of("gui.window.variant-icon");
    public static final Message GUI_WINDOW_NEXT_VARIANT_ICON = of("gui.window.next-variant-icon");
    public static final Message GUI_WINDOW_WARNING_TEXT = of("gui.window.warning-text");
    public static final Message GUI_WINDOW_RESET_TEXT = of("gui.window.reset-text");
    public static final Message GUI_WINDOW_TIMES = of("gui.window.times");
    public static final Message GUI_WINDOW_STYLE = of("gui.window.style");
    public static final Message GUI_WINDOW_FILL_TIME = of("gui.window.fill-time");
    public static final Message GUI_WINDOW_SHOWN_AS = of("gui.window.shown-as");
    public static final Message GUI_WINDOW_GLOW_RANGE = of("gui.window.glow-range");
    public static final Message GUI_WINDOW_GLOW_LIMIT = of("gui.window.glow-limit");
    public static final Message GUI_WINDOW_GLOW_IN_MINE = of("gui.window.glow-in-mine");
    public static final Message GUI_WINDOW_DENIED_TEXT = of("gui.window.denied-text");
    public static final Message GUI_WINDOW_SHOWN_IN = of("gui.window.shown-in");
    public static final Message GUI_WINDOW_COOLDOWN = of("gui.window.cooldown");
    public static final Message GUI_WINDOW_HIT_RANGE = of("gui.window.hit-range");
    public static final Message GUI_WINDOW_FULL_INVENTORY = of("gui.window.full-inventory");
    public static final Message GUI_WINDOW_REGENERATE_WHEN = of("gui.window.regenerate-when");
    public static final Message GUI_WINDOW_REGENERATE_TIME = of("gui.window.regenerate-time");
    public static final Message GUI_WINDOW_REGENERATE_BLOCK = of("gui.window.regenerate-block");
    public static final Message GUI_WINDOW_REGENERATE_PLACEHOLDER = of("gui.window.regenerate-placeholder");
    public static final Message GUI_WINDOW_REGENERATE_OFF = of("gui.window.regenerate-off");
    public static final Message GUI_WINDOW_REGENERATE_AFTER = of("gui.window.regenerate-after");
    public static final Message GUI_WINDOW_WHO = of("gui.window.who");
    public static final Message GUI_WINDOW_WHO_IN_MINE = of("gui.window.who-in-mine");
    public static final Message GUI_WINDOW_WHO_NEAR = of("gui.window.who-near");
    public static final Message GUI_WINDOW_WHO_WORLD = of("gui.window.who-world");
    public static final Message GUI_WINDOW_WHO_SERVER = of("gui.window.who-server");
    public static final Message GUI_WINDOW_WHO_DISTANCE = of("gui.window.who-distance");
    public static final Message GUI_WINDOW_ALIGN = of("gui.window.align");
    public static final Message GUI_WINDOW_BRIGHTNESS = of("gui.window.brightness");
    public static final Message GUI_WINDOW_DISPLAY_NAME = of("gui.window.display-name");
    public static final Message GUI_WINDOW_ENABLE_RESET_MESSAGE = of("gui.window.enable-reset-message");
    public static final Message GUI_WINDOW_ENABLE_WARNINGS = of("gui.window.enable-warnings");
    public static final Message GUI_WINDOW_FLOAT = of("gui.window.float");
    public static final Message GUI_WINDOW_FLOAT_HEIGHT = of("gui.window.float-height");
    public static final Message GUI_WINDOW_FLOAT_TIME = of("gui.window.float-time");
    public static final Message GUI_WINDOW_NAME = of("gui.window.name");
    public static final Message GUI_WINDOW_OPACITY = of("gui.window.opacity");
    public static final Message GUI_WINDOW_OUTLINE = of("gui.window.outline");
    public static final Message GUI_WINDOW_OUTLINE_WIDTH = of("gui.window.outline-width");
    public static final Message GUI_WINDOW_PICK_COLOR = of("gui.window.pick-color");
    public static final Message GUI_WINDOW_PRESET = of("gui.window.preset");
    public static final Message GUI_WINDOW_SEE_THROUGH = of("gui.window.see-through");
    public static final Message GUI_WINDOW_SHADOW = of("gui.window.shadow");
    public static final Message GUI_WINDOW_SIZE = of("gui.window.size");
    public static final Message GUI_WINDOW_SPACING = of("gui.window.spacing");
    public static final Message GUI_WINDOW_SPIN = of("gui.window.spin");
    public static final Message GUI_WINDOW_SPIN_TIME = of("gui.window.spin-time");
    public static final Message GUI_WINDOW_TEXT = of("gui.window.text");
    public static final Message GUI_WINDOW_VIEW_RANGE = of("gui.window.view-range");
    public static final Message GUI_PROMPT_HOLOGRAM_BRIGHTNESS = of("gui.input.hologram-brightness", "min", "max");
    public static final Message GUI_WINDOW_WHO_LIST = of("gui.window.who-list");
    public static final Message GUI_WINDOW_BAR_COLOR = of("gui.window.bar-color");
    public static final Message GUI_WINDOW_BAR_STYLE = of("gui.window.bar-style");
    public static final Message GUI_WINDOW_DROPS_TO = of("gui.window.drops-to");
    public static final Message GUI_WHO_NEAR = of("gui.value.who-near", "distance");
    public static final Message GUI_FORM_HEADER = of("gui.form.header", "name");
    public static final Message GUI_FORM_LINE = of("gui.form.line", "field", "value", "buttons");
    public static final Message GUI_FORM_END = of("gui.form.end", "save", "cancel");
    public static final Message GUI_FORM_CHANGE = of("gui.form.change");
    public static final Message GUI_FORM_TYPE = of("gui.form.type");
    public static final Message GUI_FORM_SAVE = of("gui.form.save");
    public static final Message GUI_FORM_ASK = of("gui.form.ask", "field");
    public static final Message GUI_FORM_ASK_TEXT = of("gui.form.ask-text", "field");
    public static final Message GUI_INVALID_TIME = of("gui.input.invalid-time", "input");
    public static final Message GUI_SHOW_ALL = of("gui.value.show-all");
    public static final Message GUI_SHOW_WORLD = of("gui.value.show-world");
    public static final Message GUI_SHOW_PROBLEMS = of("gui.value.show-problems");
    public static final Message GUI_PROMPT_SEARCH = of("gui.input.search");
    public static final Message GUI_PROMPT_MINE_NAME = of("gui.input.mine-name");
    public static final Message GUI_TITLE_SETTINGS = of("gui.settings.title", "mine");
    public static final Message GUI_TITLE_CONFIRM = of("gui.confirm.title");
    public static final Message GUI_ON = of("gui.value.enabled");
    public static final Message GUI_OFF = of("gui.value.disabled");
    public static final Message GUI_SOURCE_MINE = of("gui.value.source-mine");
    public static final Message GUI_SOURCE_DEFAULTS = of("gui.value.source-defaults");
    public static final Message GUI_SOURCE_STEP = of("gui.value.source-step");
    public static final Message GUI_SOURCE_MINE_SETTINGS = of("gui.value.source-mine-settings");
    public static final Message GUI_REGENERATE_NONE = of("gui.value.regenerate-none");
    public static final Message GUI_REGENERATE_INSTANT = of("gui.value.regenerate-instant");
    public static final Message GUI_REGENERATE_AFTER = of("gui.value.regenerate-after", "time");
    public static final Message GUI_REGENERATE_ROLL = of("gui.value.regenerate-roll");
    public static final Message GUI_REGENERATE_SAME = of("gui.value.regenerate-same");
    public static final Message GUI_REGENERATE_NO_PLACEHOLDER = of("gui.value.regenerate-no-placeholder");
    public static final Message GUI_ICON_OWN = of("gui.value.icon-own");
    public static final Message GUI_ICON_AUTO = of("gui.value.icon-auto");
    public static final Message GUI_TELEPORT_TOP = of("gui.value.teleport-top");
    public static final Message GUI_TELEPORT_NONE = of("gui.value.teleport-none");
    public static final Message GUI_TELEPORT_LOCATION = of("gui.value.teleport-location", "location");
    public static final Message GUI_DROPS_GROUND = of("gui.value.drops-ground");
    public static final Message GUI_DROPS_INVENTORY = of("gui.value.drops-inventory");
    public static final Message GUI_FULL_INVENTORY_DROP = of("gui.value.full-inventory-drop");
    public static final Message GUI_FULL_INVENTORY_OWNED = of("gui.value.full-inventory-owned");
    public static final Message GUI_FULL_INVENTORY_STOP = of("gui.value.full-inventory-stop");
    public static final Message GUI_DENIED_CHAT = of("gui.value.denied-chat");
    public static final Message GUI_DENIED_ACTIONBAR = of("gui.value.denied-actionbar");
    public static final Message GUI_DENIED_SUBTITLE = of("gui.value.denied-subtitle");
    public static final Message GUI_HIT_DISPLAY_TEXT = of("gui.value.hit-display-text");
    public static final Message GUI_HIT_DISPLAY_BOSSBAR = of("gui.value.hit-display-bossbar");
    public static final Message GUI_HIT_DISPLAY_ACTIONBAR = of("gui.value.hit-display-actionbar");
    public static final Message GUI_HIT_DISPLAY_NONE = of("gui.value.hit-display-none");
    public static final Message GUI_COUNTDOWN_ACTIONBAR = of("gui.value.countdown-actionbar");
    public static final Message GUI_COUNTDOWN_BOSSBAR = of("gui.value.countdown-bossbar");
    public static final Message GUI_COUNTDOWN_NONE = of("gui.value.countdown-none");
    public static final Message GUI_RESET_INSTANT = of("gui.value.reset-instant");
    public static final Message GUI_RESET_RISING = of("gui.value.reset-rising");
    public static final Message GUI_RESET_FALLING = of("gui.value.reset-falling");
    public static final Message GUI_RESET_FROM_NORTH = of("gui.value.reset-from-north");
    public static final Message GUI_RESET_FROM_EAST = of("gui.value.reset-from-east");
    public static final Message GUI_RESET_FROM_SOUTH = of("gui.value.reset-from-south");
    public static final Message GUI_RESET_FROM_WEST = of("gui.value.reset-from-west");
    public static final Message GUI_RESET_OUTWARD = of("gui.value.reset-outward");
    public static final Message GUI_RESET_INWARD = of("gui.value.reset-inward");
    public static final Message GUI_RESET_RANDOM = of("gui.value.reset-random");
    public static final Message GUI_INPUT_HINT = of("gui.input.hint", "cancel");
    public static final Message GUI_INPUT_CANCELLED = of("gui.input.cancelled");
    public static final Message GUI_INPUT_TIMEOUT = of("gui.input.timeout");
    public static final Message GUI_PROMPT_TIMER = of("gui.input.timer");
    public static final Message GUI_PROMPT_REMAINING = of("gui.input.remaining");
    public static final Message GUI_INVALID_TIMES = of("gui.input.invalid-times", "input");
    public static final Message GUI_TITLE_VARIANTS = of("gui.variants.title", "mine");
    public static final Message GUI_TITLE_VARIANT = of("gui.variant.title", "mine", "variant");
    public static final Message GUI_TITLE_REGIONS = of("gui.regions.title", "mine");
    public static final Message GUI_TITLE_REGIONS_EDIT = of("gui.regions.title-edit", "mine");
    public static final Message GUI_PROMPT_REGION_NAME = of("gui.input.region-name");
    public static final Message GUI_REGION_CUT = of("gui.regions.cut", "from", "to");
    public static final Message GUI_REGION_WHOLE = of("gui.regions.whole");
    public static final Message GUI_PROMPT_PATTERN = of("gui.input.pattern");
    public static final Message GUI_TITLE_STEP_TYPE = of("gui.step-type.title", "region");
    public static final Message GUI_SELECT_NEW_REGION = of("gui.regions.select-new", "region", "confirm", "clipboard", "back");
    public static final Message GUI_SELECT_REDEFINE = of("gui.regions.select-redefine", "region", "confirm", "back");
    public static final Message GUI_SELECT_MOVE_SCHEMATIC = of("gui.regions.select-move", "region", "confirm", "back");
    public static final Message GUI_BUTTON_CONFIRM = of("gui.button.confirm");
    public static final Message GUI_BUTTON_BACK = of("gui.button.back");
    public static final Message GUI_BUTTON_CLIPBOARD = of("gui.button.clipboard");
    public static final Message GUI_BUTTON_ADD = of("gui.button.add");
    public static final Message GUI_LOOK_AT_BLOCK = of("gui.blocks.look-at", "add", "back");
    public static final Message GUI_LOOK_NO_BLOCK = of("gui.blocks.look-no-block");
    public static final Message GUI_BUTTON_CANCEL = of("gui.button.cancel");
    public static final Message GUI_TITLE_BLOCKS = of("gui.blocks.title", "mine", "variant", "region");
    public static final Message GUI_PROMPT_VARIANT_NAME = of("gui.input.variant-name");
    public static final Message GUI_PROMPT_VARIANT_RENAME = of("gui.input.variant-rename", "variant");
    public static final Message GUI_PROMPT_ADD_BLOCK = of("gui.input.add-block");
    public static final Message GUI_INPUT_TAB = of("gui.input.tab");
    public static final Message GUI_INPUT_SIMILAR = of("gui.input.similar", "typed", "options");
    public static final Message GUI_WINDOW_SIMILAR = of("gui.window.similar", "typed");
    public static final Message GUI_WINDOW_TARGETER = of("gui.window.targeter");
    public static final Message GUI_WINDOW_HOVER = of("gui.window.hover");
    public static final Message GUI_WINDOW_HOVER_TARGET = of("gui.window.hover-target");
    public static final Message GUI_CATALOG_MESSAGES = of("gui.catalog.messages");
    public static final Message GUI_CATALOG_EFFECTS = of("gui.catalog.effects");
    public static final Message GUI_CATALOG_REWARDS = of("gui.catalog.rewards");
    public static final Message GUI_CATALOG_ITEMS = of("gui.catalog.items");
    public static final Message GUI_CATALOG_PLAYERS = of("gui.catalog.players");
    public static final Message GUI_CATALOG_MINE = of("gui.catalog.mine");
    public static final Message GUI_CATALOG_WORLD = of("gui.catalog.world");
    public static final Message GUI_CATALOG_PLACE = of("gui.catalog.place");
    public static final Message GUI_CATALOG_FLOW = of("gui.catalog.flow");
    public static final Message GUI_CATALOG_OTHER = of("gui.catalog.other");
    public static final Message GUI_CATALOG_TARGET_PLAYERS = of("gui.catalog.target-players");
    public static final Message GUI_CATALOG_TARGET_PLACES = of("gui.catalog.target-places");
    public static final Message GUI_CATALOG_PLUGINS = of("gui.catalog.plugins");
    public static final Message GUI_CATALOG_LINE = of("gui.catalog.line", "group", "names");
    public static final Message GUI_CATALOG_EXAMPLE = of("gui.catalog.example", "line");
    public static final Message GUI_CATALOG_CLICK = of("gui.catalog.click");
    public static final Message GUI_CATALOG_CLICK_ADD = of("gui.catalog.click-add");
    public static final Message GUI_PROMPT_BLOCK = of("gui.input.block", "block");
    public static final Message GUI_BLOCK_EXISTS = of("gui.blocks.exists", "block");
    public static final Message GUI_TITLE_STEP = of("gui.step.title", "variant", "number");
    public static final Message GUI_STEP_PATTERN_DROPPED = of("gui.step.pattern-dropped");
    public static final Message GUI_SETTING_NONE = of("gui.settings.none");
    public static final Message GUI_TITLE_BREAK_REQUIRES = of("gui.settings.break-requires-title", "mine");
    public static final Message GUI_PROMPT_WEIGHT = of("gui.input.weight");
    public static final Message GUI_INVALID_NUMBER = of("gui.input.invalid-number", "input");
    public static final Message GUI_INVALID_RANGE = of("gui.input.invalid-range", "input", "min", "max");
    public static final Message GUI_VARIANT_EXISTS = of("gui.variants.exists", "variant");
    public static final Message GUI_LAST_VARIANT = of("gui.variants.last");
    public static final Message GUI_CONTENT_BLOCKS = of("gui.variant.content-blocks", "count");
    public static final Message GUI_CONTENT_PATTERN = of("gui.variant.content-pattern", "pattern");
    public static final Message GUI_CONTENT_SCHEMATIC = of("gui.variant.content-schematic");
    public static final Message GUI_REPLACE_ALL = of("gui.variant.replace-all");
    public static final Message GUI_REPLACE_AIR = of("gui.variant.replace-air");
    public static final Message GUI_BLOCK_DROPS_VANILLA = of("gui.blocks.drops-vanilla");
    public static final Message GUI_BLOCK_DROPS_NONE = of("gui.blocks.drops-none");
    public static final Message GUI_BLOCK_DROPS_CUSTOM = of("gui.blocks.drops-custom");
    public static final Message GUI_BLOCK_DROPS_BOTH = of("gui.blocks.drops-both");
    public static final Message GUI_BLOCK_HAS_RULES = of("gui.blocks.has-rules");
    public static final Message GUI_BLOCK_MATCHED_BY = of("gui.blocks.matched-by", "mode");
    public static final Message GUI_BLOCK_VEIN = of("gui.blocks.vein", "size");
    public static final Message GUI_BLOCK_HITS = of("gui.blocks.hits", "hits");
    public static final Message GUI_BLOCK_HARDNESS = of("gui.blocks.hardness", "hardness");
    public static final Message GUI_BLOCK_XP = of("gui.blocks.xp", "xp");
    public static final Message GUI_NOT_A_BLOCK = of("gui.blocks.not-a-block");
    public static final Message GUI_TITLE_DROPS = of("gui.drops.title", "block");
    public static final Message GUI_TITLE_MINE_DROPS = of("gui.drops.mine-title", "mine");
    public static final Message GUI_TITLE_BLOCK_SETTINGS = of("gui.block-settings.title", "mine");
    public static final Message GUI_TITLE_DROP = of("gui.drop.title", "item");
    public static final Message GUI_TITLE_HOLOGRAMS = of("gui.holograms.title", "mine");
    public static final Message GUI_TITLE_HOLOGRAM_LINES = of("gui.holograms.lines-title", "number");
    public static final Message GUI_HOLOGRAM_DEFAULT_LINES = of("gui.holograms.default-lines");
    public static final Message GUI_TITLE_HOLOGRAM = of("gui.hologram.title", "number", "mine");
    public static final Message GUI_TITLE_HOLOGRAM_LINE = of("gui.hologram.line-title", "line", "number");
    public static final Message GUI_TITLE_HOLOGRAM_FRAMES = of("gui.hologram.frames-title", "line");
    public static final Message GUI_HOLOGRAM_SOURCE_OWN = of("gui.hologram.source-own");
    public static final Message GUI_HOLOGRAM_SOURCE_HOLOGRAM = of("gui.hologram.source-hologram");
    public static final Message GUI_HOLOGRAM_SOURCE_PRESET = of("gui.hologram.source-preset", "preset");
    public static final Message GUI_HOLOGRAM_SOURCE_DEFAULT = of("gui.hologram.source-default");
    public static final Message GUI_HOLOGRAM_PRESET_UNKNOWN = of("gui.hologram.preset-unknown", "preset");
    public static final Message GUI_TITLE_HOLOGRAM_WHEN = of("gui.hologram.when-title", "number");
    public static final Message GUI_HOLOGRAM_WHEN_ALWAYS = of("gui.hologram.when-always");
    public static final Message GUI_HOLOGRAM_WHEN_VARIANTS = of("gui.hologram.when-variants");
    public static final Message GUI_HOLOGRAM_WHEN_SHOWN = of("gui.hologram.when-shown");
    public static final Message GUI_HOLOGRAM_WHEN_HIDDEN = of("gui.hologram.when-hidden");
    public static final Message GUI_HOLOGRAM_WHEN_ANY = of("gui.hologram.when-any");
    public static final Message GUI_HOLOGRAM_WHEN_SHOW_NOW = of("gui.hologram.when-show-now");
    public static final Message GUI_HOLOGRAM_WHEN_SHOW_NEXT = of("gui.hologram.when-show-next");
    public static final Message GUI_HOLOGRAM_WHEN_HIDE_NOW = of("gui.hologram.when-hide-now");
    public static final Message GUI_HOLOGRAM_WHEN_HIDE_NEXT = of("gui.hologram.when-hide-next");
    public static final Message GUI_HOLOGRAM_WORLD_LIGHT = of("gui.hologram.world-light");
    public static final Message GUI_HOLOGRAM_BACKGROUND_DEFAULT = of("gui.hologram.background-default");
    public static final Message GUI_HOLOGRAM_VIEW_DEFAULT = of("gui.hologram.view-default");
    public static final Message GUI_HOLOGRAM_FACING_PLAYER = of("gui.hologram.facing-player");
    public static final Message GUI_HOLOGRAM_FACING_VERTICAL = of("gui.hologram.facing-vertical");
    public static final Message GUI_HOLOGRAM_FACING_HORIZONTAL = of("gui.hologram.facing-horizontal");
    public static final Message GUI_HOLOGRAM_FACING_FIXED = of("gui.hologram.facing-fixed", "yaw");
    public static final Message GUI_HOLOGRAM_KIND_ITEM = of("gui.hologram.kind-item");
    public static final Message GUI_HOLOGRAM_KIND_BLOCK = of("gui.hologram.kind-block");
    public static final Message GUI_INVALID_HOLOGRAM_VALUE = of("gui.hologram.invalid", "input");
    public static final Message GUI_PITY_WEIGHTED = of("gui.drop.pity-weighted");
    public static final Message GUI_GLOW_FIRST = of("gui.drops.glow-first");
    public static final Message GUI_FROM_MINE = of("gui.value.from-mine", "value");
    public static final Message GUI_HIT_RANGE_HITTERS = of("gui.value.hit-range-hitters");
    public static final Message GUI_OWNER_FOREVER = of("gui.value.owner-forever");
    public static final Message GUI_COLOR_OF_ITEM = of("gui.value.color-of-item");
    public static final Message GUI_SHOW_NAME_ITEM = of("gui.value.show-name-item");
    public static final Message GUI_BEAM_PARTICLES = of("gui.value.beam-particles");
    public static final Message GUI_BEAM_PILLAR = of("gui.value.beam-pillar");
    public static final Message GUI_TEXT_FROM_LANGUAGE = of("gui.value.text-from-language");
    public static final Message GUI_TEXT_EMPTY = of("gui.value.text-empty");
    public static final Message GUI_RULE_ALL_REGIONS = of("gui.rule.all-regions");
    public static final Message GUI_RULE_INSIDE = of("gui.rule.inside");
    public static final Message GUI_DROPS_REPLACED = of("gui.drops.replaced");
    public static final Message GUI_DROPS_KEPT = of("gui.drops.kept");
    public static final Message GUI_MATCH_TYPE = of("gui.drops.match-type");
    public static final Message GUI_MATCH_STATES = of("gui.drops.match-states");
    public static final Message GUI_MATCH_NBT = of("gui.drops.match-nbt");
    public static final Message GUI_DROP_NO_CONDITIONS = of("gui.drops.no-conditions");
    public static final Message GUI_DROP_SAVED = of("gui.drops.saved", "name");
    public static final Message GUI_DROP_TABLE = of("gui.drops.table", "table");
    public static final Message GUI_PROMPT_AMOUNT = of("gui.input.amount");
    public static final Message GUI_PROMPT_HARDNESS = of("gui.input.hardness");
    public static final Message GUI_PROMPT_HITS = of("gui.input.hits");
    public static final Message GUI_PROMPT_VEIN = of("gui.input.vein");
    public static final Message GUI_INVALID_VEIN = of("gui.input.invalid-vein", "input");
    public static final Message GUI_DROPS_DEFAULT_TURN_OFF = of("gui.drops.default-turn-off");
    public static final Message GUI_DROPS_DEFAULT_TURN_ON = of("gui.drops.default-turn-on");
    public static final Message GUI_VEIN_NONE = of("gui.drops.vein-none");
    public static final Message GUI_PROMPT_XP = of("gui.input.xp");
    public static final Message GUI_INVALID_XP = of("gui.input.invalid-xp", "input");
    public static final Message GUI_XP_FROM_MINE = of("gui.drops.xp-from-mine", "xp");
    public static final Message GUI_INVALID_AMOUNT = of("gui.input.invalid-amount", "input");
    public static final Message GUI_ROLL_VARIANTS_WEIGHTED = of("gui.roll.variants-weighted", "count");
    public static final Message GUI_ROLL_VARIANTS_WEIGHTED_RANGE = of("gui.roll.variants-weighted-range", "min", "max");
    public static final Message GUI_ROLL_VARIANTS_EACH = of("gui.roll.variants-each");
    public static final Message GUI_ROLL_VARIANTS_ALL = of("gui.roll.variants-all");
    public static final Message GUI_ROLL_VARIANTS_CYCLE = of("gui.roll.variants-cycle");
    public static final Message GUI_ROLL_STEPS_WEIGHTED = of("gui.roll.steps-weighted", "count");
    public static final Message GUI_ROLL_STEPS_WEIGHTED_RANGE = of("gui.roll.steps-weighted-range", "min", "max");
    public static final Message GUI_ROLL_STEPS_ALL = of("gui.roll.steps-all");
    public static final Message GUI_ROLL_STEPS_CYCLE = of("gui.roll.steps-cycle");
    public static final Message GUI_EDIT_INVALID = of("gui.input.edit-invalid");
    public static final Message GUI_EDIT_PROBLEM = of("gui.input.edit-problem", "problem");
    public static final Message GUI_LINE_CURRENT = of("gui.lines.current", "line");
    public static final Message GUI_TITLE_DROP_CONDITIONS = of("gui.drops.conditions-title", "item");
    public static final Message GUI_PROMPT_CONDITION = of("gui.input.condition");
    public static final Message GUI_PROMPT_ACTION = of("gui.input.action");
    public static final Message GUI_PROMPT_RULE_AT = of("gui.input.rule-at");
    public static final Message GUI_PROMPT_RULE_REMAINING = of("gui.input.rule-remaining");
    public static final Message GUI_INVALID_REMAINING = of("gui.input.invalid-remaining", "input");
    public static final Message GUI_PROMPT_RULE_EVERY = of("gui.input.rule-every");
    public static final Message GUI_PROMPT_RULE_COOLDOWN = of("gui.input.rule-cooldown");
    public static final Message GUI_INVALID_COOLDOWN = of("gui.input.invalid-cooldown", "input");
    public static final Message GUI_PROMPT_GLOW = of("gui.input.glow");
    public static final Message GUI_PROMPT_DROP_ITEM = of("gui.input.drop-item");
    public static final Message GUI_INVALID_ITEM = of("gui.input.invalid-item", "item");
    public static final Message GUI_PROMPT_GLOW_RANGE = of("gui.input.glow-range");
    public static final Message GUI_INVALID_RESET_TIME = of("gui.input.invalid-reset-time", "input");
    public static final Message GUI_INVALID_TARGETER = of("gui.input.invalid-targeter", "problem");
    public static final Message GUI_PROMPT_DROP_COLOR = of("gui.input.drop-color");
    public static final Message GUI_INVALID_COLOR = of("gui.input.invalid-color", "value");
    public static final Message GUI_PROMPT_OWNER = of("gui.input.owner");
    public static final Message GUI_PROMPT_PITY = of("gui.input.pity");
    public static final Message GUI_PROMPT_SHOW_NAME = of("gui.input.show-name");
    public static final Message GUI_PROMPT_RULE_DISTANCE = of("gui.input.rule-distance");
    public static final Message GUI_PROMPT_DROP_MULTIPLIER = of("gui.input.drop-multiplier");
    public static final Message GUI_PROMPT_HOLOGRAM_LINE = of("gui.input.hologram-line");
    public static final Message GUI_PROMPT_HOLOGRAM_SIZE = of("gui.input.hologram-size", "min", "max");
    public static final Message GUI_PROMPT_HOLOGRAM_COLOR = of("gui.input.hologram-color");
    public static final Message GUI_PROMPT_HOLOGRAM_BACKGROUND = of("gui.input.hologram-background");
    public static final Message GUI_PROMPT_HOLOGRAM_TIME = of("gui.input.hologram-time");
    public static final Message GUI_PROMPT_HOLOGRAM_ITEM = of("gui.input.hologram-item");
    public static final Message GUI_PROMPT_MATCH = of("gui.input.match");
    public static final Message GUI_RULES_DEFAULT_LINE = of("gui.rules.default-line", "state");
    public static final Message GUI_RULES_DEFAULT_USED = of("gui.rules.default-used");
    public static final Message GUI_RULES_DEFAULT_REPLACED = of("gui.rules.default-replaced");
    public static final Message GUI_RULES_DEFAULT_OFF = of("gui.rules.default-off");
    public static final Message GUI_RULES_DEFAULT_TURN_OFF = of("gui.rules.default-turn-off");
    public static final Message GUI_RULES_DEFAULT_TURN_ON = of("gui.rules.default-turn-on");
    public static final Message GUI_RULES_DEFAULT_REPLACE = of("gui.rules.default-replace");
    public static final Message GUI_TITLE_RULES = of("gui.rules.title", "where");
    public static final Message GUI_TITLE_RULE_LIST = of("gui.rules.title-list", "where", "trigger");
    public static final Message GUI_TITLE_RULE = of("gui.rule.title", "where", "trigger", "number");
    public static final Message GUI_TITLE_RULE_ACTIONS = of("gui.rule.title-actions", "trigger", "number");
    public static final Message GUI_TITLE_RULE_CONDITIONS = of("gui.rule.title-conditions", "trigger", "number");
    public static final Message GUI_TITLE_RULE_ELSE = of("gui.rule.title-else", "trigger", "number");
    public static final Message GUI_RULE_HAS_MATCH = of("gui.rules.has-match", "match");
    public static final Message GUI_RULE_HAS_AT = of("gui.rules.has-at", "times");
    public static final Message GUI_RULE_HAS_EVERY = of("gui.rules.has-every", "time");
    public static final Message GUI_RULE_HAS_COOLDOWN = of("gui.rules.has-cooldown", "time");
    public static final Message GUI_RULE_HAS_FINAL = of("gui.rules.has-final");
    public static final Message GUI_RULE_HAS_ELSE = of("gui.rules.has-else", "count");
    public static final Message GUI_RULE_MATCH_ANY = of("gui.rule.match-any");
    public static final Message GUI_RULE_NO_COOLDOWN = of("gui.rule.no-cooldown");
    public static final Message GUI_RULE_LAST_ACTION = of("gui.rule.last-action");
    public static final Message GUI_RULES_OF_STEP = of("gui.rules.of-step", "variant", "number");
    public static final Message GUI_ROLL_DROPS_EACH = of("gui.roll.drops-each");
    public static final Message GUI_ROLL_DROPS_WEIGHTED = of("gui.roll.drops-weighted", "count");
    public static final Message GUI_ROLL_DROPS_WEIGHTED_RANGE = of("gui.roll.drops-weighted-range", "min", "max");
    public static final Message GUI_ODDS_WEIGHT = of("gui.odds.weight", "weight", "percent");
    public static final Message GUI_ODDS_CHANCE = of("gui.odds.chance", "percent");
    public static final Message GUI_ODDS_ALWAYS = of("gui.odds.always");
    public static final Message GUI_ODDS_IN_TURN = of("gui.odds.in-turn");
    public static final Message GUI_ODDS_UNUSED = of("gui.odds.unused");
    public static final Message GUI_ODDS_EXPLAIN_WEIGHT = of("gui.odds.explain-weight");
    public static final Message GUI_ODDS_EXPLAIN_CHANCE = of("gui.odds.explain-chance");
    public static final Message GUI_ODDS_WHAT_VARIANT = of("gui.odds.this-variant");
    public static final Message GUI_ODDS_WHAT_STEP = of("gui.odds.this-step");
    public static final Message GUI_ODDS_WHAT_BLOCK = of("gui.odds.this-block");
    public static final Message GUI_ODDS_WHAT_DROP = of("gui.odds.this-drop");
    public static final Message GUI_PROMPT_PERCENT = of("gui.input.percent");
    public static final Message GUI_DESCRIPTION = of("command.gui.description");
    public static final Message GUI_USAGE = of("command.gui.usage");

    // ---- Mine messages (settings: warnings, reset-message, countdown) ----
    // <mine> and the times (Lang.time: <time>, <time-short>, <time-long>) are passed as optional TagResolvers
    public static final Message MINE_WARNING = of("mine.warning");
    public static final Message MINE_RESET = of("mine.reset");
    public static final Message MINE_COUNTDOWN = of("mine.countdown");
    public static final Message MINE_HIT = of("mine.hit");
    public static final Message MINE_HIT_MANY = of("mine.hit-many");
    public static final Message MINE_SUSPENDED = of("mine.suspended");
    public static final Message MINE_SUSPENDED_ADMIN = of("mine.suspended-admin", "mine");
    public static final Message MINE_FULL_INVENTORY = of("mine.full-inventory");

    private final String key;
    private final List<String> placeholders;
    /** For a command's description: its short version for the help list. */
    private @Nullable Message summary;

    private Message(String key, String... placeholders) {
        this.key = key;
        this.placeholders = List.of(placeholders);
    }

    private static Message of(String key, String... placeholders) {
        Message message = new Message(key, placeholders);
        ALL.add(message);
        if (key.startsWith("command.") && key.endsWith(".description") && key.chars().filter(c -> c == '.').count() == 2)
            message.summary = of(key.substring(0, key.length() - "description".length()) + "summary");
        return message;
    }

    /** Every message, for checks. */
    public static List<Message> all() {
        return Collections.unmodifiableList(ALL);
    }

    /** The short version of a command's description, or the description itself. */
    public Message summary() {
        return summary != null ? summary : this;
    }

    public String key() {
        return key;
    }

    public List<String> placeholders() {
        return placeholders;
    }

    public void send(CommandSender sender, Object... args) {
        for (Component line : lines(sender, args))
            sender.sendMessage(line);
    }

    /** The text for {@code viewer} (null: the server's language), multi-line texts joined with new lines. */
    public Component component(@Nullable CommandSender viewer, Object... args) {
        return Lang.get().text(key, viewer, resolvers(args));
    }

    /** The text without the {@code <prefix>} it starts with, for places that aren't the chat. */
    public Component withoutPrefix(@Nullable CommandSender viewer, Object... args) {
        Lang lang = Lang.get();
        String text = lang.translations().text(lang.language(viewer), key).replaceFirst("^\\s*<prefix>\\s*", "");
        return lang.parse(text, viewer, resolvers(args));
    }

    public List<Component> lines(@Nullable CommandSender viewer, Object... args) {
        return Lang.get().lines(key, viewer, resolvers(args));
    }

    private TagResolver[] resolvers(Object... args) {
        return placeholders(key, placeholders, args);
    }

    /**
     * Arguments for declared placeholders, in order: a {@link Component} keeps its formatting, anything else is
     * plain text. {@link TagResolver} arguments are extra tags (like times) and don't count.
     */
    public static TagResolver[] placeholders(String key, List<String> names, Object... args) {
        List<TagResolver> resolvers = new ArrayList<>();
        int index = 0;
        for (Object arg : args) {
            if (arg instanceof TagResolver extra) {
                resolvers.add(extra);
                continue;
            }
            if (index >= names.size())
                throw new IllegalArgumentException(key + " takes " + names + ", got more arguments");
            String name = names.get(index++);
            if (arg instanceof ComponentLike component)
                resolvers.add(Placeholder.component(name, component));
            else if (isCount(arg))
                resolvers.add(count(name, Long.parseLong(String.valueOf(arg))));
            else
                resolvers.add(Placeholder.component(name, Component.text(String.valueOf(arg))));
        }
        if (index != names.size())
            throw new IllegalArgumentException(key + " takes " + names + ", got " + index + " arguments");
        return resolvers.toArray(TagResolver[]::new);
    }

    private static boolean isCount(Object arg) {
        String text = String.valueOf(arg);
        return !text.isEmpty() && text.length() < 18 && text.chars().allMatch(Character::isDigit);
    }

    /**
     * A whole number: {@code <name>} is the number, {@code <name:block:blocks>} the word that fits it (the first for
     * 1, the second for other numbers). Languages with more forms give them per number or range:
     * {@code <name:'1=blok':'2-4=bloki':'bloków'>} (a form without {@code =} is for all other numbers).
     */
    static TagResolver count(String name, long n) {
        return TagResolver.resolver(name, (args, ctx) -> {
            if (!args.hasNext())
                return Tag.selfClosingInserting(Component.text(n));
            Map<String, String> forms = new LinkedHashMap<>();
            List<String> plain = new ArrayList<>();
            while (args.hasNext()) {
                String form = args.pop().value();
                int equals = form.indexOf('=');
                if (equals > 0)
                    forms.put(form.substring(0, equals).trim(), form.substring(equals + 1));
                else
                    plain.add(form);
            }
            if (plain.size() >= 2 && forms.isEmpty())
                forms.put("1", plain.getFirst());
            if (!plain.isEmpty())
                forms.put("other", plain.getLast());
            return Tag.selfClosingInserting(Component.text(TimeFormat.form(forms, n)));
        });
    }
}
