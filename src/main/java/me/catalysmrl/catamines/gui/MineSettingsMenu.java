package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.yaml.Durations;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.utils.undo.UndoManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.logging.Level;

/**
 * A mine's settings (v2's flags menu): message switches, their times and distance, where players go on a reset and
 * where drops go. Switches glint when on. Left click changes, right click goes back to the default from
 * {@code config.yml}. Needs {@code catamines.settings}; changes can be undone with {@code /cm undo}.
 */
public final class MineSettingsMenu extends Menu {

    private final String name;

    public MineSettingsMenu(CataMines plugin, Player player, Menu parent, String name) {
        super(plugin, player, parent);
        this.name = name;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_SETTINGS.component(player, name);
    }

    @Override
    protected void draw() {
        Optional<Mine> found = plugin.getMineRegistry().get(name);
        if (found.isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> new MineListMenu(plugin, player).open());
            return;
        }
        Mine mine = found.get();
        MineSettings own = mine.definition().settings();
        MineSettings effective = plugin.getResetter().effective(mine).settings();

        // ---- Messages ----
        set(10, toggle(Material.BELL, Icons.SETTINGS_WARNINGS, effective.warnings(), own.warnings()),
                type -> edit("warnings", s -> s.withWarnings(flip(type, effective.warnings()))));
        set(12, Icons.item(Material.CLOCK, Icons.SETTINGS_WARNING_TIMES, player, times(effective.warningTimes()),
                source(own.warningTimes())), type -> {
            if (type.isRightClick()) {
                edit("warning-times default", s -> s.withWarningTimes(null));
            } else if (allowed("settings", name)) {
                ChatInput.ask(plugin, player, Message.GUI_PROMPT_WARNING_TIMES, answer -> {
                    List<Duration> times = parseTimes(answer);
                    if (times == null)
                        Message.GUI_INVALID_TIMES.send(player, answer);
                    else
                        edit("warning-times " + answer, s -> s.withWarningTimes(times.isEmpty() ? null : times));
                    reopenLater();
                }, this::reopenLater);
            }
        });
        set(14, toggle(Material.OAK_SIGN, Icons.SETTINGS_ACTIONBAR, effective.actionbar(), own.actionbar()),
                type -> edit("actionbar", s -> s.withActionbar(flip(type, effective.actionbar()))));
        set(16, toggle(Material.PAPER, Icons.SETTINGS_RESET_MESSAGE, effective.resetMessage(), own.resetMessage()),
                type -> edit("reset-message", s -> s.withResetMessage(flip(type, effective.resetMessage()))));

        double distance = effective.broadcastDistance() == null ? 0 : effective.broadcastDistance();
        set(28, Icons.item(Material.SPYGLASS, Icons.SETTINGS_DISTANCE, player, MineMenus.number(distance),
                source(own.broadcastDistance())), type -> {
            if (type == ClickType.DROP || type == ClickType.CONTROL_DROP) {
                edit("broadcast-distance default", s -> s.withBroadcastDistance(null));
                return;
            }
            Double value = switch (type) {
                case LEFT -> distance + 1;
                case RIGHT -> Math.max(0, distance - 1);
                case SHIFT_LEFT -> distance + 5;
                case SHIFT_RIGHT -> Math.max(0, distance - 5);
                default -> null; // other clicks (middle, number keys) do nothing
            };
            if (value != null)
                edit("broadcast-distance " + MineMenus.number(value), s -> s.withBroadcastDistance(value));
        });

