package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Hologram;
import me.catalysmrl.catamines.model.HologramStyle;
import me.catalysmrl.catamines.model.HologramTemplate;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * One hologram: its preset, how its text looks (lines can change it for themselves), its lines, how it faces
 * players, moves and how far it's seen, and where it is. Values it doesn't set come from its preset, then from
 * {@code defaults} in holograms.yml; each button says which.
 */
final class HologramMenu extends HologramEditMenu {

    private static final List<Double> RANGES = List.of(32.0, 64.0, 128.0, 256.0);
    /** What floating and spinning start with when they're switched on. */
    private static final double FLOAT = 0.15;
    private static final int SPIN = 80;

    HologramMenu(CataMines plugin, Player player, Menu parent, String mine, int index) {
        super(plugin, player, parent, mine, index);
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_HOLOGRAM.component(player, index + 1, mine);
    }

    @Override
    protected HologramStyle style(Hologram hologram) {
        return hologram.own().style();
    }

    @Override
    protected HologramStyle base(Hologram hologram) {
        return defaults().inherited(hologram).style();
    }

    @Override
    protected Hologram withStyle(Hologram hologram, HologramStyle style) {
        return hologram.edit(t -> t.withStyle(style));
    }

    @Override
    protected Component source(Hologram hologram, Function<HologramStyle, Object> key) {
        return source(hologram, key.apply(hologram.own().style()),
                key.apply(defaults().preset(hologram).style()));
    }

    /** Set here, from its preset, or the default of holograms.yml. */
    private Component source(Hologram hologram, @Nullable Object own, @Nullable Object preset) {
        if (own != null)
            return Message.GUI_HOLOGRAM_SOURCE_OWN.component(player);
        if (preset != null)
            return Message.GUI_HOLOGRAM_SOURCE_PRESET.component(player, hologram.preset());
        return Message.GUI_HOLOGRAM_SOURCE_DEFAULT.component(player);
    }

    /** A value of the hologram's own look and of its preset's, for {@link #source}. */
    private Component sourceOf(Hologram hologram, Function<HologramTemplate, Object> key) {
        return source(hologram, key.apply(hologram.own()), key.apply(defaults().preset(hologram)));
    }

    private void look(String what, UnaryOperator<HologramTemplate> change) {
        edit(what, h -> h.edit(change));
    }

    @Override
    protected void draw() {
        Hologram hologram = hologramOrBack();
        if (hologram == null)
            return;
        HologramTemplate effective = defaults().effective(hologram);

        // Top row: the preset and which variants it's shown for
        drawPreset(hologram);
        drawWhen(hologram);

        // Second row: the look of its text
        styleButtons(hologram);

        // Fourth row: lines, facing, movement, range and spacing, place
        set(29, Icons.item(Material.WRITABLE_BOOK, Icons.HOLOGRAM_LINES, player, effective.lines().isEmpty()
                        ? Message.GUI_HOLOGRAM_DEFAULT_LINES.component(player)
                        : Component.text(effective.lines().size()),
                sourceOf(hologram, t -> t.lines().isEmpty() ? null : t.lines())),
                type -> new HologramLinesMenu(plugin, player, this, mine, index).open());

        facing(hologram, effective);
        animation(hologram, effective);
        layout(hologram, effective);

        String where = hologram.world() + " " + MineMenus.number(hologram.x()) + " "
                + MineMenus.number(hologram.y()) + " " + MineMenus.number(hologram.z());
        set(33, Icons.item(Material.ENDER_PEARL, Icons.HOLOGRAM_PLACE, player, where), type -> {
            if (type.isRightClick()) {
                // Where it is (standing below it)
                World world = Bukkit.getWorld(hologram.world());
                if (world != null && allowed("hologram", mine)) {
                    player.closeInventory();
                    player.teleport(new Location(world, hologram.x(), hologram.y() - 1.6, hologram.z(),
                            player.getLocation().getYaw(), player.getLocation().getPitch()));
                }
            } else {
                Location eye = player.getEyeLocation();
                edit("move", h -> h.movedTo(eye.getWorld().getName(), round(eye.getX()), round(eye.getY()),
                        round(eye.getZ())));
            }
        });

        set(bar() + ADD, Icons.item(Icons.REMOVE, Icons.HOLOGRAM_REMOVE, player), type -> {
            if (editMine(mine, "hologram", "hologram " + (index + 1) + " remove", d -> {
                if (index >= d.holograms().size())
                    return d;
                List<Hologram> holograms = new ArrayList<>(d.holograms());
                holograms.remove(index);
                return d.withHolograms(holograms);
            }))
                parent.open();
        });
        set(bar() + HELP, Icons.item(Material.KNOWLEDGE_BOOK, Icons.HOLOGRAM_HELP, player), null);
    }

