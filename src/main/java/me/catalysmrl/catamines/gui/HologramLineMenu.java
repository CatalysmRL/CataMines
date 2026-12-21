package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Hologram;
import me.catalysmrl.catamines.model.HologramLine;
import me.catalysmrl.catamines.model.HologramStyle;
import me.catalysmrl.catamines.model.MineDefinition;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * One line of a hologram. A text line: how it looks (unset values are the hologram's) and the texts it takes turns
 * with. An item or block: its size, spin, glow and brightness.
 */
final class HologramLineMenu extends HologramEditMenu {

    private static final List<Double> SIZES = List.of(0.25, 0.5, 0.75, 1.0, 1.5, 2.0, 3.0);
    private static final List<Integer> SPINS = List.of(40, 80, 160);
    private static final List<Integer> FRAME_TIMES = List.of(40, 60, 100, 200);
    private static final List<String> GLOWS = List.of("white", "aqua", "gold", "light_purple", "green", "red");

    private final int line;

    HologramLineMenu(CataMines plugin, Player player, Menu parent, String mine, int index, int line) {
        super(plugin, player, parent, mine, index);
        this.line = line;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_HOLOGRAM_LINE.component(player, line + 1, index + 1);
    }

    /** The lines the hologram shows (its own, its preset's or the default). */
    private List<HologramLine> lines(Hologram hologram) {
        return defaults().effective(hologram).lines();
    }

    private @Nullable HologramLine entry(Hologram hologram) {
        List<HologramLine> lines = lines(hologram);
        return line < lines.size() ? lines.get(line) : null;
    }

    @Override
    protected HologramStyle style(Hologram hologram) {
        return entry(hologram) instanceof HologramLine.Text text ? text.style() : HologramStyle.NONE;
    }

    @Override
    protected HologramStyle base(Hologram hologram) {
        return defaults().effective(hologram).style();
    }

    @Override
    protected Hologram withStyle(Hologram hologram, HologramStyle style) {
        return withLine(hologram, l -> l instanceof HologramLine.Text text ? text.withStyle(style) : l);
    }

    @Override
    protected Component source(Hologram hologram, Function<HologramStyle, Object> key) {
        return (key.apply(style(hologram)) != null ? Message.GUI_HOLOGRAM_SOURCE_OWN
                : Message.GUI_HOLOGRAM_SOURCE_HOLOGRAM).component(player);
    }

    /** The hologram with this line changed; the lines become its own if they were its preset's or the default. */
    private Hologram withLine(Hologram hologram, UnaryOperator<HologramLine> change) {
        List<HologramLine> lines = new ArrayList<>(lines(hologram));
        if (line >= lines.size())
            return hologram;
        lines.set(line, change.apply(lines.get(line)));
        return hologram.edit(t -> t.withLines(lines));
    }

    private void editItem(String what, UnaryOperator<HologramLine.Item> change) {
        edit("line " + (line + 1) + " " + what, h -> withLine(h, l -> l instanceof HologramLine.Item item
                ? change.apply(item) : l));
    }

    @Override
    protected void draw() {
        Hologram hologram = hologramOrBack();
        if (hologram == null)
            return;
        HologramLine entry = entry(hologram);
        if (entry == null) {
            backLater();
            return;
        }
        switch (entry) {
            case HologramLine.Text text -> drawText(hologram, text);
            case HologramLine.Item item -> drawItem(item);
        }
    }

    private void drawText(Hologram hologram, HologramLine.Text text) {
        styleButtons(10, hologram);
        set(29, Icons.glow(Icons.item(Material.BOOK, Icons.HOLOGRAM_FRAMES, player, text.frames().size()),
                text.frames().size() > 1), type -> {
                    LinesMenu.Kind kind = new LinesMenu.Kind(Message.GUI_TITLE_HOLOGRAM_FRAMES.component(player,
                            line + 1), Icons.HOLOGRAM_FRAME_ADD, Message.GUI_PROMPT_HOLOGRAM_LINE, 1, null,
                            "hologram");
                    new LinesMenu(plugin, player, this, mine, kind, "hologram " + (index + 1) + " line "
                            + (line + 1) + " frames", this::frames, this::withFrames).open();
                });
        int ticks = text.frameTicksOrDefault();
        set(31, Icons.item(Material.CLOCK, Icons.HOLOGRAM_FRAME_TIME, player, time(ticks)), type -> {
            UnaryOperator<HologramLine> change;
            if (shift(type)) {
                askTime(value -> edit("line " + (line + 1) + " frame-time", h -> withLine(h,
                        l -> l instanceof HologramLine.Text t ? new HologramLine.Text(t.frames(), value, t.style())
                                : l)));
                return;
            }
            Integer next = type.isRightClick() ? null : next(FRAME_TIMES, ticks);
            change = l -> l instanceof HologramLine.Text t ? new HologramLine.Text(t.frames(), next, t.style()) : l;
            edit("line " + (line + 1) + " frame-time", h -> withLine(h, change));
        });
    }

    private @Nullable List<String> frames(MineDefinition d) {
        if (index >= d.holograms().size())
            return null;
        Hologram hologram = d.holograms().get(index);
        return entry(hologram) instanceof HologramLine.Text text ? text.frames() : null;
    }

    private MineDefinition withFrames(MineDefinition d, List<String> frames) {
        if (index >= d.holograms().size() || frames.isEmpty())
            return d;
        List<Hologram> holograms = new ArrayList<>(d.holograms());
        holograms.set(index, withLine(holograms.get(index), l -> l instanceof HologramLine.Text text
                ? text.withFrames(frames) : l));
        return d.withHolograms(holograms);
    }

    private void drawItem(HologramLine.Item item) {
        set(13, Icons.item(HologramLinesMenu.preview(plugin, mine, item), Icons.HOLOGRAM_ITEM, player, item.id(),
                item.block() ? Message.GUI_HOLOGRAM_KIND_BLOCK.component(player)
                        : Message.GUI_HOLOGRAM_KIND_ITEM.component(player)), type -> {
                    if (type.isShiftClick() && allowed("hologram", mine)) {
                        ask(Message.GUI_PROMPT_HOLOGRAM_ITEM, answer -> {
                            String typed = answer.strip();
                            if (!typed.isEmpty())
                                editItem("item", i -> new HologramLine.Item(typed, i.block(), i.size(),
                                        i.spinTicks(), i.glow(), i.brightness()));
                        });
                        ChatInput.showCurrent(player, item.id());
                    } else if (type.isRightClick()) {
                        // Switch between a floating item and a placed-looking block
                        editItem("block", i -> new HologramLine.Item(i.id(), !i.block(), i.size(), i.spinTicks(),
                                i.glow(), i.brightness()));
                    }
                });
        set(29, Icons.item(Material.SLIME_BALL, Icons.HOLOGRAM_ITEM_SIZE, player, MineMenus.number(item.size())),
                type -> {
                    if (shift(type))
                        askNumber(Message.GUI_PROMPT_HOLOGRAM_SIZE, HologramStyle.MIN_SIZE, HologramStyle.MAX_SIZE,
                                value -> editItem("size", i -> i.withSize(value)));
                    else if (type.isRightClick())
                        editItem("size", i -> i.withSize(1));
                    else
                        editItem("size", i -> i.withSize(next(SIZES, i.size())));
                });
        Integer spin = item.spinTicks();
        set(30, Icons.glow(Icons.item(Material.CLOCK, Icons.HOLOGRAM_SPIN, player, spin == null
                ? Message.GUI_OFF.component(player) : Component.text(time(spin)),
                Message.GUI_HOLOGRAM_SOURCE_OWN.component(player)), spin != null), type -> {
                    if (shift(type)) {
                        askTime(ticks -> editItem("spin", i -> i.withSpin(ticks)));
                    } else if (type.isRightClick()) {
                        editItem("spin", i -> i.withSpin(null));
                    } else {
                        int at = spin == null ? -1 : SPINS.indexOf(spin);
                        Integer next = at + 1 < SPINS.size() ? SPINS.get(at + 1) : null;
                        editItem("spin", i -> i.withSpin(next));
                    }
                });
        String glow = item.glow();
        set(32, Icons.glow(Icons.item(Material.GLOW_INK_SAC, Icons.HOLOGRAM_ITEM_GLOW, player, color(glow)),
                glow != null), type -> {
                    if (shift(type)) {
                        if (allowed("hologram", mine))
                            ask(Message.GUI_PROMPT_HOLOGRAM_COLOR, answer -> {
                                String typed = answer.trim().toLowerCase(Locale.ROOT);
                                if (typed.equals("none"))
                                    editItem("glow", i -> i.withGlow(null));
                                else if (HologramStyle.isColor(typed))
                                    editItem("glow", i -> i.withGlow(typed));
                                else
                                    Message.GUI_INVALID_HOLOGRAM_VALUE.send(player, answer);
                            });
                    } else if (type.isRightClick()) {
                        editItem("glow", i -> i.withGlow(null));
                    } else {
                        int at = glow == null ? -1 : GLOWS.indexOf(glow.toLowerCase(Locale.ROOT));
                        String next = at + 1 < GLOWS.size() ? GLOWS.get(at + 1) : null;
                        editItem("glow", i -> i.withGlow(next));
                    }
                });
        Integer brightness = item.brightness();
        set(33, Icons.glow(Icons.item(Material.GLOWSTONE_DUST, Icons.HOLOGRAM_BRIGHTNESS, player,
                brightness == null ? Message.GUI_HOLOGRAM_WORLD_LIGHT.component(player) : Component.text(brightness),
                Message.GUI_HOLOGRAM_SOURCE_OWN.component(player)), brightness != null), type -> editItem(
                        "brightness", i -> new HologramLine.Item(i.id(), i.block(), i.size(), i.spinTicks(), i.glow(),
                                type.isRightClick() || brightness != null ? null : Integer.valueOf(15))));
    }
}
