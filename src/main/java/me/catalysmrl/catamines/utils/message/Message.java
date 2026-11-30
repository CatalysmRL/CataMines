package me.catalysmrl.catamines.utils.message;

import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.Locale;

public class Message {
    // Universal
    public static final Message MINE_SAVE_EXCEPTION = Message.of("catamines.universal.mine.save-exception");
    public static final Message MINE_DELETE_EXCEPTION = Message.of("catamines.universal.mine.delete-exception");

    // Command system
    public static final Message ONLY_PLAYERS = Message.of("catamines.commandsystem.only-players");
    public static final Message NO_PERMISSION = Message.of("catamines.commandsystem.no-permission");
    public static final Message NO_MINES = Message.of("catamines.commandsystem.no-mines");
    public static final Message MINE_NOT_EXISTS = Message.of("catamines.commandsystem.mine-not-exist");
    public static final Message INVALID_TARGET = Message.of("catamines.commandsystem.invalid-target");
    public static final Message NO_PENDING_CONFIRMATION = Message.of("catamines.commandsystem.no-pending-confirmation");
    public static final Message COMMAND_ERROR = Message.of("catamines.commandsystem.error");

    // Generic commands
    public static final Message HELP_HEADER = Message.of("catamines.command.generic.help.header");
    public static final Message HELP_DESCRIPTION = Message.of("catamines.command.generic.help.description");
    public static final Message HELP_USAGE = Message.of("catamines.command.generic.help.usage");

    public static final Message LIST_HEADER = Message.of("catamines.command.generic.list.header");
    public static final Message LIST_ENTRY = Message.of("catamines.command.generic.list.entry");
    public static final Message LIST_ENTRY_SUSPENDED = Message.of("catamines.command.generic.list.entry-suspended");
    public static final Message LIST_ENTRY_BROKEN = Message.of("catamines.command.generic.list.entry-broken");
    public static final Message LIST_DESCRIPTION = Message.of("catamines.command.generic.list.description");
    public static final Message LIST_USAGE = Message.of("catamines.command.generic.list.usage");

    public static final Message RELOAD_SUCCESS = Message.of("catamines.command.generic.reload.success");
    public static final Message RELOAD_PROBLEMS = Message.of("catamines.command.generic.reload.problems");
    public static final Message RELOAD_SUSPENDED = Message.of("catamines.command.generic.reload.suspended");
    public static final Message RELOAD_BROKEN = Message.of("catamines.command.generic.reload.broken");
    public static final Message RELOAD_PROBLEM = Message.of("catamines.command.generic.reload.problem");
    public static final Message RELOAD_MORE = Message.of("catamines.command.generic.reload.more");
    public static final Message RELOAD_MINE_LOADED = Message.of("catamines.command.generic.reload.mine-loaded");
    public static final Message RELOAD_MINE_REMOVED = Message.of("catamines.command.generic.reload.mine-removed");
    public static final Message RELOAD_MINE_NOT_FOUND = Message.of("catamines.command.generic.reload.mine-not-found");
    public static final Message RELOAD_DESCRIPTION = Message.of("catamines.command.generic.reload.description");
    public static final Message RELOAD_USAGE = Message.of("catamines.command.generic.reload.usage");
    public static final Message RELOAD_DEFAULTS = Message.of("catamines.command.generic.reload.defaults");
    public static final Message RELOAD_ITEMS = Message.of("catamines.command.generic.reload.items");

    public static final Message ITEM_LIST_HEADER = Message.of("catamines.command.generic.item.list-header");
    public static final Message ITEM_LIST_ENTRY = Message.of("catamines.command.generic.item.list-entry");
    public static final Message ITEM_LIST_EMPTY = Message.of("catamines.command.generic.item.list-empty");
    public static final Message ITEM_SAVED = Message.of("catamines.command.generic.item.saved");
    public static final Message ITEM_REPLACED = Message.of("catamines.command.generic.item.replaced");
    public static final Message ITEM_DELETED = Message.of("catamines.command.generic.item.deleted");
    public static final Message ITEM_GIVEN = Message.of("catamines.command.generic.item.given");
    public static final Message ITEM_NOT_FOUND = Message.of("catamines.command.generic.item.not-found");
    public static final Message ITEM_INVALID_NAME = Message.of("catamines.command.generic.item.invalid-name");
    public static final Message ITEM_EMPTY_HAND = Message.of("catamines.command.generic.item.empty-hand");
    public static final Message ITEM_DESCRIPTION = Message.of("catamines.command.generic.item.description");
    public static final Message ITEM_USAGE = Message.of("catamines.command.generic.item.usage");

