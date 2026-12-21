package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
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
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * A menu that changes one hologram of a mine (needs {@code catamines.hologram}), with the buttons for how its text
 * looks: a hologram's own style, or a line's (whose unset values come from the hologram). Left click goes to the next
 * common value, shift + left click types one, right click unsets it.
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

    private static final List<Double> SIZES = List.of(0.5, 1.0, 1.5, 2.0, 3.0, 4.0, 6.0, 8.0);
    private static final List<String> OUTLINES = List.of("none", "black", "dark_gray", "white", "gold", "dark_red",
            "dark_blue", "dark_green", "dark_purple");
    private static final List<String> BACKGROUNDS = List.of("default", "none", "#000000", "#ff000000",
            "#80ffffff");
    private static final List<Integer> OPACITIES = List.of(100, 75, 50, 25);
    private static final List<Integer> BRIGHTNESS = List.of(15, 10, 5);

    /** The 8 look buttons, from {@code slot} on. */
    protected final void styleButtons(int slot, Hologram hologram) {
        HologramStyle own = style(hologram);
        HologramStyle effective = own.over(base(hologram));

        double size = effective.sizeOrDefault();
        set(slot, Icons.item(Material.SLIME_BALL, Icons.HOLOGRAM_SIZE, player, MineMenus.number(size),
                source(hologram, HologramStyle::size)), type -> {
                    switch (type) {
                        case SHIFT_LEFT -> askNumber(Message.GUI_PROMPT_HOLOGRAM_SIZE, HologramStyle.MIN_SIZE,
                                HologramStyle.MAX_SIZE, value -> style("size", s -> s.withSize(value)));
                        case RIGHT, SHIFT_RIGHT -> style("size default", s -> s.withSize(null));
                        default -> style("size", s -> s.withSize(next(SIZES, size)));
                    }
                });

        String outline = effective.outlineColor();
        int width = effective.outlineWidthOrDefault();
        set(slot + 1, Icons.glow(Icons.item(Material.INK_SAC, Icons.HOLOGRAM_OUTLINE, player, color(outline),
                width, source(hologram, HologramStyle::outline)), outline != null), type -> {
                    switch (type) {
                        case SHIFT_LEFT -> {
                            if (allowed("hologram", mine))
                                ask(Message.GUI_PROMPT_HOLOGRAM_COLOR, answer -> {
                                    String typed = answer.trim().toLowerCase(Locale.ROOT);
                                    if (typed.equals("none") || HologramStyle.isColor(typed))
                                        style("outline", s -> s.withOutline(typed, s.outlineWidth()));
                                    else
                                        Message.GUI_INVALID_HOLOGRAM_VALUE.send(player, answer);
                                });
                    }
                    case SHIFT_RIGHT -> style("outline width", s -> s.withOutline(s.outline(), width % 3 + 1));
                    case RIGHT -> style("outline default", s -> s.withOutline(null, null));
                    default -> style("outline", s -> s.withOutline(next(OUTLINES, outline == null ? "none"
                            : outline.toLowerCase(Locale.ROOT)), s.outlineWidth()));
                    }
                });

        boolean shadow = effective.shadowOrDefault();
        set(slot + 2, Icons.glow(Icons.item(Material.GRAY_DYE, Icons.HOLOGRAM_SHADOW, player, onOff(shadow),
                source(hologram, HologramStyle::shadow)), shadow), type -> style(type.isRightClick() ? "shadow default" : "shadow",
                        s -> s.withShadow(type.isRightClick() ? null : !shadow)));

        String background = effective.backgroundOrDefault();
        set(slot + 3, Icons.item(Material.BLACK_STAINED_GLASS_PANE, Icons.HOLOGRAM_BACKGROUND, player,
                background(background), source(hologram, HologramStyle::background)), type -> {
                    switch (type) {
                        case SHIFT_LEFT -> {
                            if (allowed("hologram", mine))
                                ask(Message.GUI_PROMPT_HOLOGRAM_BACKGROUND, answer -> {
                                    String typed = answer.trim().toLowerCase(Locale.ROOT);
                                    if (HologramStyle.isBackground(typed))
                                        style("background", s -> s.withBackground(typed));
                                    else
                                        Message.GUI_INVALID_HOLOGRAM_VALUE.send(player, answer);
                                });
                    }
                    case RIGHT, SHIFT_RIGHT -> style("background default", s -> s.withBackground(null));
                    default -> style("background", s -> s.withBackground(next(BACKGROUNDS,
                            background.toLowerCase(Locale.ROOT))));
                    }
                });

        int opacity = effective.opacityOrDefault();
        set(slot + 4, Icons.item(Material.GLASS, Icons.HOLOGRAM_OPACITY, player, opacity, source(hologram, HologramStyle::opacity)),
                type -> {
                    switch (type) {
                        case SHIFT_LEFT -> askNumber(Message.GUI_PROMPT_HOLOGRAM_OPACITY, 10, 100,
                                value -> style("opacity", s -> s.withOpacity((int) Math.round(value))));
                        case RIGHT, SHIFT_RIGHT -> style("opacity default", s -> s.withOpacity(null));
                        default -> style("opacity", s -> s.withOpacity(next(OPACITIES, opacity)));
                    }
                });

        Integer brightness = effective.brightness();
        set(slot + 5, Icons.glow(Icons.item(Material.GLOWSTONE_DUST, Icons.HOLOGRAM_BRIGHTNESS, player,
                brightness == null ? Message.GUI_HOLOGRAM_WORLD_LIGHT.component(player)
                        : Component.text(brightness), source(hologram, HologramStyle::brightness)), brightness != null),
                type -> {
                    if (type.isRightClick()) {
                        style("brightness default", s -> s.withBrightness(null));
                    } else {
                        // world light → 15 → 10 → 5 → world light
                        int at = brightness == null ? -1 : BRIGHTNESS.indexOf(brightness);
                        Integer next = at + 1 < BRIGHTNESS.size() ? BRIGHTNESS.get(at + 1) : null;
                        style("brightness", s -> next == null ? s.withBrightness(null) : s.withBrightness(next));
                    }
                });

        boolean seeThrough = effective.seeThroughOrDefault();
        set(slot + 6, Icons.glow(Icons.item(Material.ENDER_EYE, Icons.HOLOGRAM_SEE_THROUGH, player,
                onOff(seeThrough), source(hologram, HologramStyle::seeThrough)), seeThrough), type -> style(type.isRightClick()
                        ? "see-through default" : "see-through", s -> s.withSeeThrough(type.isRightClick() ? null
                        : !seeThrough)));

        String align = effective.alignOrDefault();
        set(slot + 7, Icons.item(Material.OAK_SIGN, Icons.HOLOGRAM_ALIGN, player, align, source(hologram, HologramStyle::align)),
                type -> style(type.isRightClick() ? "align default" : "align", s -> s.withAlign(type.isRightClick()
                        ? null : next(HologramStyle.ALIGNS, align))));
    }

    private void style(String what, UnaryOperator<HologramStyle> change) {
        edit(what, h -> withStyle(h, change.apply(style(h))));
    }

    // ---- Helpers ----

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

    /** Asks for a number from min to max. */
    protected final void askNumber(Message prompt, double min, double max, Consumer<Double> then) {
        if (!allowed("hologram", mine))
            return;
        ask(prompt, answer -> {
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

    /** Asks for a time ({@code 3s}, {@code 1.5s}) of at least half a second; {@code off} gives null. */
    protected final void askTime(Consumer<@Nullable Integer> then) {
        if (!allowed("hologram", mine))
            return;
        ask(Message.GUI_PROMPT_HOLOGRAM_TIME, answer -> {
            String typed = answer.trim();
            if (typed.equalsIgnoreCase("off") || typed.equalsIgnoreCase("none")) {
                then.accept(null);
                return;
            }
            OptionalLong ticks = Ticks.parse(typed);
            if (ticks.isPresent() && ticks.getAsLong() >= 10 && ticks.getAsLong() <= 72000 * 24)
                then.accept((int) ticks.getAsLong());
            else
                Message.GUI_INVALID_HOLOGRAM_VALUE.send(player, answer);
        });
    }

    /** Ticks as {@code 3s} or {@code 2.5s}. */
    protected static String time(int ticks) {
        return MineMenus.number(ticks / 20.0) + "s";
    }

    protected static boolean shift(ClickType type) {
        return type == ClickType.SHIFT_LEFT || type == ClickType.SHIFT_RIGHT;
    }
}
