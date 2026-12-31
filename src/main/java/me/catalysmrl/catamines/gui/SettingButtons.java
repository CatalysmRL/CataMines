package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.gui.Prompts.Refused;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.BlocksLeft;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.ResetConditions;
import me.catalysmrl.catamines.model.Xp;
import me.catalysmrl.catamines.model.yaml.Durations;
import me.catalysmrl.catamines.rules.CompiledRules;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * The buttons of {@link MineSettingsMenu}, which decides where they go. Settings that belong together share a button,
 * with the same clicks everywhere: left click switches the main one, right click opens a window with all of them, and Q
 * puts all of them back to the defaults from {@code config.yml}. Settings with one value to type ask for it on any
 * click. Buttons glint when the setting is on. Needs {@code catamines.settings}.
 */
final class SettingButtons {

    enum Setting {
        TIMER, REMAINING, RESET_STYLE, WARNINGS, RESET_TELEPORT,
        COUNTDOWN, GLOW,
        BREAK_REQUIRES, BREAK_DENIED, HITS, REGENERATE,
        DROPS_TO, XP, DROP_MULTIPLIER, MINE_DROPS
    }

    private final Menu menu;
    private final CataMines plugin;
    private final Player player;
    private final String name;
    private final Mine mine;
    private final MineSettings own;
    private final MineSettings effective;

    SettingButtons(Menu menu, CataMines plugin, Player player, Mine mine) {
        this.menu = menu;
        this.plugin = plugin;
        this.player = player;
        this.name = mine.name();
        this.mine = mine;
        this.own = mine.definition().settings();
        this.effective = plugin.getResetter().effective(mine).settings();
    }

    void place(Setting setting, int slot) {
        switch (setting) {
            case TIMER -> timer(slot);
            case REMAINING -> remaining(slot);
            case RESET_STYLE -> resetStyle(slot);
            case RESET_TELEPORT -> resetTeleport(slot);
            case WARNINGS -> warnings(slot);
            case COUNTDOWN -> countdown(slot);
            case GLOW -> glow(slot);
            case BREAK_REQUIRES -> breakRequires(slot);
            case BREAK_DENIED -> breakDenied(slot);
            case HITS -> hits(slot);
            case REGENERATE -> RegenerateButton.forMine(menu, plugin, player, slot, name, own, effective,
                    source(own.regenerate(), own.regenerateBlock(), own.regeneratePlaceholder()),
                    (what, values) -> edit(what, s -> s.withRegenerate(values.regenerate(), values.block(),
                            values.placeholder())));
            case DROPS_TO -> dropsTo(slot);
            case XP -> xp(slot);
            case DROP_MULTIPLIER -> dropMultiplier(slot);
            case MINE_DROPS -> menu.set(slot, Icons.item(Material.CHEST_MINECART, Icons.MINE_DROPS, player,
                    mine.definition().drops().items().size()),
                    type -> DropsMenu.ofMine(plugin, player, menu, name).open());
        }
    }

    /** Places a button: Q (or ctrl + Q) runs {@code reset}, other clicks {@code click}. */
    private void button(int slot, ItemStack item, Runnable reset, Menu.Click click) {
        menu.set(slot, item, type -> {
            if (type == ClickType.DROP || type == ClickType.CONTROL_DROP)
                reset.run();
            else
                click.run(type);
        });
    }

    // ---- Resets ----

    /** The reset timer. Runs {@code /cm timer}. */
    private void timer(int slot) {
        ResetConditions reset = mine.definition().reset();
        long timer = reset.timer() == null ? 0 : reset.timer().toSeconds();
        button(slot, Icons.item(Material.CLOCK, Icons.MINE_TIMER, player, timer(player, reset)),
                () -> setTimer("off"), type -> {
            switch (type) {
                case SHIFT_LEFT -> setTimer(timer + 60 + "s");
                case SHIFT_RIGHT -> setTimer(timer <= 60 ? "off" : timer - 60 + "s");
                default -> {
                    if (menu.allowed("timer", name))
                        menu.ask(Message.GUI_PROMPT_TIMER, Input.time(true, reset.timer())
                                .or(Message.GUI_WINDOW_OFF, "off"),
                                answer -> setTimer(answer.equals("0s") ? "off" : answer));
                }
            }
        });
    }