    public static final Message CONFIRM_HEADER = Message.of("catamines.command.generic.confirm.header");
    public static final Message CONFIRM_FOOTER = Message.of("catamines.command.generic.confirm.footer");
    public static final Message CONFIRM_DESCRIPTION = Message.of("catamines.command.generic.confirm.description");
    public static final Message CONFIRM_USAGE = Message.of("catamines.command.generic.confirm.usage");

    public static final Message UNDO_EMPTY = Message.of("catamines.command.generic.undo.empty");
    public static final Message UNDO_SUCCESS = Message.of("catamines.command.generic.undo.success");
    public static final Message UNDO_DESCRIPTION = Message.of("catamines.command.generic.undo.description");
    public static final Message UNDO_USAGE = Message.of("catamines.command.generic.undo.usage");

    public static final Message REDO_EMPTY = Message.of("catamines.command.generic.redo.empty");
    public static final Message REDO_SUCCESS = Message.of("catamines.command.generic.redo.success");
    public static final Message REDO_DESCRIPTION = Message.of("catamines.command.generic.redo.description");
    public static final Message REDO_USAGE = Message.of("catamines.command.generic.redo.usage");

    // Mine commands
    public static final Message CREATE_MINE_EXISTS = Message.of("catamines.command.mine.create.mine-exists");
    public static final Message CREATE_INCOMPLETE_REGION = Message.of("catamines.command.mine.create.incomplete-region");
    public static final Message CREATE_UNSUPPORTED_SELECTION = Message.of("catamines.command.mine.create.unsupported-selection");
    public static final Message CREATE_INVALID_NAME = Message.of("catamines.command.mine.create.invalid-name");
    public static final Message CREATE_INVALID_SCHEMATIC = Message.of("catamines.command.mine.create.invalid-schematic");
    public static final Message CREATE_SUCCESS = Message.of("catamines.command.mine.create.success");
    public static final Message CREATE_DESCRIPTION = Message.of("catamines.command.mine.create.description");
    public static final Message CREATE_USAGE = Message.of("catamines.command.mine.create.usage");

    public static final Message DELETE_SUCCESS = Message.of("catamines.command.mine.delete.success");
    public static final Message DELETE_DESCRIPTION = Message.of("catamines.command.mine.delete.description");
    public static final Message DELETE_USAGE = Message.of("catamines.command.mine.delete.usage");

    public static final Message RENAME_SUCCESS = Message.of("catamines.command.mine.rename.success");
    public static final Message RENAME_DESCRIPTION = Message.of("catamines.command.mine.rename.description");
    public static final Message RENAME_USAGE = Message.of("catamines.command.mine.rename.usage");

    public static final Message DISPLAYNAME_SUCCESS = Message.of("catamines.command.mine.displayname.success");
    public static final Message DISPLAYNAME_DESCRIPTION = Message.of("catamines.command.mine.displayname.description");
    public static final Message DISPLAYNAME_USAGE = Message.of("catamines.command.mine.displayname.usage");

    public static final Message INFO_HEADER = Message.of("catamines.command.mine.info.header");
    public static final Message INFO_REGION = Message.of("catamines.command.mine.info.region");
    public static final Message INFO_VARIANT = Message.of("catamines.command.mine.info.variant");
    public static final Message INFO_STEP = Message.of("catamines.command.mine.info.step");
    public static final Message INFO_RESET = Message.of("catamines.command.mine.info.reset");
    public static final Message INFO_STATE = Message.of("catamines.command.mine.info.state");
    public static final Message INFO_PROBLEM = Message.of("catamines.command.mine.info.problem");
    public static final Message INFO_TIME_NEVER = Message.of("catamines.command.mine.info.time.never");
    public static final Message INFO_TIME_AGO = Message.of("catamines.command.mine.info.time.ago");
    public static final Message INFO_TIME_IN = Message.of("catamines.command.mine.info.time.in");
    public static final Message INFO_TIME_RESETTING = Message.of("catamines.command.mine.info.time.resetting");
    public static final Message INFO_TIME_NONE = Message.of("catamines.command.mine.info.time.none");
    public static final Message INFO_RESET_MANUAL = Message.of("catamines.command.mine.info.reset-conditions.manual");
    public static final Message INFO_RESET_TIMER = Message.of("catamines.command.mine.info.reset-conditions.timer");
    public static final Message INFO_RESET_REMAINING = Message.of("catamines.command.mine.info.reset-conditions.remaining");
    public static final Message INFO_CONTENT_EMPTY = Message.of("catamines.command.mine.info.content.empty");
    public static final Message INFO_CONTENT_PATTERN = Message.of("catamines.command.mine.info.content.pattern");
    public static final Message INFO_CONTENT_SCHEMATIC = Message.of("catamines.command.mine.info.content.schematic");
    public static final Message INFO_DESCRIPTION = Message.of("catamines.command.mine.info.description");
    public static final Message INFO_USAGE = Message.of("catamines.command.mine.info.usage");

