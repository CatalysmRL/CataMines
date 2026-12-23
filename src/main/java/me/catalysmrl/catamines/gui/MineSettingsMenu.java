package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.Xp;
import me.catalysmrl.catamines.model.yaml.Durations;
import me.catalysmrl.catamines.rules.CompiledRules;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.UnaryOperator;

/**
 * A mine's settings (v2's flags menu): message switches, their times and who gets them, where players go on a reset and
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

        // Chat messages (10-12), countdown (14), reset style (15) and reset teleport (16); who gets them above (2, 5)
        set(10, toggle(Material.BELL, Icons.SETTINGS_WARNINGS, effective.warnings(), own.warnings()),
                type -> edit("warnings", s -> s.withWarnings(flip(type, effective.warnings()))));
        set(11, Icons.item(Material.CLOCK, Icons.SETTINGS_WARNING_TIMES, player, times(effective.warningTimes()),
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
        MineSettings.Countdown countdown = effective.countdown() == null ? MineSettings.Countdown.NONE
                : effective.countdown();
        set(14, Icons.glow(Icons.item(countdown == MineSettings.Countdown.BOSSBAR ? Material.DRAGON_HEAD
                : Material.OAK_SIGN, Icons.SETTINGS_COUNTDOWN, player, countdown(player, countdown),
                source(own.countdown())), countdown != MineSettings.Countdown.NONE), type -> edit("countdown", s -> s.withCountdown(type.isRightClick() ? null
                : MineSettings.Countdown.values()[(countdown.ordinal() + 1) % MineSettings.Countdown.values().length])));
        if (countdown == MineSettings.Countdown.BOSSBAR)
            bossbar(23, own, effective);
        // How a reset fills the mine, between the countdown and the reset teleport
        MineSettings.ResetStyle style = effective.resetStyle() == null ? MineSettings.ResetStyle.INSTANT
                : effective.resetStyle();
        Duration time = effective.resetTime() == null ? Duration.ofSeconds(3) : effective.resetTime();
        set(15, Icons.glow(Icons.item(switch (style) {
                    case INSTANT -> Material.PISTON;
                    case RISING -> Material.MAGMA_BLOCK;
                    case FALLING -> Material.SAND;
                    case RANDOM -> Material.AMETHYST_CLUSTER;
                    default -> Material.COMPASS;
                }, Icons.SETTINGS_RESET_STYLE, player, resetStyle(player, style), Durations.format(time),
                source(own.resetStyle() == null && own.resetTime() == null ? null : style)),
                style != MineSettings.ResetStyle.INSTANT), type -> {
            if (type.isRightClick()) {
                edit("reset-style default", s -> s.withReset(null, null));
            } else if (type.isShiftClick()) {
                if (!allowed("settings", name))
                    return;
                ChatInput.ask(plugin, player, Message.GUI_PROMPT_RESET_TIME, answer -> {
                    String typed = answer.trim();
                    Optional<Duration> parsed = typed.equalsIgnoreCase("default") ? Optional.empty()
                            : Durations.parse(typed);
                    if (!typed.equalsIgnoreCase("default") && (parsed.isEmpty() || parsed.get().toSeconds() < 1
                            || parsed.get().toSeconds() > 600))
                        Message.GUI_INVALID_RESET_TIME.send(player, answer);
                    else
                        edit("reset-time " + typed, s -> s.withReset(s.resetStyle(), parsed.orElse(null)));
                    reopenLater();
                }, this::reopenLater);
            } else {
                MineSettings.ResetStyle next = MineSettings.ResetStyle.values()[(style.ordinal() + 1)
                        % MineSettings.ResetStyle.values().length];
                edit("reset-style " + key(next),
                        s -> s.withReset(next, s.resetTime()));
            }
        });
        set(12, toggle(Material.PAPER, Icons.SETTINGS_RESET_MESSAGE, effective.resetMessage(), own.resetMessage()),
                type -> edit("reset-message", s -> s.withResetMessage(flip(type, effective.resetMessage()))));

        // Who gets them, above what they belong to: the chat messages (2), the countdown (5)
        audience(2, Material.GOAT_HORN, Icons.SETTINGS_MESSAGES_TO, "messages-to", effective.messagesTo(),
                own.messagesTo(), MineSettings::withMessagesTo);
        audience(5, Material.SPYGLASS, Icons.SETTINGS_COUNTDOWN_TO, "countdown-to", effective.countdownTo(),
                own.countdownTo(), MineSettings::withCountdownTo);

        // Bottom row: mining (28-30), drops (32-34)
        MineSettings.ResetTeleport mode = effective.resetTeleport();
        set(16, Icons.item(Material.ENDER_EYE, Icons.SETTINGS_TELEPORT, player, modeText(mode, effective),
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
        MineSettings.HitDisplay display = effective.hitDisplay() == null ? MineSettings.HitDisplay.TEXT
                : effective.hitDisplay();
        set(30, Icons.item(switch (display) {
                    case BOSSBAR -> Material.DRAGON_HEAD;
                    case ACTIONBAR -> Material.OAK_SIGN;
                    default -> Material.NAME_TAG;
                }, Icons.SETTINGS_HIT_DISPLAY, player, (switch (display) {
                    case TEXT -> Message.GUI_HIT_DISPLAY_TEXT;
                    case BOSSBAR -> Message.GUI_HIT_DISPLAY_BOSSBAR;
                    case ACTIONBAR -> Message.GUI_HIT_DISPLAY_ACTIONBAR;
                    case NONE -> Message.GUI_HIT_DISPLAY_NONE;
                }).component(player), source(own.hitDisplay())), type -> edit("hit-display", s -> s.withHitDisplay(
                        type.isRightClick() ? null : MineSettings.HitDisplay.values()[(display.ordinal() + 1)
                                % MineSettings.HitDisplay.values().length])));

        MineSettings.FullInventory full = effective.fullInventory() == null ? MineSettings.FullInventory.DROP
                : effective.fullInventory();
        set(33, Icons.item(switch (full) {
                    case DROP -> Material.HOPPER;
                    case OWNED -> Material.ENDER_CHEST;
                    case STOP -> Material.BARRIER;
                }, Icons.SETTINGS_FULL_INVENTORY, player, (switch (full) {
                    case DROP -> Message.GUI_FULL_INVENTORY_DROP;
                    case OWNED -> Message.GUI_FULL_INVENTORY_OWNED;
                    case STOP -> Message.GUI_FULL_INVENTORY_STOP;
                }).component(player), source(own.fullInventory())), type -> edit("full-inventory",
                        s -> s.withFullInventory(type.isRightClick() ? null : MineSettings.FullInventory.values()[
                                (full.ordinal() + 1) % MineSettings.FullInventory.values().length])));

        List<String> requires = effective.breakRequiresOrEmpty();
        set(28, Icons.glow(Icons.item(Material.IRON_PICKAXE, Icons.SETTINGS_BREAK_REQUIRES, player, requires.size(),
                source(own.breakRequires())), !requires.isEmpty()), type -> {
            if (type.isRightClick())
                edit("break-requires default", s -> s.withBreakRequires(null));
            else
                breakRequires(effective.breakRequires());
        });
        RegenerateButton.forMine(this, plugin, player, 29, name, own, effective,
                source(own.regenerate() == null && own.regenerateBlock() == null && own.regeneratePlaceholder() == null
                        ? null : own),
                (what, values) -> edit(what, s -> s.withRegenerate(values.regenerate(), values.block(),
                        values.placeholder())));
        set(bar() + NEXT, Icons.item(Material.BOOKSHELF, Icons.SETTINGS_MORE, player),
                type -> new MoreSettingsMenu(plugin, player, this, name).open());
        set(bar() + ROLL, Icons.item(Material.ARMOR_STAND, Icons.MINE_HOLOGRAMS, player,
                mine.definition().holograms().size()), type -> new HologramsMenu(plugin, player, this, name).open());
        Xp xp = effective.xp() == null ? Xp.VANILLA : effective.xp();
        set(34, Icons.item(Material.EXPERIENCE_BOTTLE, Icons.SETTINGS_XP, player, xp.toString(), source(own.xp())),
                type -> {
                    if (type.isRightClick()) {
                        edit("xp default", s -> s.withXp(null));
                    } else if (allowed("settings", name)) {
                        ChatInput.ask(plugin, player, Message.GUI_PROMPT_XP, answer -> {
                            try {
                                Xp typed = Xp.parse(answer);
                                edit("xp " + typed, s -> s.withXp(typed));
                            } catch (IllegalArgumentException e) {
                                Message.GUI_INVALID_XP.send(player, answer);
                            }
                            reopenLater();
                        }, this::reopenLater);
                    }
                });
    }

    /**
     * The conditions to mine here. The mine gets its own list on the first change, starting from the default's
     * lines, so editing never loses them.
     */
    private void breakRequires(@Nullable List<String> current) {
        List<String> start = current == null ? List.of() : current;
        LinesMenu.Kind kind = new LinesMenu.Kind(Message.GUI_TITLE_BREAK_REQUIRES.component(player, name),
                Icons.CONDITION_ADD, Message.GUI_PROMPT_CONDITION, 0, null, "settings");
        new LinesMenu(plugin, player, this, name, kind, "break-requires",
                d -> d.settings().breakRequires() != null ? d.settings().breakRequires() : start,
                (d, lines) -> d.withSettings(d.settings().withBreakRequires(lines))).open();
    }

    private ItemStack toggle(Material material, Icons.Icon icon, @Nullable Boolean value, @Nullable Boolean own) {
        boolean on = MineSettings.on(value);
        return Icons.glow(Icons.item(material, icon, player,
                (on ? Message.GUI_ON : Message.GUI_OFF).component(player), source(own)), on);
    }

    /** The look of the countdown's boss bar: left click changes its color, shift click its style. */
    private void bossbar(int slot, MineSettings own, MineSettings effective) {
        MineSettings.BarColor color = effective.bossbarColor() == null ? MineSettings.BarColor.GREEN
                : effective.bossbarColor();
        MineSettings.BarStyle style = effective.bossbarStyle() == null ? MineSettings.BarStyle.PROGRESS
                : effective.bossbarStyle();
        set(slot, Icons.item(switch (color) {
                    case PINK -> Material.PINK_DYE;
                    case BLUE -> Material.BLUE_DYE;
                    case RED -> Material.RED_DYE;
                    case GREEN -> Material.LIME_DYE;
                    case YELLOW -> Material.YELLOW_DYE;
                    case PURPLE -> Material.PURPLE_DYE;
                    case WHITE -> Material.WHITE_DYE;
                }, Icons.SETTINGS_BOSSBAR, player, key(color), key(style),
                source(own.bossbarColor() == null && own.bossbarStyle() == null ? null : color)), type -> {
            if (type.isRightClick()) {
                edit("bossbar-color and bossbar-style default", s -> s.withBossbar(null, null));
            } else if (type.isShiftClick()) {
                MineSettings.BarStyle next = MineSettings.BarStyle.values()[(style.ordinal() + 1)
                        % MineSettings.BarStyle.values().length];
                edit("bossbar-style " + key(next), s -> s.withBossbar(s.bossbarColor(), next));
            } else {
                MineSettings.BarColor next = MineSettings.BarColor.values()[(color.ordinal() + 1)
                        % MineSettings.BarColor.values().length];
                edit("bossbar-color " + key(next), s -> s.withBossbar(next, s.bossbarStyle()));
            }
        });
    }

    /** The value as it's written in the mine file. */
    private static String key(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** How a reset fills the mine, as menu text. */
    static Component resetStyle(Player viewer, MineSettings.ResetStyle style) {
        return (switch (style) {
            case INSTANT -> Message.GUI_RESET_INSTANT;
            case RISING -> Message.GUI_RESET_RISING;
            case FALLING -> Message.GUI_RESET_FALLING;
            case FROM_NORTH -> Message.GUI_RESET_FROM_NORTH;
            case FROM_EAST -> Message.GUI_RESET_FROM_EAST;
            case FROM_SOUTH -> Message.GUI_RESET_FROM_SOUTH;
            case FROM_WEST -> Message.GUI_RESET_FROM_WEST;
            case OUTWARD -> Message.GUI_RESET_OUTWARD;
            case INWARD -> Message.GUI_RESET_INWARD;
            case RANDOM -> Message.GUI_RESET_RANDOM;
        }).component(viewer);
    }

    /** How the countdown is shown, as menu text (also used by the mine menu). */
    static Component countdown(Player viewer, @Nullable MineSettings.Countdown mode) {
        return (switch (mode == null ? MineSettings.Countdown.NONE : mode) {
            case ACTIONBAR -> Message.GUI_COUNTDOWN_ACTIONBAR;
            case BOSSBAR -> Message.GUI_COUNTDOWN_BOSSBAR;
            case NONE -> Message.GUI_COUNTDOWN_NONE;
        }).component(viewer);
    }

    /** The choices left click goes through for who gets messages or the countdown. */
    private static final List<String> AUDIENCES = List.of("@playersInMine", MineSettings.NEAR_DEFAULT, "@world",
            "@server");

    /**
     * A button for a targeter setting: left click goes to the next of {@link #AUDIENCES}, shift click asks for any
     * targeter (checked before it's saved), right click goes back to the default.
     */
    private void audience(int slot, Material material, Icons.Icon icon, String key, @Nullable String effective,
            @Nullable String own, BiFunction<MineSettings, String, MineSettings> with) {
        String current = effective == null ? MineSettings.NEAR_DEFAULT : effective;
        set(slot, Icons.item(material, icon, player, current, source(own)), type -> {
            if (type.isRightClick()) {
                edit(key + " default", s -> with.apply(s, null));
            } else if (type.isShiftClick()) {
                if (!allowed("settings", name))
                    return;
                ChatInput.ask(plugin, player, Message.GUI_PROMPT_TARGETER, answer -> {
                    String typed = answer.strip();
                    if (typed.equalsIgnoreCase("default")) {
                        edit(key + " default", s -> with.apply(s, null));
                    } else {
                        List<String> problems = new ArrayList<>();
                        if (!typed.startsWith("@"))
                            problems.add("'" + typed + "' must start with @, like @playersInMine");
                        else
                            CompiledRules.compileTargeter(typed, key,
                                    plugin.getRuleRegistry(), plugin.getLogger(), problems);
                        if (problems.isEmpty())
                            edit(key + " " + typed, s -> with.apply(s, typed));
                        else
                            Message.GUI_INVALID_TARGETER.send(player, problems.getFirst());
                    }
                    reopenLater();
                }, this::reopenLater);
            } else if (type.isLeftClick()) {
                String next = AUDIENCES.get((AUDIENCES.indexOf(current) + 1) % AUDIENCES.size());
                edit(key + " " + next, s -> with.apply(s, next));
            }
        });
    }

    /** Changes the mine's own settings, saves them and records undo. */
    private void edit(String what, UnaryOperator<MineSettings> change) {
        editMine(name, "settings", what, mine -> mine.withSettings(change.apply(mine.settings())));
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
