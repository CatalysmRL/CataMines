package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.gui.Prompts.Refused;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Hologram;
import me.catalysmrl.catamines.model.HologramStyle;
import me.catalysmrl.catamines.model.MineDefaults;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.yaml.Ticks;
import me.catalysmrl.catamines.reset.GlowingBlocks;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * A menu that changes one hologram of a mine (needs {@code catamines.hologram}), with the buttons for how its text
 * looks: a hologram's own style, or a line's (whose unset values come from the hologram). The clicks are
 * the same as in {@link SettingButtons}: left goes to the next common value, right opens a window, Q unsets it.
 */
abstract class HologramEditMenu extends Menu {

    protected final String mine;
    protected final int index;

    HologramEditMenu(CataMines plugin, Player player, Menu parent, String mine, int index) {
        super(plugin, player, parent);
        this.mine = mine;
        this.index = index;
    }

    /** The hologram, or null if it's gone (the menu then goes back). */
    protected final @Nullable Hologram hologram() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition).map(MineDefinition::holograms)
                .filter(list -> index < list.size()).map(list -> list.get(index)).orElse(null);
    }

    /** Opens the parent if the hologram is gone. @return the hologram */
    protected final @Nullable Hologram hologramOrBack() {
        Hologram hologram = hologram();
        if (hologram == null)
            Bukkit.getScheduler().runTask(plugin, () -> parent.open());
        return hologram;
    }

    /** {@code mine-defaults} of config.yml and the hologram defaults and presets of holograms.yml. */
    protected final MineDefaults defaults() {
        return plugin.getResetter().defaults();
    }

    /** Changes the hologram, with undo ({@code what} is for its history). */
    protected final void edit(String what, UnaryOperator<Hologram> change) {
        editMine(mine, "hologram", "hologram " + (index + 1) + " " + what, d -> {
            if (index >= d.holograms().size())
                return d;
            List<Hologram> holograms = new ArrayList<>(d.holograms());
            holograms.set(index, change.apply(holograms.get(index)));
            return d.withHolograms(holograms);
        });
    }

    // ---- The style ----

    /** The style this menu changes. */
    protected abstract HologramStyle style(Hologram hologram);

    /** What unset values of {@link #style} are (the hologram's for a line). */
    protected abstract HologramStyle base(Hologram hologram);

    protected abstract Hologram withStyle(Hologram hologram, HologramStyle style);

    /**
     * Where a look value shows from: set here, or (unset) where it's inherited from (the preset, holograms.yml or the
     * hologram).
     */
    protected abstract Component source(Hologram hologram, Function<HologramStyle, Object> key);

    /** The slots of the look buttons. */
    private static final int SIZE = 11, OUTLINE = 12, BACKGROUND = 14, VISIBILITY = 15;
    /** The brightness choice for none: the light where it is. */
    private static final String WORLD_LIGHT = "world";
    private static final List<Double> SIZES = List.of(0.5, 1.0, 1.5, 2.0, 3.0, 4.0, 6.0, 8.0);
    private static final List<String> OUTLINES = List.of("none", "black", "dark_gray", "white", "gold", "dark_red",
            "dark_blue", "dark_green", "dark_purple");
    private static final List<String> BACKGROUNDS = List.of("default", "none", "#000000", "#ff000000",
            "#80ffffff");

    /** The look buttons: size and alignment, outline and shadow, background, and how well it's seen. */
    protected final void styleButtons(Hologram hologram) {
        HologramStyle effective = style(hologram).over(base(hologram));
        size(hologram, effective);
        outline(hologram, effective);
        background(hologram, effective);
        visibility(hologram, effective);
    }

    private void size(Hologram hologram, HologramStyle effective) {
        double size = effective.sizeOrDefault();
        String align = effective.alignOrDefault();
        button(SIZE, Icons.item(Material.SLIME_BALL, Icons.HOLOGRAM_SIZE, player, MineMenus.number(size), align,
                source(hologram, s -> first(s.size(), s.align()))),
                () -> style("size default", s -> s.withSize(null).withAlign(null)),
                () -> style("size", s -> s.withSize(next(SIZES, size))),
                () -> editForm(List.of(Field.slider("size", Message.GUI_WINDOW_SIZE, HologramStyle.MIN_SIZE,
                        HologramStyle.MAX_SIZE, 0.1, "", MineMenus.number(size)),
                        new Field.Choice("align", Message.GUI_WINDOW_ALIGN, align, words(HologramStyle.ALIGNS))),
                        answers -> style("size", s -> {
                    if (answers.changed("size"))
                        s = s.withSize(number(answers.get("size"), HologramStyle.MIN_SIZE, HologramStyle.MAX_SIZE));
                    return answers.changed("align") ? s.withAlign(answers.get("align")) : s;
                })));
    }

    private void outline(Hologram hologram, HologramStyle effective) {
        String outline = effective.outlineColor();
        int width = effective.outlineWidthOrDefault();
        boolean shadow = effective.shadowOrDefault();
        button(OUTLINE, Icons.glow(Icons.item(Material.INK_SAC, Icons.HOLOGRAM_OUTLINE, player, color(outline), width,
                onOff(shadow), source(hologram, s -> first(s.outline(), s.outlineWidth(), s.shadow()))),
                outline != null),
                () -> style("outline default", s -> s.withOutline(null, null).withShadow(null)),
                () -> style("outline", s -> s.withOutline(next(OUTLINES, outline == null ? "none"
                        : outline.toLowerCase(Locale.ROOT)), s.outlineWidth())),
                () -> editForm(List.of(colorField("color", Message.GUI_WINDOW_OUTLINE, outline),
                        Field.slider("width", Message.GUI_WINDOW_OUTLINE_WIDTH, 1, 3, 1, "", String.valueOf(width)),
                        new Field.Toggle("shadow", Message.GUI_WINDOW_SHADOW, shadow)),
                        answers -> style("outline", s -> {
                    if (answers.changed("color")) {
                        String color = color(answers, "color");
                        s = s.withOutline(color == null ? "none" : color, s.outlineWidth());
                    }
                    if (answers.changed("width"))
                        s = s.withOutline(s.outline(), (int) number(answers.get("width"), 1, 3));
                    return answers.changed("shadow") ? s.withShadow(!shadow) : s;
                })));
    }

    private void background(Hologram hologram, HologramStyle effective) {
        String background = effective.backgroundOrDefault();
        button(BACKGROUND, Icons.item(Material.BLACK_STAINED_GLASS_PANE, Icons.HOLOGRAM_BACKGROUND, player,
                background(background), source(hologram, HologramStyle::background)),
                () -> style("background default", s -> s.withBackground(null)),
                () -> style("background", s -> s.withBackground(next(BACKGROUNDS,
                        background.toLowerCase(Locale.ROOT)))), () -> {
            if (allowed("hologram", mine))
                ask(Message.GUI_PROMPT_HOLOGRAM_BACKGROUND, Input.background(background.startsWith("#")
                        ? background : null).or(Message.GUI_WINDOW_DEFAULT, "default")
                        .or(Message.GUI_WINDOW_NONE, "none"), answer -> {
                    String typed = answer.trim().toLowerCase(Locale.ROOT);
                    if (HologramStyle.isBackground(typed))
                        style("background", s -> s.withBackground(typed));
                    else
                        Message.GUI_INVALID_HOLOGRAM_VALUE.send(player, answer);
                });
        });
    }

    private void visibility(Hologram hologram, HologramStyle effective) {
        int opacity = effective.opacityOrDefault();
        Integer brightness = effective.brightness();
        boolean seeThrough = effective.seeThroughOrDefault();
        List<Field.Option> lights = new ArrayList<>(List.of(
                new Field.Option(WORLD_LIGHT, Message.GUI_HOLOGRAM_WORLD_LIGHT.component(player))));
        for (int light = 15; light >= 0; light--) {
            if (light % 5 == 0 || Integer.valueOf(light).equals(brightness))
                lights.add(new Field.Option(String.valueOf(light), Component.text(light)));
        }
        button(VISIBILITY, Icons.glow(Icons.item(Material.ENDER_EYE, Icons.HOLOGRAM_VISIBILITY, player, opacity,
                light(brightness), onOff(seeThrough), source(hologram, s -> first(s.opacity(), s.brightness(),
                        s.seeThrough()))), seeThrough),
                () -> style("visibility default", s -> s.withOpacity(null).withBrightness(null).withSeeThrough(null)),
                () -> style("see-through", s -> s.withSeeThrough(!seeThrough)),
                () -> editForm(List.of(Field.slider("opacity", Message.GUI_WINDOW_OPACITY, 10, 100, 1, "%",
                        opacity + "%"), new Field.Choice("brightness", Message.GUI_WINDOW_BRIGHTNESS,
                        brightness == null ? WORLD_LIGHT : String.valueOf(brightness), lights),
                        new Field.Toggle("see-through", Message.GUI_WINDOW_SEE_THROUGH, seeThrough)),
                        answers -> style("visibility", s -> {
                    if (answers.changed("opacity"))
                        s = s.withOpacity((int) Math.round(number(answers.get("opacity").replace("%", ""), 10, 100)));
                    if (answers.changed("brightness"))
                        s = s.withBrightness(answers.get("brightness").equals(WORLD_LIGHT) ? null
                                : Integer.valueOf(answers.get("brightness")));
                    return answers.changed("see-through") ? s.withSeeThrough(!seeThrough) : s;
                })));
    }

    private void style(String what, UnaryOperator<HologramStyle> change) {
        edit(what, h -> withStyle(h, change.apply(style(h))));
    }

    // ---- Helpers ----

    /** Places a button: Q (or ctrl + Q) runs {@code reset}, right click {@code settings}, other clicks {@code left}. */
    protected final void button(int slot, ItemStack item, Runnable reset, Runnable left, Runnable settings) {
        set(slot, item, type -> {
            if (type == ClickType.DROP || type == ClickType.CONTROL_DROP)
                reset.run();
            else if (type.isRightClick())
                settings.run();
            else
                left.run();
        });
    }

    /** Opens a window with several values if the player may change them. */
    protected final void editForm(List<Field> fields, Consumer<Prompts.Answers> answer) {
        if (allowed("hologram", mine))
            form(fields, answer);
    }

    /** The first value that's set, for {@link #source} of buttons with several. */
    protected static @Nullable Object first(@Nullable Object... values) {
        return Arrays.stream(values).filter(Objects::nonNull).findFirst().orElse(null);
    }

    protected static List<Field.Option> words(List<String> words) {
        return words.stream().map(word -> new Field.Option(word, Component.text(word))).toList();
    }

    protected static double number(String typed, double min, double max) {
        try {
            double value = Double.parseDouble(typed.trim().replace(',', '.'));
            if (value >= min && value <= max)
                return value;
        } catch (NumberFormatException ignored) {
            // said below
        }
        throw new Refused(Message.GUI_INVALID_RANGE, typed, MineMenus.number(min), MineMenus.number(max));
    }

    /** A time of at least half a second in ticks. */
    protected static int ticks(String typed) {
        OptionalLong ticks = Ticks.parse(typed.trim());
        if (ticks.isPresent() && ticks.getAsLong() >= 10 && ticks.getAsLong() <= 72000 * 24)
            return (int) ticks.getAsLong();
        throw new Refused(Message.GUI_INVALID_HOLOGRAM_VALUE, typed);
    }

    protected static Field timeField(String key, Message label, int ticks) {
        return Field.slider(key, label, 0.5, 30, 0.5, "s", time(ticks));
    }

    protected static Field colorField(String key, Message label, @Nullable String current) {
        return new Field.Color(key, label, current == null ? "" : current,
                List.of(new Input.Quick(Message.GUI_WINDOW_NONE, "")));
    }

    /** The color typed or picked in a {@link #colorField}; null for none. */
    protected static @Nullable String color(Prompts.Answers answers, String key) {
        String typed = answers.get(key).trim().toLowerCase(Locale.ROOT);
        if (typed.isEmpty() || typed.equals("none"))
            return null;
        if (!HologramStyle.isColor(typed))
            throw new Refused(Message.GUI_INVALID_HOLOGRAM_VALUE, typed);
        return typed;
    }

    protected final Component light(@Nullable Integer brightness) {
        return brightness == null ? Message.GUI_HOLOGRAM_WORLD_LIGHT.component(player) : Component.text(brightness);
    }

    protected final Component onOff(boolean on) {
        return (on ? Message.GUI_ON : Message.GUI_OFF).component(player);
    }

    /** A color name or hex, shown in its color; "none" for null. */
    protected final Component color(@Nullable String value) {
        if (value == null)
            return Message.GUI_SETTING_NONE.component(player);
        Color color = GlowingBlocks.color(value);
        return color == null ? Component.text(value) : Component.text(value, TextColor.color(color.asRGB()));
    }

    private Component background(String value) {
        if (value.equalsIgnoreCase("default"))
            return Message.GUI_HOLOGRAM_BACKGROUND_DEFAULT.component(player);
        if (value.equalsIgnoreCase("none"))
            return Message.GUI_SETTING_NONE.component(player);
        return Component.text(value, TextColor.color(Integer.parseInt(value.substring(value.length() - 6), 16)));
    }

    /** The entry after {@code current} (the first if it's not in the list or the last). */
    protected static <T> T next(List<T> values, T current) {
        int at = values.indexOf(current);
        return values.get((at + 1) % values.size());
    }

    /** Asks for a number from min to max, with a slider in steps of {@code step}. */
    protected final void askNumber(Message prompt, double min, double max, double step, double current,
            Consumer<Double> then) {
        if (!allowed("hologram", mine))
            return;
        ask(prompt, Input.slider(min, max, step, MineMenus.number(current)), answer -> {
            try {
                double value = Double.parseDouble(answer.trim().replace(',', '.'));
                if (value >= min && value <= max && Double.isFinite(value)) {
                    then.accept(value);
                    return;
                }
            } catch (NumberFormatException ignored) {
                // said below
            }
            Message.GUI_INVALID_HOLOGRAM_VALUE.send(player, answer);
        }, MineMenus.number(min), MineMenus.number(max));
    }

    /** Asks for a time ({@code 3s}, {@code 1.5s}) of at least half a second; {@code off} gives null if it can be. */
    protected final void askTime(@Nullable Integer ticks, boolean canBeOff, Consumer<@Nullable Integer> then) {
        if (!allowed("hologram", mine))
            return;
        Input input = Input.slider(0.5, 30, 0.5, "s", ticks == null ? null : time(ticks));
        ask(Message.GUI_PROMPT_HOLOGRAM_TIME, canBeOff ? input.or(Message.GUI_WINDOW_OFF, "off") : input, answer -> {
            String typed = answer.trim();
            if (typed.equalsIgnoreCase("off") || typed.equalsIgnoreCase("none")) {
                then.accept(null);
                return;
            }
            OptionalLong parsed = Ticks.parse(typed);
            if (parsed.isPresent() && parsed.getAsLong() >= 10 && parsed.getAsLong() <= 72000 * 24)
                then.accept((int) parsed.getAsLong());
            else
                Message.GUI_INVALID_HOLOGRAM_VALUE.send(player, answer);
        });
    }

    /** Ticks as {@code 3s} or {@code 2.5s}. */
    protected static String time(int ticks) {
        return MineMenus.number(ticks / 20.0) + "s";
    }
}