    public static final Message RESET_SUCCESS = Message.of("catamines.command.mine.reset.success");
    public static final Message RESET_ALREADY = Message.of("catamines.command.mine.reset.already-resetting");
    public static final Message RESET_FAILED = Message.of("catamines.command.mine.reset.failed");
    public static final Message RESET_DESCRIPTION = Message.of("catamines.command.mine.reset.description");
    public static final Message RESET_USAGE = Message.of("catamines.command.mine.reset.usage");

    public static final Message SET_INVALID_BLOCKSTATE = Message.of("catamines.command.mine.set.invalid-blockstate");
    public static final Message SET_PATTERN_STEP = Message.of("catamines.command.mine.set.pattern-step");
    public static final Message SET_NO_STEP = Message.of("catamines.command.mine.set.no-step");
    public static final Message SET_SUCCESS = Message.of("catamines.command.mine.set.success");
    public static final Message SET_DESCRIPTION = Message.of("catamines.command.mine.set.description");
    public static final Message SET_USAGE = Message.of("catamines.command.mine.set.usage");

    public static final Message UNSET_NOT_FOUND = Message.of("catamines.command.mine.unset.not-found");
    public static final Message UNSET_SUCCESS = Message.of("catamines.command.mine.unset.success");
    public static final Message UNSET_DESCRIPTION = Message.of("catamines.command.mine.unset.description");
    public static final Message UNSET_USAGE = Message.of("catamines.command.mine.unset.usage");

    public static final Message REDEFINE_SUCCESS = Message.of("catamines.command.mine.redefine.success");
    public static final Message REDEFINE_DESCRIPTION = Message.of("catamines.command.mine.redefine.description");
    public static final Message REDEFINE_USAGE = Message.of("catamines.command.mine.redefine.usage");

    public static final Message TIMER_INVALID_FORMAT = Message.of("catamines.command.mine.timer.invalid-format");
    public static final Message TIMER_SUCCESS = Message.of("catamines.command.mine.timer.success");
    public static final Message TIMER_OFF = Message.of("catamines.command.mine.timer.off");
    public static final Message TIMER_DESCRIPTION = Message.of("catamines.command.mine.timer.description");
    public static final Message TIMER_USAGE = Message.of("catamines.command.mine.timer.usage");

    public static final Message RESETPERCENTAGE_SUCCESS = Message.of("catamines.command.mine.resetpercentage.success");
    public static final Message RESETPERCENTAGE_OFF = Message.of("catamines.command.mine.resetpercentage.off");
    public static final Message RESETPERCENTAGE_DESCRIPTION = Message.of("catamines.command.mine.resetpercentage.description");
    public static final Message RESETPERCENTAGE_USAGE = Message.of("catamines.command.mine.resetpercentage.usage");

    public static final Message TELEPORT_SUCCESS = Message.of("catamines.command.mine.teleport.success");
    public static final Message TELEPORT_SUCCESS_OTHER = Message.of("catamines.command.mine.teleport.success-other");
    public static final Message TELEPORT_FAILED = Message.of("catamines.command.mine.teleport.failed");
    public static final Message TELEPORT_DESCRIPTION = Message.of("catamines.command.mine.teleport.description");
    public static final Message TELEPORT_USAGE = Message.of("catamines.command.mine.teleport.usage");

    public static final Message GUI_DISABLED = Message.of("catamines.command.mine.gui.disabled");
    public static final Message GUI_DESCRIPTION = Message.of("catamines.command.mine.gui.description");
    public static final Message GUI_USAGE = Message.of("catamines.command.mine.gui.usage");

    private final String key;

    private Message(String key) {
        this.key = key;
    }

    public static Message of(String key) {
        return new Message(key);
    }

    public void send(CommandSender sender, Object... args) {
        MessageService.send(sender, key, args);
    }

    public void sendList(CommandSender sender, Object... args) {
        MessageService.sendList(sender, key, args);
    }

    public void sendPrefixed(CommandSender sender, Object... args) {
        MessageService.sendPrefixed(sender, key, args);
    }

    public String format(CommandSender sender, Object... args) {
        return MessageService.format(sender, key, args);
    }

    public List<String> formatList(CommandSender sender, Object... args) {
        Locale locale = MessageService.getLocaleManager().getLocale(sender);
        return MessageService.getLocaleManager().getFormattedList(locale, key, args);
    }

    public String getKey() {
        return key;
    }
}