    private void facing(Hologram hologram, HologramTemplate effective) {
        Component facing = switch (effective.facingOrDefault()) {
            case PLAYER -> Message.GUI_HOLOGRAM_FACING_PLAYER.component(player);
            case VERTICAL -> Message.GUI_HOLOGRAM_FACING_VERTICAL.component(player);
            case HORIZONTAL -> Message.GUI_HOLOGRAM_FACING_HORIZONTAL.component(player);
            case FIXED -> Message.GUI_HOLOGRAM_FACING_FIXED.component(player,
                    MineMenus.number(effective.yawOrDefault()));
        };
        // Fixed holograms face the player who sets it
        float yaw = Math.round(player.getLocation().getYaw() + 180) % 360;
        button(30, Icons.item(Material.COMPASS, Icons.HOLOGRAM_FACING, player, facing,
                sourceOf(hologram, HologramTemplate::facing)),
                () -> look("facing default", t -> t.withFacing(null, null, null)), () -> {
            HologramTemplate.Facing next = next(List.of(HologramTemplate.Facing.values()), effective.facingOrDefault());
            look("facing " + next.key(), t -> t.withFacing(next, next == HologramTemplate.Facing.FIXED
                    ? Float.valueOf(yaw) : null, t.pitch()));
        }, () -> look("facing fixed", t -> t.withFacing(HologramTemplate.Facing.FIXED, yaw, null)));
    }

    /** Floating up and down, and spinning. Left click goes through none, floating, spinning and both. */
    private void animation(Hologram hologram, HologramTemplate effective) {
        double height = effective.floatOrDefault();
        boolean floats = height != 0;
        Integer spin = effective.spin();
        boolean spins = spin != null;
        button(31, Icons.glow(Icons.item(Material.FEATHER, Icons.HOLOGRAM_ANIMATION, player, floats
                        ? Component.text(MineMenus.number(height)) : Message.GUI_OFF.component(player),
                time(effective.floatTicksOrDefault()), spins ? Component.text(time(spin))
                        : Message.GUI_OFF.component(player), sourceOf(hologram, t -> first(t.floatHeight(),
                        t.floatTicks(), t.spinTicks()))), floats || spins),
                () -> look("movement default", t -> t.withFloat(null, null).withSpin(null)),
                () -> look("movement", t -> {
                    HologramTemplate changed = t.withFloat(floats ? 0 : FLOAT, t.floatTicks());
                    return floats ? changed.withSpin(spins ? 0 : SPIN) : changed;
                }), () -> editForm(List.of(new Field.Toggle("float", Message.GUI_WINDOW_FLOAT, floats),
                        Field.slider("height", Message.GUI_WINDOW_FLOAT_HEIGHT, 0.05, 2, 0.05, "",
                                MineMenus.number(floats ? height : FLOAT)),
                        timeField("float-time", Message.GUI_WINDOW_FLOAT_TIME, effective.floatTicksOrDefault()),
                        new Field.Toggle("spin", Message.GUI_WINDOW_SPIN, spins),
                        timeField("spin-time", Message.GUI_WINDOW_SPIN_TIME, spins ? spin : SPIN)),
                        answers -> look("movement", t -> {
                    if (answers.changed("float") || answers.changed("height"))
                        t = t.withFloat(enabled(answers, "float", "height") ? number(answers.get("height"), 0, 5) : 0,
                                t.floatTicks());
                    if (answers.changed("float-time"))
                        t = t.withFloat(t.floatHeight(), ticks(answers.get("float-time")));
                    if (answers.changed("spin") || answers.changed("spin-time"))
                        t = t.withSpin(enabled(answers, "spin", "spin-time") ? ticks(answers.get("spin-time")) : 0);
                    return t;
                })));
    }

