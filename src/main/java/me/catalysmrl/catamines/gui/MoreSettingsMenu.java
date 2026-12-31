package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.yaml.Durations;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * The second page of a mine's settings: its own texts instead of the language file's, the message when players can't mine, the drop multiplier and the
 * glowing blocks. Left click types a value, right click goes back to the default from {@code config.yml}. Needs
 * {@code catamines.settings}.
 */
final class MoreSettingsMenu extends Menu {

    private final String name;

    MoreSettingsMenu(CataMines plugin, Player player, Menu parent, String name) {
        super(plugin, player, parent);
        this.name = name;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_MORE_SETTINGS.component(player, name);
    }

    @Override
    protected void draw() {
        Optional<Mine> found = plugin.getMineRegistry().get(name);
        if (found.isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> new MineListMenu(plugin, player).open());
            return;
        }
        MineSettings own = found.get().definition().settings();
        MineSettings effective = plugin.getResetter().effective(found.get()).settings();

        // Top row: the reset messages together, then the hit and full inventory texts
        text(10, Material.BELL, Icons.MORE_WARNING_TEXT, "warning-text", own, effective);
        text(11, Material.PAPER, Icons.MORE_RESET_TEXT, "reset-text", own, effective);
        text(12, Material.OAK_SIGN, Icons.MORE_COUNTDOWN_TEXT, "countdown-text", own, effective);
        text(14, Material.MACE, Icons.MORE_HIT_TEXT, "hit-text", own, effective);
        text(16, Material.CHEST, Icons.MORE_FULL_INVENTORY_TEXT, "full-inventory-text", own, effective);