        // ---- Settings ----
        MineSettings.ResetTeleport mode = effective.resetTeleport();
        set(30, Icons.item(Material.ENDER_EYE, Icons.SETTINGS_TELEPORT, player, modeText(mode, effective),
                source(own.resetTeleport())), type -> {
            if (type.isRightClick()) {
                edit("reset-teleport default", s -> s.withResetTeleport(null, null));
                return;
            }
            switch (mode == null ? MineSettings.ResetTeleport.TOP : mode) {
                case TOP -> edit("reset-teleport none", s -> s.withResetTeleport(MineSettings.ResetTeleport.NONE,
                        null));
                case NONE -> {
                    Location at = player.getLocation();
                    MineSettings.Position here = new MineSettings.Position(at.getWorld().getName(),
                            round(at.getX()), round(at.getY()), round(at.getZ()), Math.round(at.getYaw()),
                            Math.round(at.getPitch()));
                    edit("reset-teleport location", s -> s.withResetTeleport(MineSettings.ResetTeleport.LOCATION,
                            here));
                }
                case LOCATION -> edit("reset-teleport top", s -> s.withResetTeleport(MineSettings.ResetTeleport.TOP,
                        null));
            }
        });
        boolean inventory = effective.dropsTo() == MineSettings.DropsTo.INVENTORY;
        set(32, Icons.item(inventory ? Material.CHEST : Material.GRASS_BLOCK, Icons.SETTINGS_DROPS_TO, player,
                (inventory ? Message.GUI_DROPS_INVENTORY : Message.GUI_DROPS_GROUND).component(player),
                source(own.dropsTo())), type -> edit("drops-to", s -> s.withDropsTo(type.isRightClick() ? null
                : inventory ? MineSettings.DropsTo.GROUND : MineSettings.DropsTo.INVENTORY)));
    }

    private ItemStack toggle(Material material, Icons.Icon icon, @Nullable Boolean value, @Nullable Boolean own) {
        boolean on = MineSettings.on(value);
        return Icons.glow(Icons.item(material, icon, player,
                (on ? Message.GUI_ON : Message.GUI_OFF).component(player), source(own)), on);
    }

    /** Changes the mine's own settings, saves them and records undo. */
    private void edit(String what, UnaryOperator<MineSettings> change) {
        if (!allowed("settings", name))
            return;
        Mine mine = plugin.getMineRegistry().get(name).orElse(null);
        if (mine == null)
            return;
        MineDefinition before = mine.definition();
        MineDefinition after = before.withSettings(change.apply(before.settings()));
        if (!after.equals(before)) {
            try {
                plugin.getMineRegistry().update(mine, after);
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not save mine " + name, e);
                Message.SAVE_FAILED.send(player, name);
                return;
            }
            UndoManager.record(player, Map.of(name, before), "/cm gui: " + name + " " + what);
        }
        refresh();
    }

    /** Left click flips the current value; right click goes back to the default (null). */
    private static @Nullable Boolean flip(ClickType type, @Nullable Boolean current) {
        return type.isRightClick() ? null : !MineSettings.on(current);
    }

    /** Whether the value is the mine's own or the default from config.yml. */
    private Component source(@Nullable Object own) {
        return (own != null ? Message.GUI_SOURCE_MINE : Message.GUI_SOURCE_DEFAULTS).component(player);
    }

    private String times(@Nullable List<Duration> times) {
        if (times == null || times.isEmpty())
            return "-";
        return String.join(", ", times.stream().map(t -> Lang.get().time(t.toSeconds(), "short", player)).toList());
    }

    private Component modeText(@Nullable MineSettings.ResetTeleport mode, MineSettings settings) {
        if (mode == MineSettings.ResetTeleport.NONE)
            return Message.GUI_TELEPORT_NONE.component(player);
        if (mode == MineSettings.ResetTeleport.LOCATION && settings.resetTeleportLocation() != null) {
            MineSettings.Position p = settings.resetTeleportLocation();
            return Message.GUI_TELEPORT_LOCATION.component(player, p.world() + " " + MineMenus.number(p.x()) + " "
                    + MineMenus.number(p.y()) + " " + MineMenus.number(p.z()));
        }
        return Message.GUI_TELEPORT_TOP.component(player);
    }

    /** "60s, 20s, 5s" → durations; "default" → empty (back to the default); null if invalid. */
    static @Nullable List<Duration> parseTimes(String input) {
        if (input.equalsIgnoreCase("default"))
            return List.of();
        List<Duration> times = new ArrayList<>();
        for (String part : input.split("[,\\s]+")) {
            if (part.isBlank())
                continue;
            String time = part.chars().allMatch(Character::isDigit) ? part + "s" : part;
            Optional<Duration> parsed = Durations.parse(time);
            if (parsed.isEmpty() || parsed.get().isZero())
                return null;
            times.add(parsed.get());
        }
        return times.isEmpty() ? null : times;
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