    /** Whether it's switched on. Changing only its value also means to use it. */
    private static boolean enabled(Prompts.Answers answers, String toggle, String value) {
        return answers.get(toggle).equals("true") || !answers.changed(toggle) && answers.changed(value);
    }

    /** How far it's seen and the room between its lines. */
    private void layout(Hologram hologram, HologramTemplate effective) {
        double range = effective.viewRange() == null ? 64 : effective.viewRange();
        double spacing = effective.spacingOrDefault();
        button(32, Icons.item(Material.SPYGLASS, Icons.HOLOGRAM_LAYOUT, player, effective.viewRange() == null
                        ? Message.GUI_HOLOGRAM_VIEW_DEFAULT.component(player) : Component.text(MineMenus.number(range)),
                MineMenus.number(spacing), sourceOf(hologram, t -> first(t.viewRange(), t.spacing()))),
                () -> look("view-range default", t -> t.withViewRange(null).withSpacing(null)),
                () -> look("view-range", t -> t.withViewRange(next(RANGES, range))),
                () -> editForm(List.of(Field.slider("range", Message.GUI_WINDOW_VIEW_RANGE, 1, 512, 1, "",
                        MineMenus.number(range)), Field.slider("spacing", Message.GUI_WINDOW_SPACING, -1, 2, 0.05, "",
                        MineMenus.number(spacing))), answers -> look("view-range", t -> {
                    if (answers.changed("range"))
                        t = t.withViewRange(number(answers.get("range"), 1, 512));
                    return answers.changed("spacing") ? t.withSpacing(number(answers.get("spacing"), -1, 2)) : t;
                })));
    }

    private void drawPreset(Hologram hologram) {
        List<String> presets = new ArrayList<>(defaults().hologramPresets().keySet());
        String preset = hologram.preset();
        Component name = preset == null ? Message.GUI_SETTING_NONE.component(player)
                : presets.contains(preset) ? Component.text(preset)
                : Message.GUI_HOLOGRAM_PRESET_UNKNOWN.component(player, preset);
        Component all = presets.isEmpty() ? Message.GUI_SETTING_NONE.component(player)
                : Component.text(String.join(", ", presets));
        button(3, Icons.glow(Icons.item(Material.ITEM_FRAME, Icons.HOLOGRAM_PRESET, player, name, all),
                preset != null), () -> edit("preset none", h -> h.withPreset(null)), () -> {
            if (presets.isEmpty())
                return;
            // none → the presets in order → none
            int at = preset == null ? -1 : presets.indexOf(preset);
            String next = at + 1 < presets.size() ? presets.get(at + 1) : null;
            edit("preset " + (next == null ? "none" : next), h -> h.withPreset(next));
        }, () -> {
            List<Field.Option> options = new ArrayList<>(words(presets));
            options.addFirst(new Field.Option("", Message.GUI_SETTING_NONE.component(player)));
            if (preset != null && !presets.contains(preset))
                options.add(new Field.Option(preset, name));
            editForm(List.of(new Field.Choice("preset", Message.GUI_WINDOW_PRESET, preset == null ? "" : preset,
                    options)), answers -> {
                String picked = answers.get("preset");
                if (answers.changed("preset"))
                    edit("preset " + (picked.isEmpty() ? "none" : picked),
                            h -> h.withPreset(picked.isEmpty() ? null : picked));
            });
        });
    }

    private void drawWhen(Hologram hologram) {
        Hologram.When when = hologram.when();
        Component state = Component.empty();
        Mine found = plugin.getMineRegistry().get(mine).orElse(null);
        if (!when.always() && found != null)
            state = (when.shown(found.currentPlan().variants(), plugin.getResetter().nextPlan(found).variants())
                    ? Message.GUI_HOLOGRAM_WHEN_SHOWN : Message.GUI_HOLOGRAM_WHEN_HIDDEN).component(player);
        Runnable open = () -> new HologramWhenMenu(plugin, player, this, mine, index).open();
        button(5, Icons.glow(Icons.item(Material.LEVER, Icons.HOLOGRAM_WHEN, player, (when.always()
                ? Message.GUI_HOLOGRAM_WHEN_ALWAYS : Message.GUI_HOLOGRAM_WHEN_VARIANTS).component(player), state),
                !when.always()), () -> {
            if (!when.always())
                edit("always shown", h -> h.withWhen(Hologram.When.ALWAYS));
        }, open, open);
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