    private void setTimer(String value) {
        menu.command("timer", name, "timer " + name + " " + value);
        menu.refresh();
    }

    /** Reset at this many blocks left. Runs {@code /cm remaining}. */
    private void remaining(int slot) {
        ResetConditions reset = mine.definition().reset();
        button(slot, Icons.item(Material.STONE_PICKAXE, Icons.MINE_REMAINING, player, remaining(player, reset)),
                () -> setRemaining("off"), type -> {
            switch (type) {
                case SHIFT_LEFT -> stepRemaining(reset.remaining(), 1);
                case SHIFT_RIGHT -> stepRemaining(reset.remaining(), -1);
                default -> {
                    if (menu.allowed("remaining", name))
                        menu.ask(Message.GUI_PROMPT_REMAINING, Input.slider(0, 99, 1, "%",
                                reset.remaining() == null ? null : reset.remaining().toString())
                                .or(Message.GUI_WINDOW_FULLY_MINED, "0").or(Message.GUI_WINDOW_OFF, "off"),
                                answer -> setRemaining(answer.trim()));
                }
            }
        });
    }

    private void setRemaining(String value) {
        menu.command("remaining", name, "remaining " + name + " " + value);
        menu.refresh();
    }

    /** One step more or less: 5% for a percent, 10 blocks for a number; less than 0 turns it off. */
    private void stepRemaining(@Nullable BlocksLeft current, int direction) {
        if (current == null) {
            if (direction > 0)
                setRemaining("5%");
            return;
        }
        double next = current.amount() + direction * (current.percent() ? 5 : 10);
        if (current.percent())
            next = Math.min(95, next);
        next = Math.max(0, next);
        setRemaining(current.amount() == 0 && direction < 0 ? "off"
                : (current.percent() ? BlocksLeft.percent(next) : BlocksLeft.blocks((long) next)).toString());
    }

    static Object timer(Player player, ResetConditions reset) {
        return reset.timer() == null ? Message.GUI_OFF.component(player)
                : Lang.get().time(reset.timer().toSeconds(), "short", player);
    }

    static Object remaining(Player player, ResetConditions reset) {
        return reset.remaining() == null ? Message.GUI_OFF.component(player) : reset.remaining().toString();
    }

    private void resetStyle(int slot) {
        MineSettings.ResetStyle style = effective.resetStyle();
        button(slot, Icons.glow(Icons.item(switch (style) {
                    case INSTANT -> Material.PISTON;
                    case RISING -> Material.MAGMA_BLOCK;
                    case FALLING -> Material.SAND;
                    case RANDOM -> Material.AMETHYST_CLUSTER;
                    default -> Material.COMPASS;
                }, Icons.SETTINGS_RESET_STYLE, player, resetStyle(player, style),
                Durations.format(effective.resetTime()), source(own.resetStyle(), own.resetTime())),
                style != MineSettings.ResetStyle.INSTANT),
                () -> edit("reset-style default", s -> s.withReset(null, null)), type -> {
            if (type.isRightClick()) {
                form(List.of(new Field.Choice("style", Message.GUI_WINDOW_STYLE, key(style),
                        options(MineSettings.ResetStyle.values(), s -> resetStyle(player, s))),
                        Field.slider("time", Message.GUI_WINDOW_FILL_TIME, 1, 60, 1, "s",
                                Durations.format(effective.resetTime()))), answers -> edit("reset-style", s -> {
                    MineSettings.ResetStyle changed = answers.changed("style")
                            ? value(MineSettings.ResetStyle.class, answers.get("style")) : s.resetStyle();
                    if (!answers.changed("time"))
                        return s.withReset(changed, s.resetTime());
                    Duration time = Durations.parse(answers.get("time")).orElse(Duration.ZERO);
                    if (time.toSeconds() < 1 || time.toSeconds() > 600)
                        throw new Refused(Message.GUI_INVALID_RESET_TIME, answers.get("time"));
                    return s.withReset(changed, time);
                }));
            } else {
                MineSettings.ResetStyle next = next(style, MineSettings.ResetStyle.values());
                edit("reset-style " + key(next), s -> s.withReset(next, s.resetTime()));
            }
        });
    }

