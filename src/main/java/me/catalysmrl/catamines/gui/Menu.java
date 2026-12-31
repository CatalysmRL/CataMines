package me.catalysmrl.catamines.gui;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.CommandErrors;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.utils.undo.UndoManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.logging.Level;

/**
 * A chest menu for one player. Subclasses place items with {@link #set} in {@link #draw()}; the navigation bar
 * gets filler glass. Clicks never move items and play a click sound. Main thread only.
 * <p>
 * Every menu with more than one row has the same navigation bar in its last row, so a button is always where players
 * expect it: back (if there's a parent menu), this one's odds ({@link #ODDS}), its rules ({@link #RULES}),
 * previous page, close, next page, its icon ({@link #ICON}), how its entries are picked ({@link #ROLL}) and add
 * ({@link #ADD}, or another action of the menu like delete). The row above the bar is empty in most menus; lists
 * keep the settings of what the list belongs to there, at its right end, with help or info last ({@link #HELP}).
 * The left side by the back button stays free.
 */
public abstract class Menu implements InventoryHolder {

    /** What a click does. */
    @FunctionalInterface
    public interface Click {
        void run(ClickType type);
    }

    /** Slots in the navigation bar, added to {@link #bar()}. */
    protected static final int ODDS = 1, RULES = 2, PREVIOUS = 3, NEXT = 5, ICON = 6, ROLL = 7, ADD = 8;

    /** The help or info item: the last slot of the row above the bar, added to {@link #bar()}. */
    protected static final int HELP = -1;

    /** The menu each player opened last, for {@link #reopenLast}. Main thread only. */
    private static final Map<UUID, Menu> LAST = new HashMap<>();

    protected final CataMines plugin;
    protected final Player player;
    protected final @Nullable Menu parent;
    private final Map<Integer, Click> clicks = new HashMap<>();
    /** The button clicked last, shown in the window that asks for its value. */
    private @Nullable ItemStack clicked;
    private int lastShiftClickTick = -1;
    private Inventory inventory;

    protected Menu(CataMines plugin, Player player, @Nullable Menu parent) {
        this.plugin = plugin;
        this.player = player;
        this.parent = parent;
    }

    protected abstract Component title();

    /** Places this menu's items; called on open and on every {@link #refresh()}. */
    protected abstract void draw();

    protected int rows() {
        return 6;
    }

    protected final int size() {
        return rows() * 9;
    }

    /** First slot of the navigation bar (the last row). */
    protected final int bar() {
        return size() - 9;
    }

    /** First slot that gets filler glass where empty: the navigation bar, or earlier for a button row above it. */
    protected int fillerStart() {
        return bar();
    }

    /** Whether the menu is redrawn every second while open (live countdowns). */
    protected boolean live() {
        return false;
    }

    public void open() {
        inventory = Bukkit.createInventory(this, size(), title());
        refresh();
        player.openInventory(inventory);
        if (remembered())
            LAST.put(player.getUniqueId(), this);
    }

    /** Whether {@code /cm gui} may bring this menu back later. Off for menus like confirmations. */
    protected boolean remembered() {
        return true;
    }

    /**
     * Opens the menu the player had open last (since logging in). If its content is gone (a deleted rule, variant or
     * mine), the nearest menu above it that still opens.
     *
     * @return whether a menu opened
     */
    public static boolean reopenLast(Player player) {
        Menu menu = LAST.get(player.getUniqueId());
        while (menu != null && menu.player == player) {
            try {
                menu.open();
                return true;
            } catch (RuntimeException e) {
                // What it showed doesn't exist anymore
                menu = menu.parent;
            }
        }
        LAST.remove(player.getUniqueId());
        return false;
    }

    static void forget(Player player) {
        LAST.remove(player.getUniqueId());
        MineListMenu.forget(player);
    }

    /** Redraws everything, e.g. after a change. */
    public void refresh() {
        if (inventory == null)
            return;
        clicks.clear();
        inventory.clear();
        if (rows() > 1) {
            if (parent != null)
                set(bar(), Icons.item(Material.ARROW, Icons.BACK, player), type -> parent.open());
            set(bar() + 4, Icons.item(Material.BARRIER, Icons.CLOSE, player), type -> player.closeInventory());
        }
        draw();
        // Glass only along the navigation bar (and button rows right above it)
        if (rows() > 1) {
            ItemStack filler = Icons.filler();
            for (int slot = fillerStart(); slot < size(); slot++) {
                if (inventory.getItem(slot) == null)
                    inventory.setItem(slot, filler);
            }
        }
    }

    protected void set(int slot, ItemStack item, @Nullable Click click) {
        inventory.setItem(slot, item);
        if (click != null)
            clicks.put(slot, click);
        else
            clicks.remove(slot);
    }

    /** Called by {@link MenuListener} for clicks in this menu's own slots. */
    void click(int slot, ClickType type) {
        Click click = clicks.get(slot);
        // Two fast left clicks arrive as LEFT, LEFT and then an extra DOUBLE_CLICK: skip that one
        if (click == null || type == ClickType.DOUBLE_CLICK)
            return;
        // A fast shift double click also sends shift clicks for every slot holding the same item, in the same tick:
        // only the first one counts
        if (type == ClickType.SHIFT_LEFT || type == ClickType.SHIFT_RIGHT) {
            int tick = Bukkit.getCurrentTick();
            if (tick == lastShiftClickTick)
                return;
            lastShiftClickTick = tick;
        }
        sound(Sound.UI_BUTTON_CLICK);
        clicked = inventory.getItem(slot);
        click.run(type);
    }

    final @Nullable ItemStack clicked() {
        return clicked;
    }