        // Third row: the message when players can't mine, the drop multiplier and hit range, then the glow settings
        String multiplier = effective.dropMultiplier() == null ? "1" : effective.dropMultiplier();
        String denied = effective.activeBreakDenied();
        MineSettings.DeniedDisplay display = effective.breakDeniedDisplay();
        Duration cooldown = effective.breakDeniedCooldown();
        boolean ownDenied = own.breakDenied() != null || own.breakDeniedDisplay() != null
                || own.breakDeniedCooldown() != null;
        set(28, Icons.item(Material.OAK_SIGN, Icons.SETTINGS_BREAK_DENIED, player,
                denied == null ? Message.GUI_SETTING_NONE.component(player)
                        : Lang.get().parseSettingText(denied, player),
                (switch (display) {
                    case CHAT -> Message.GUI_DENIED_CHAT;
                    case ACTIONBAR -> Message.GUI_DENIED_ACTIONBAR;
                    case SUBTITLE -> Message.GUI_DENIED_SUBTITLE;
                }).component(player),
                cooldown.isZero() ? Message.GUI_SETTING_NONE.component(player)
                        : Component.text(Durations.format(cooldown)),
                source(ownDenied ? own : null)), type -> {
            switch (type) {
                case SHIFT_LEFT -> edit("break-denied-display", s -> s.withBreakDeniedDisplay(
                        MineSettings.DeniedDisplay.values()[(display.ordinal() + 1)
                                % MineSettings.DeniedDisplay.values().length]));
                case SHIFT_RIGHT -> askDeniedCooldown();
                case RIGHT -> edit("break-denied default", s -> s.withBreakDenied(null).withBreakDeniedDisplay(null)
                        .withBreakDeniedCooldown(null));
                default -> {
                    if (!allowed("settings", name))
                        return;
                    ChatInput.ask(plugin, player, Message.GUI_PROMPT_BREAK_DENIED, answer -> {
                        String text = answer.equalsIgnoreCase("none") ? "" : answer;
                        edit("break-denied", s -> s.withBreakDenied(text));
                        reopenLater();
                    }, this::reopenLater);
                }
            }
        });
        set(29, Icons.glow(Icons.item(Material.HOPPER, Icons.MORE_DROP_MULTIPLIER, player, multiplier,
                source(own.dropMultiplier())), !multiplier.equals("1")), type -> {
                    if (type.isRightClick()) {
                        edit("drop-multiplier default", s -> s.withDropMultiplier(null));
                    } else if (allowed("settings", name)) {
                        ask(Message.GUI_PROMPT_DROP_MULTIPLIER, answer -> {
                            String typed = answer.trim();
                            if (typed.equalsIgnoreCase("default"))
                                edit("drop-multiplier default", s -> s.withDropMultiplier(null));
                            else if (!typed.isEmpty()) // bad math is refused with the problem shown
                                editMineChecked(name, "settings", "drop-multiplier " + typed,
                                        d -> d.withSettings(d.settings().withDropMultiplier(typed)));
                        });
                    }
                });
        Component range = Component.text(MineMenus.number(effective.glowRange()));
        set(32, Icons.item(Material.SPYGLASS, Icons.MORE_GLOW_RANGE, player, range, source(own.glowRange())),
                type -> {
                    if (type.isRightClick()) {
                        edit("glow-range default", s -> s.withGlow(null, s.glowInMine()));
                    } else if (allowed("settings", name)) {
                        ask(Message.GUI_PROMPT_GLOW_RANGE, answer -> {
                            boolean reset = answer.trim().equalsIgnoreCase("default");
                            Double typed = reset ? null : MineMenus.parsePositive(answer);
                            if (!reset && (typed == null || typed < 1 || typed > 256))
                                Message.GUI_INVALID_RANGE.send(player, answer, 1, 256);
                            else
                                edit("glow-range " + (reset ? "default" : MineMenus.number(typed)),
                                        s -> s.withGlow(typed, s.glowInMine()));
                        });
                    }
                });
        boolean inMine = MineSettings.on(effective.glowInMine());
        set(33, Icons.glow(Icons.item(Material.GLOW_INK_SAC, Icons.MORE_GLOW_IN_MINE, player,
                (inMine ? Message.GUI_ON : Message.GUI_OFF).component(player), source(own.glowInMine())), inMine),
                type -> edit("glow-in-mine", s -> s.withGlow(s.glowRange(), type.isRightClick() ? null : !inMine)));
        int limit = effective.glowLimit();
        set(34, Icons.item(Material.GLOWSTONE, Icons.MORE_GLOW_LIMIT, player, limit, source(own.glowLimit())), type -> {
            if (type.isRightClick()) {
                edit("glow-limit default", s -> s.withGlowLimit(null));
            } else if (allowed("settings", name)) {
                ask(Message.GUI_PROMPT_GLOW_LIMIT, answer -> {
                    boolean reset = answer.trim().equalsIgnoreCase("default");
                    Double typed = reset ? null : MineMenus.parsePositive(answer);
                    if (!reset && (typed == null || typed < 1 || typed > MineSettings.MAX_GLOW_LIMIT
                            || typed != Math.rint(typed))) {
                        Message.GUI_INVALID_RANGE.send(player, answer, 1, MineSettings.MAX_GLOW_LIMIT);
                    } else {
                        Integer blocks = reset ? null : typed.intValue();
                        edit("glow-limit " + (reset ? "default" : blocks), s -> s.withGlowLimit(blocks));
                    }
                }, MineSettings.MAX_GLOW_LIMIT);
            }
        });
        Component hitRange = effective.hitRange() == null ? Message.GUI_HIT_RANGE_HITTERS.component(player)
                : Component.text(MineMenus.number(effective.hitRange()));
        set(30, Icons.glow(Icons.item(Material.TARGET, Icons.MORE_HIT_RANGE, player, hitRange,
                source(own.hitRange())), own.hitRange() != null), type -> {
            if (type.isRightClick()) {
                edit("hit-range default", s -> s.withHitRange(null));
            } else if (allowed("settings", name)) {
                ask(Message.GUI_PROMPT_HIT_RANGE, answer -> {
                    boolean reset = answer.trim().equalsIgnoreCase("default");
                    Double typed = reset ? null : MineMenus.parsePositive(answer);
                    if (!reset && (typed == null || typed < 1 || typed > 64))
                        Message.GUI_INVALID_RANGE.send(player, answer, 1, 64);
                    else
                        edit("hit-range " + (reset ? "default" : MineMenus.number(typed)),
                                s -> s.withHitRange(typed));
                });
            }
        });
    }

    private void askDeniedCooldown() {
        if (!allowed("settings", name))
            return;
        ask(Message.GUI_PROMPT_BREAK_DENIED_COOLDOWN, answer -> {
            String typed = answer.trim();
            boolean reset = typed.equalsIgnoreCase("default");
            Optional<Duration> parsed = reset ? Optional.empty()
                    : typed.equalsIgnoreCase("none") || typed.equals("0") ? Optional.of(Duration.ZERO)
                    : Durations.parse(typed);
            if (!reset && parsed.isEmpty())
                Message.GUI_INVALID_COOLDOWN.send(player, answer);
            else
                edit("break-denied-cooldown " + typed, s -> s.withBreakDeniedCooldown(parsed.orElse(null)));
        });
    }

    /** One of the own texts: left click types it, right click goes back to the language file's. */
    private void text(int slot, Material material, Icons.Icon icon, String key, MineSettings own,
            MineSettings effective) {
        String current = effective.text(key);
        Component shown = current == null ? Message.GUI_TEXT_FROM_LANGUAGE.component(player)
                : current.isEmpty() ? Message.GUI_TEXT_EMPTY.component(player)
                : Lang.get().parseSettingText(current, player);
        set(slot, Icons.glow(Icons.item(material, icon, player, shown, source(own.text(key))), own.text(key) != null),
                type -> {
                    if (type.isRightClick()) {
                        edit(key + " default", s -> s.withText(key, null));
                    } else if (allowed("settings", name)) {
                        ask(Message.GUI_PROMPT_SETTING_TEXT, answer -> {
                            String typed = answer.strip();
                            if (typed.equalsIgnoreCase("default"))
                                edit(key + " default", s -> s.withText(key, null));
                            else if (key.equals("full-inventory-text") && DropsMenu.isOff(typed))
                                edit(key + " none", s -> s.withText(key, ""));
                            else if (!typed.isEmpty())
                                edit(key, s -> s.withText(key, typed));
                        });
                        if (current != null && !current.isEmpty())
                            ChatInput.showCurrent(player, current);
                    }
                });
    }

    private void edit(String what, UnaryOperator<MineSettings> change) {
        editMine(name, "settings", what, mine -> mine.withSettings(change.apply(mine.settings())));
    }

    private Component source(@Nullable Object own) {
        return (own != null ? Message.GUI_SOURCE_MINE : Message.GUI_SOURCE_DEFAULTS).component(player);
    }
}