    private void resetTeleport(int slot) {
        MineSettings.ResetTeleport mode = effective.resetTeleport();
        button(slot, Icons.item(Material.ENDER_EYE, Icons.SETTINGS_TELEPORT, player, teleportText(mode),
                source(own.resetTeleport())),
                () -> edit("reset-teleport default", s -> s.withResetTeleport(null, null)), type -> {
            switch (mode) {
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
    }

    private Component teleportText(MineSettings.ResetTeleport mode) {
        MineSettings.Position at = effective.resetTeleportLocation();
        if (mode == MineSettings.ResetTeleport.NONE)
            return Message.GUI_TELEPORT_NONE.component(player);
        if (mode == MineSettings.ResetTeleport.LOCATION && at != null)
            return Message.GUI_TELEPORT_LOCATION.component(player, at.world() + " " + MineMenus.number(at.x()) + " "
                    + MineMenus.number(at.y()) + " " + MineMenus.number(at.z()));
        return Message.GUI_TELEPORT_TOP.component(player);
    }

    /** The warnings before a reset and the message after it. */
    private void warnings(int slot) {
        boolean warnings = MineSettings.on(effective.warnings());
        boolean reset = MineSettings.on(effective.resetMessage());
        String times = effective.warningTimes().isEmpty() ? "-" : String.join(", ", effective.warningTimes().stream()
                .map(t -> Lang.get().time(t.toSeconds(), "short", player)).toList());
        button(slot, Icons.glow(Icons.item(Material.BELL, Icons.SETTINGS_WARNINGS, player, onOff(warnings), times,
                text("warning-text"), onOff(reset), text("reset-text"),
                Prompts.audience(player, effective.messagesTo()),
                source(own.warnings(), own.warningTimes(), own.warningText(), own.resetMessage(), own.resetText(),
                        own.messagesTo())), warnings || reset),
                () -> edit("warnings default", s -> s.withWarnings(null).withWarningTimes(null)
                        .withResetMessage(null).withMessagesTo(null).withText("warning-text", null)
                        .withText("reset-text", null)), type -> {
            if (!type.isRightClick()) {
                edit("warnings", s -> s.withWarnings(!warnings));
                return;
            }
            String current = String.join(", ", effective.warningTimes().stream().map(Durations::format).toList());
            form(List.of(new Field.Toggle("warnings", Message.GUI_WINDOW_ENABLE_WARNINGS, warnings),
                    new Field.Text("times", Message.GUI_WINDOW_TIMES, current), textField("warning-text"),
                    new Field.Toggle("reset", Message.GUI_WINDOW_ENABLE_RESET_MESSAGE, reset), textField("reset-text"),
                    audience(effective.messagesTo())), answers -> edit("warnings", s -> {
                if (answers.changed("warnings"))
                    s = s.withWarnings(!warnings);
                if (answers.changed("reset"))
                    s = s.withResetMessage(!reset);
                if (answers.changed("times")) {
                    List<Duration> typed = answers.get("times").isEmpty() ? List.of()
                            : parseTimes(answers.get("times"));
                    if (typed == null)
                        throw new Refused(Message.GUI_INVALID_TIMES, answers.get("times"));
                    s = s.withWarningTimes(typed.isEmpty() ? null : typed);
                }
                if (answers.changed("who"))
                    s = s.withMessagesTo(targeter(answers, "messages-to"));
                return withText(withText(s, answers, "warning-text"), answers, "reset-text");
            }));
        });
    }

    // ---- Display ----

    private void countdown(int slot) {
        MineSettings.Countdown mode = effective.countdown();
        MineSettings.BarColor color = effective.bossbarColor();
        MineSettings.BarStyle style = effective.bossbarStyle();
        button(slot, Icons.glow(Icons.item(mode == MineSettings.Countdown.BOSSBAR ? Material.DRAGON_HEAD
                : Material.CLOCK, Icons.SETTINGS_COUNTDOWN, player, countdown(player, mode), text("countdown-text"),
                Prompts.audience(player, effective.countdownTo()), Component.text(key(color), barColor(color)),
                key(style), source(own.countdown(), own.countdownText(), own.countdownTo(), own.bossbarColor(),
                        own.bossbarStyle())), mode != MineSettings.Countdown.NONE),
                () -> edit("countdown default", s -> s.withCountdown(null).withCountdownTo(null).withBossbar(null, null)
                        .withText("countdown-text", null)), type -> {
            if (!type.isRightClick()) {
                edit("countdown", s -> s.withCountdown(next(mode, MineSettings.Countdown.values())));
                return;
            }
            form(List.of(new Field.Choice("mode", Message.GUI_WINDOW_SHOWN_AS, key(mode),
                    options(MineSettings.Countdown.values(), m -> countdown(player, m))), textField("countdown-text"),
                    audience(effective.countdownTo()),
                    new Field.Choice("color", Message.GUI_WINDOW_BAR_COLOR, key(color),
                            options(MineSettings.BarColor.values(), c -> Component.text(key(c), barColor(c)))),
                    new Field.Choice("style", Message.GUI_WINDOW_BAR_STYLE, key(style),
                            options(MineSettings.BarStyle.values(), b -> Component.text(key(b))))),
                    answers -> edit("countdown", s -> {
                if (answers.changed("mode"))
                    s = s.withCountdown(value(MineSettings.Countdown.class, answers.get("mode")));
                if (answers.changed("who"))
                    s = s.withCountdownTo(targeter(answers, "countdown-to"));
                if (answers.changed("color"))
                    s = s.withBossbar(value(MineSettings.BarColor.class, answers.get("color")), s.bossbarStyle());
                if (answers.changed("style"))
                    s = s.withBossbar(s.bossbarColor(), value(MineSettings.BarStyle.class, answers.get("style")));
                return withText(s, answers, "countdown-text");
            }));
        });
    }

    private void glow(int slot) {
        boolean inMine = MineSettings.on(effective.glowInMine());
        button(slot, Icons.item(Material.GLOW_INK_SAC, Icons.SETTINGS_GLOW, player,
                MineMenus.number(effective.glowRange()), effective.glowLimit(), onOff(inMine),
                source(own.glowRange(), own.glowLimit(), own.glowInMine())),
                () -> edit("glow default", s -> s.withGlow(null, null).withGlowLimit(null)), type -> {
            if (type.isRightClick())
                form(List.of(Field.slider("range", Message.GUI_WINDOW_GLOW_RANGE, 1, 256, 1, "",
                        MineMenus.number(effective.glowRange())),
                        Field.slider("limit", Message.GUI_WINDOW_GLOW_LIMIT, 100, MineSettings.MAX_GLOW_LIMIT, 100, "",
                                String.valueOf(effective.glowLimit())),
                        new Field.Toggle("in-mine", Message.GUI_WINDOW_GLOW_IN_MINE, inMine)),
                        answers -> edit("glow", s -> {
                    if (answers.changed("range"))
                        s = s.withGlow(number(answers.get("range"), 1, 256), s.glowInMine());
                    if (answers.changed("limit"))
                        s = s.withGlowLimit((int) Math.round(number(answers.get("limit"), 1,
                                MineSettings.MAX_GLOW_LIMIT)));
                    return answers.changed("in-mine") ? s.withGlow(s.glowRange(), answers.get("in-mine").equals("true"))
                            : s;
                }));
            else
                edit("glow-in-mine", s -> s.withGlow(s.glowRange(), !inMine));
        });
    }

    // ---- Mining ----

    /**
     * The conditions to mine here. The mine gets its own list on the first change, starting from the default's
     * lines, so editing never loses them.
     */
    private void breakRequires(int slot) {
        List<String> current = effective.breakRequiresOrEmpty();
        button(slot, Icons.glow(Icons.item(Material.IRON_PICKAXE, Icons.SETTINGS_BREAK_REQUIRES, player,
                current.size(), source(own.breakRequires())), !current.isEmpty()),
                () -> edit("break-requires default", s -> s.withBreakRequires(null)), type -> {
            LinesMenu.Kind kind = new LinesMenu.Kind(Message.GUI_TITLE_BREAK_REQUIRES.component(player, name),
                    Icons.CONDITION_ADD, Message.GUI_PROMPT_CONDITION, 0, null, "settings");
            new LinesMenu(plugin, player, menu, name, kind, "break-requires",
                    d -> d.settings().breakRequires() != null ? d.settings().breakRequires() : current,
                    (d, lines) -> d.withSettings(d.settings().withBreakRequires(lines))).open();
        });
    }

    private void breakDenied(int slot) {
        String denied = effective.activeBreakDenied();
        MineSettings.DeniedDisplay display = effective.breakDeniedDisplay();
        Duration cooldown = effective.breakDeniedCooldown();
        button(slot, Icons.item(Material.OAK_SIGN, Icons.SETTINGS_BREAK_DENIED, player,
                denied == null ? Message.GUI_SETTING_NONE.component(player)
                        : Lang.get().parseSettingText(denied, player),
                deniedDisplay(display),
                cooldown.isZero() ? Message.GUI_SETTING_NONE.component(player)
                        : Component.text(Durations.format(cooldown)),
                source(own.breakDenied(), own.breakDeniedDisplay(), own.breakDeniedCooldown())),
                () -> edit("break-denied default", s -> s.withBreakDenied(null).withBreakDeniedDisplay(null)
                        .withBreakDeniedCooldown(null)), type -> {
            if (type.isRightClick())
                form(List.of(new Field.Text("text", Message.GUI_WINDOW_DENIED_TEXT, denied == null ? "" : denied),
                        new Field.Choice("display", Message.GUI_WINDOW_SHOWN_IN, key(display),
                                options(MineSettings.DeniedDisplay.values(), this::deniedDisplay)),
                        Field.time("cooldown", Message.GUI_WINDOW_COOLDOWN, false, Durations.format(cooldown))),
                        answers -> edit("break-denied", s -> {
                    if (answers.changed("text"))
                        s = s.withBreakDenied(DropsMenu.isOff(answers.get("text")) ? "" : answers.get("text"));
                    if (answers.changed("display"))
                        s = s.withBreakDeniedDisplay(value(MineSettings.DeniedDisplay.class, answers.get("display")));
                    return answers.changed("cooldown") ? s.withBreakDeniedCooldown(time(answers.get("cooldown"))) : s;
                }));
            else
                edit("break-denied-display", s -> s.withBreakDeniedDisplay(
                        next(display, MineSettings.DeniedDisplay.values())));
        });
    }

    private Component deniedDisplay(MineSettings.DeniedDisplay display) {
        return (switch (display) {
            case CHAT -> Message.GUI_DENIED_CHAT;
            case ACTIONBAR -> Message.GUI_DENIED_ACTIONBAR;
            case SUBTITLE -> Message.GUI_DENIED_SUBTITLE;
        }).component(player);
    }

    /** The hits left of blocks with {@code hits:}: how they're shown, the text and who near the block sees it. */
    private void hits(int slot) {
        MineSettings.HitDisplay display = effective.hitDisplay();
        button(slot, Icons.item(switch (display) {
                    case BOSSBAR -> Material.DRAGON_HEAD;
                    case ACTIONBAR -> Material.OAK_SIGN;
                    case TEXT -> Material.NAME_TAG;
                    case NONE -> Material.ANVIL;
                }, Icons.SETTINGS_HIT_DISPLAY, player, hitDisplay(display), text("hit-text"),
                effective.hitRange() == null ? Message.GUI_HIT_RANGE_HITTERS.component(player)
                        : Component.text(MineMenus.number(effective.hitRange())),
                source(own.hitDisplay(), own.hitText(), own.hitRange())),
                () -> edit("hit-display default", s -> s.withHitDisplay(null).withText("hit-text", null)
                        .withHitRange(null)), type -> {
            if (type.isRightClick())
                form(List.of(new Field.Choice("mode", Message.GUI_WINDOW_SHOWN_AS, key(display),
                        options(MineSettings.HitDisplay.values(), this::hitDisplay)), textField("hit-text"),
                        Field.slider("range", Message.GUI_WINDOW_HIT_RANGE, 0, 64, 1, "", effective.hitRange() == null
                                ? "0" : MineMenus.number(effective.hitRange()))), answers -> edit("hit-display", s -> {
                    if (answers.changed("mode"))
                        s = s.withHitDisplay(value(MineSettings.HitDisplay.class, answers.get("mode")));
                    if (answers.changed("range"))
                        s = s.withHitRange(answers.get("range").equals("0") ? null
                                : number(answers.get("range"), 1, 64));
                    return withText(s, answers, "hit-text");
                }));
            else
                edit("hit-display", s -> s.withHitDisplay(next(display, MineSettings.HitDisplay.values())));
        });
    }

    private Component hitDisplay(MineSettings.HitDisplay display) {
        return (switch (display) {
            case TEXT -> Message.GUI_HIT_DISPLAY_TEXT;
            case BOSSBAR -> Message.GUI_HIT_DISPLAY_BOSSBAR;
            case ACTIONBAR -> Message.GUI_HIT_DISPLAY_ACTIONBAR;
            case NONE -> Message.GUI_HIT_DISPLAY_NONE;
        }).component(player);
    }

    // ---- Drops ----

    /** Where drops go, and what happens to those that don't fit into the inventory. */
    private void dropsTo(int slot) {
        MineSettings.DropsTo to = effective.dropsTo();
        MineSettings.FullInventory full = effective.fullInventory();
        button(slot, Icons.item(to == MineSettings.DropsTo.INVENTORY ? Material.CHEST : Material.GRASS_BLOCK,
                Icons.SETTINGS_DROPS_TO, player, dropsTo(to), fullInventory(full), text("full-inventory-text"),
                source(own.dropsTo(), own.fullInventory(), own.fullInventoryText())),
                () -> edit("drops-to default", s -> s.withDropsTo(null).withFullInventory(null)
                        .withText("full-inventory-text", null)), type -> {
            if (!type.isRightClick()) {
                edit("drops-to", s -> s.withDropsTo(next(to, MineSettings.DropsTo.values())));
                return;
            }
            form(List.of(new Field.Choice("to", Message.GUI_WINDOW_DROPS_TO, key(to),
                    options(MineSettings.DropsTo.values(), this::dropsTo)),
                    new Field.Choice("full", Message.GUI_WINDOW_FULL_INVENTORY, key(full),
                            options(MineSettings.FullInventory.values(), this::fullInventory)),
                    textField("full-inventory-text")), answers -> edit("drops-to", s -> {
                if (answers.changed("to"))
                    s = s.withDropsTo(value(MineSettings.DropsTo.class, answers.get("to")));
                if (answers.changed("full"))
                    s = s.withFullInventory(value(MineSettings.FullInventory.class, answers.get("full")));
                // Emptied, there's no message
                String text = answers.get("full-inventory-text");
                return answers.changed("full-inventory-text") && (text.isEmpty() || DropsMenu.isOff(text))
                        ? s.withText("full-inventory-text", "") : withText(s, answers, "full-inventory-text");
            }));
        });
    }

    private Component dropsTo(MineSettings.DropsTo to) {
        return (to == MineSettings.DropsTo.INVENTORY ? Message.GUI_DROPS_INVENTORY : Message.GUI_DROPS_GROUND)
                .component(player);
    }

    private Component fullInventory(MineSettings.FullInventory full) {
        return (switch (full) {
            case DROP -> Message.GUI_FULL_INVENTORY_DROP;
            case OWNED -> Message.GUI_FULL_INVENTORY_OWNED;
            case STOP -> Message.GUI_FULL_INVENTORY_STOP;
        }).component(player);
    }

    private void xp(int slot) {
        button(slot, Icons.item(Material.EXPERIENCE_BOTTLE, Icons.SETTINGS_XP, player, effective.xp().toString(),
                source(own.xp())), () -> edit("xp default", s -> s.withXp(null)), type -> {
            ask(Message.GUI_PROMPT_XP, xpInput(effective.xp()), answer -> {
                try {
                    Xp typed = Xp.parse(answer);
                    edit("xp " + typed, s -> s.withXp(typed));
                } catch (IllegalArgumentException e) {
                    Message.GUI_INVALID_XP.send(player, answer);
                }
            });
        });
    }

    static Input xpInput(@Nullable Xp current) {
        return Input.range(0, 100, current == null || current.vanilla() ? null : current.toString())
                .or(Message.GUI_WINDOW_VANILLA, "vanilla").or(Message.GUI_WINDOW_NO_XP, "0");
    }

    private void dropMultiplier(int slot) {
        String multiplier = effective.dropMultiplier() == null ? "1" : effective.dropMultiplier();
        button(slot, Icons.glow(Icons.item(Material.GOLD_INGOT, Icons.SETTINGS_DROP_MULTIPLIER, player, multiplier,
                source(own.dropMultiplier())), !multiplier.equals("1")),
                () -> edit("drop-multiplier default", s -> s.withDropMultiplier(null)), type -> {
            ask(Message.GUI_PROMPT_DROP_MULTIPLIER, Input.slider(0.5, 10, 0.5, multiplier)
                    .or(Message.GUI_WINDOW_DEFAULT, "default"), answer -> {
                if (isDefault(answer))
                    edit("drop-multiplier default", s -> s.withDropMultiplier(null));
                else if (!answer.isEmpty()) // bad math is refused with the problem shown
                    menu.editMineChecked(name, "settings", "drop-multiplier " + answer,
                            d -> d.withSettings(d.settings().withDropMultiplier(answer)));
            });
        });
    }

    // ---- Helpers ----

    /** An own text ({@link MineSettings#text}) as it looks, or that it comes from the language file. */
    private Component text(String key) {
        String current = effective.text(key);
        return current == null ? Message.GUI_TEXT_FROM_LANGUAGE.component(player)
                : current.isEmpty() ? Message.GUI_TEXT_EMPTY.component(player)
                : Lang.get().parseSettingText(current, player);
    }

    private static Field audience(String current) {
        return new Field.Audience("who", Message.GUI_WINDOW_WHO, current, false);
    }

    /** The targeter picked or typed in {@link #audience}, checked; null (the default) if it was emptied. */
    private @Nullable String targeter(Prompts.Answers answers, String key) {
        String targeter = answers.get("who");
        if (targeter.isEmpty() || isDefault(targeter))
            return null;
        List<String> problems = new ArrayList<>();
        if (!targeter.startsWith("@"))
            problems.add("'" + targeter + "' must start with @, like @playersInMine");
        else
            CompiledRules.compileTargeter(targeter, key, plugin.getRuleRegistry(), plugin.getLogger(), problems);
        if (!problems.isEmpty())
            throw new Refused(Message.GUI_INVALID_TARGETER, problems.getFirst());
        return targeter;
    }

    /** The field for one of the own texts; without one it starts with the language file's. */
    private Field textField(String key) {
        String current = effective.text(key);
        Message label = switch (key) {
            case "warning-text" -> Message.GUI_WINDOW_WARNING_TEXT;
            case "reset-text" -> Message.GUI_WINDOW_RESET_TEXT;
            case "full-inventory-text" -> Message.GUI_WINDOW_DENIED_TEXT;
            default -> Message.GUI_WINDOW_TEXT;
        };
        return new Field.Text(key, label, current == null ? languageText(key) : current);
    }

    /** What the language file has for one of the own texts. */
    private String languageText(String key) {
        Message message = switch (key) {
            case "warning-text" -> Message.MINE_WARNING;
            case "reset-text" -> Message.MINE_RESET;
            case "countdown-text" -> Message.MINE_COUNTDOWN;
            case "hit-text" -> Message.MINE_HIT_MANY;
            case "full-inventory-text" -> Message.MINE_FULL_INVENTORY;
            default -> throw new IllegalArgumentException(key);
        };
        Lang lang = Lang.get();
        return lang.translations().text(lang.language(player), message.key()).replace("\n", "<newline>");
    }

    /** The settings with the text typed in a {@link #textField}, if it changed. Emptied, it's the default again. */
    private MineSettings withText(MineSettings settings, Prompts.Answers answers, String key) {
        if (!answers.changed(key))
            return settings;
        String typed = answers.get(key);
        return settings.withText(key, typed.isEmpty() || isDefault(typed) || typed.equals(languageText(key)) ? null
                : typed);
    }

    private static double number(String typed, int min, int max) {
        Double number = MineMenus.parsePositive(typed);
        if (number == null || number < min || number > max)
            throw new Refused(Message.GUI_INVALID_RANGE, typed, min, max);
        return number;
    }

    private static Duration time(String typed) {
        return typed.isEmpty() || typed.equals("0") || typed.equalsIgnoreCase("none") ? Duration.ZERO
                : Durations.parse(typed).orElseThrow(() -> new Refused(Message.GUI_INVALID_TIME, typed));
    }

    private static <T extends Enum<T>> List<Field.Option> options(T[] values, Function<T, Component> text) {
        return Arrays.stream(values).map(value -> new Field.Option(key(value), text.apply(value))).toList();
    }

    /** The value of a {@link #key}. */
    private static <T extends Enum<T>> T value(Class<T> type, String key) {
        return Enum.valueOf(type, key.toUpperCase(Locale.ROOT).replace('-', '_'));
    }

    private static TextColor barColor(MineSettings.BarColor color) {
        return switch (color) {
            case PINK -> NamedTextColor.LIGHT_PURPLE;
            case BLUE -> NamedTextColor.BLUE;
            case RED -> NamedTextColor.RED;
            case GREEN -> NamedTextColor.GREEN;
            case YELLOW -> NamedTextColor.YELLOW;
            case PURPLE -> NamedTextColor.DARK_PURPLE;
            case WHITE -> NamedTextColor.WHITE;
        };
    }

    /** Opens a window with several settings if the player may change them. */
    private void form(List<Field> fields, Consumer<Prompts.Answers> answer) {
        if (menu.allowed("settings", name))
            menu.form(fields, answer);
    }

    /** Asks for one value if the player may change settings, then opens the menu again. */
    private void ask(Message prompt, Input input, Consumer<String> answer) {
        if (menu.allowed("settings", name))
            menu.ask(prompt, input, typed -> answer.accept(typed.strip()));
    }

    /** Changes the mine's own settings, saves them and records undo. */
    private void edit(String what, UnaryOperator<MineSettings> change) {
        menu.editMine(name, "settings", what, mine -> mine.withSettings(change.apply(mine.settings())));
    }

    /** Whether any of a button's values is the mine's own, or all are the defaults from config.yml. */
    private Component source(@Nullable Object... own) {
        return (Arrays.stream(own).anyMatch(Objects::nonNull) ? Message.GUI_SOURCE_MINE
                : Message.GUI_SOURCE_DEFAULTS).component(player);
    }

    private Component onOff(boolean on) {
        return (on ? Message.GUI_ON : Message.GUI_OFF).component(player);
    }

    private static boolean isDefault(String answer) {
        return answer.equalsIgnoreCase("default");
    }

    private static <T extends Enum<T>> T next(T current, T[] values) {
        return values[(current.ordinal() + 1) % values.length];
    }

    /** The value as it's written in the mine file. */
    private static String key(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }

    /** How a reset fills the mine, as menu text. */
    private static Component resetStyle(Player viewer, MineSettings.ResetStyle style) {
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
    static Component countdown(Player viewer, MineSettings.Countdown mode) {
        return (switch (mode) {
            case ACTIONBAR -> Message.GUI_COUNTDOWN_ACTIONBAR;
            case BOSSBAR -> Message.GUI_COUNTDOWN_BOSSBAR;
            case NONE -> Message.GUI_COUNTDOWN_NONE;
        }).component(viewer);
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
}