    /** A click on an item in the player's own inventory while this menu is open (it doesn't move). */
    void clickOwnItem(ItemStack item, ClickType type) {
        if (type != ClickType.DOUBLE_CLICK && !item.getType().isAir() && ownItemClicked(item, type))
            sound(Sound.UI_BUTTON_CLICK);
    }

    /** Override to use items from the player's inventory, like adding blocks. @return whether it was used */
    protected boolean ownItemClicked(ItemStack item, ClickType type) {
        return false;
    }

    boolean isLive() {
        return live();
    }

    protected void sound(Sound sound) {
        player.playSound(player.getLocation(), sound, 0.3f, 1f);
    }

    /**
     * Opens the parent a tick later, if the player still looks at this menu then (for menus whose content is gone).
     * A menu redrawn in the background, while another one opened, stays out of the way.
     */
    protected void backLater() {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (parent != null && player.getOpenInventory().getTopInventory().getHolder() == this)
                parent.open();
        });
    }

    /** Opens this menu again a tick later (after a command ran or chat input). */
    protected void reopenLater() {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline())
                open();
        });
    }

    /**
     * Runs a CataMines command as the player, so permissions, messages and undo are the same as typing it.
     *
     * @param permission the command's name ({@code catamines.<name>}, or {@code catamines.<name>.<mine>})
     * @return whether it ran
     */
    protected boolean command(String permission, String mine, String args) {
        if (!allowed(permission, mine))
            return false;
        try {
            player.performCommand("catamines " + args);
        } catch (RuntimeException e) {
            // A command error (like an invalid value) isn't caught on this path: show it like the command would
            Throwable cause = e;
            while (cause != null && !(cause instanceof CommandSyntaxException))
                cause = cause.getCause();
            if (cause instanceof CommandSyntaxException syntax)
                CommandErrors.send(player, syntax);
            else
                plugin.getLogger().log(Level.SEVERE, "Menu command /catamines " + args + " failed", e);
            return false;
        }
        return true;
    }

    /**
     * Changes a mine without a command: checks the permission, saves the mine, records undo ({@code /cm undo}) and
     * redraws this menu.
     *
     * @param what for the undo history, like "warnings"
     * @return whether the mine changed
     */
    protected boolean editMine(String mine, String permission, String what,
            UnaryOperator<MineDefinition> change) {
        if (!allowed(permission, mine))
            return false;
        Mine found = plugin.getMineRegistry().get(mine).orElse(null);
        if (found == null)
            return false;
        MineDefinition before = found.definition();
        MineDefinition after = change.apply(before);
        if (after.sameAs(before)) {
            refresh();
            return false;
        }
        try {
            plugin.getMineRegistry().update(found, after);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save mine " + mine, e);
            Message.SAVE_FAILED.send(player, mine);
            return false;
        }
        UndoManager.record(player, Map.of(mine, before),
                "/cm gui: " + mine + " " + what);
        refresh();
        return true;
    }

    /**
     * Like {@link #editMine}, but first checks that the change brings no new problems (an unknown action, a typo
     * in a condition, ...). If it does, they're shown and nothing is saved.
     */
    protected boolean editMineChecked(String mine, String permission, String what,
            UnaryOperator<MineDefinition> change) {
        if (!allowed(permission, mine))
            return false;
        Mine found = plugin.getMineRegistry().get(mine).orElse(null);
        if (found == null)
            return false;
        MineDefinition before = found.definition();
        MineDefinition after = change.apply(before);
        List<String> problems = new ArrayList<>(plugin.getResetter().check(after));
        problems.removeAll(plugin.getResetter().problems(found));
        if (!problems.isEmpty()) {
            Message.GUI_EDIT_INVALID.send(player);
            problems.forEach(problem -> Message.GUI_EDIT_PROBLEM.send(player, problem));
            sound(Sound.BLOCK_NOTE_BLOCK_BASS);
            refresh();
            return false;
        }
        return editMine(mine, permission, what, d -> d == before ? after : change.apply(d));
    }

    /** Right click and Q on a button whose value can be typed: back to its default. */
    protected static boolean isReset(ClickType type) {
        return type.isRightClick() || type == ClickType.DROP || type == ClickType.CONTROL_DROP;
    }

    /** Asks for a value ({@link Prompts}), then runs {@code answer} and opens this menu again (also on cancel). */
    protected void ask(Message prompt, Input input, Consumer<String> answer, Object... args) {
        Prompts.ask(this, prompt, input, value -> {
            answer.accept(value);
            reopenLater();
        }, this::reopenLater, args);
    }

    /** Like {@link #ask}, for several values at once. */
    void form(List<Field> fields, Consumer<Prompts.Answers> answer) {
        Prompts.form(this, fields, answers -> {
            answer.accept(answers);
            reopenLater();
        }, this::reopenLater);
    }

    /**
     * Like {@link #ask}, but after an answer {@code answer} decides what opens next (nothing, another menu, or
     * {@link #reopenLater()}). Cancelling still opens this menu again.
     */
    protected void askThen(Message prompt, Input input, Consumer<String> answer, Object... args) {
        Prompts.ask(this, prompt, input, answer, this::reopenLater, args);
    }

    /**
     * Checks {@code catamines.<permission>} or its per-mine form; tells the player if not. A permission with a dot is
     * a full name ({@link me.catalysmrl.catamines.command.AdminPermission}).
     */
    protected boolean allowed(String permission, String mine) {
        String node = permission.indexOf('.') >= 0 ? permission : "catamines." + permission;
        if (player.hasPermission(node) || player.hasPermission(node + "." + mine))
            return true;
        Message.NO_PERMISSION.send(player);
        sound(Sound.BLOCK_NOTE_BLOCK_BASS);
        return false;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
