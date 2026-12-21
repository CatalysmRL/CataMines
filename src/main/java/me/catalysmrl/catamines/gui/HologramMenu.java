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
 * players, floating and spinning, how far it's seen, and where it is. Values it doesn't set come from its preset,
 * then from {@code defaults} in holograms.yml; each button says which.
 */
final class HologramMenu extends HologramEditMenu {

    private static final List<Double> FLOATS = List.of(0.0, 0.15, 0.3, 0.5, 1.0);
    private static final List<Integer> SPINS = List.of(0, 80, 160, 320);
    private static final List<Double> RANGES = List.of(32.0, 64.0, 128.0, 256.0);
    private static final List<Double> SPACINGS = List.of(0.0, 0.05, 0.1, 0.25);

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
        styleButtons(10, hologram);

        // Fourth row: lines, facing, animations, range, spacing, place
        set(28, Icons.item(Material.WRITABLE_BOOK, Icons.HOLOGRAM_LINES, player, effective.lines().isEmpty()
                        ? Message.GUI_HOLOGRAM_DEFAULT_LINES.component(player)
                        : Component.text(effective.lines().size()), sourceOf(hologram, t -> t.lines().isEmpty() ? null : t.lines())),
                type -> new HologramLinesMenu(plugin, player, this, mine, index).open());

        Component facing = switch (effective.facingOrDefault()) {
            case PLAYER -> Message.GUI_HOLOGRAM_FACING_PLAYER.component(player);
            case VERTICAL -> Message.GUI_HOLOGRAM_FACING_VERTICAL.component(player);
            case HORIZONTAL -> Message.GUI_HOLOGRAM_FACING_HORIZONTAL.component(player);
            case FIXED -> Message.GUI_HOLOGRAM_FACING_FIXED.component(player,
                    MineMenus.number(effective.yawOrDefault()));
        };
        set(29, Icons.item(Material.COMPASS, Icons.HOLOGRAM_FACING, player, facing,
                sourceOf(hologram, HologramTemplate::facing)), type -> {
                    // Fixed holograms face the player who sets it
                    float yaw = Math.round(player.getLocation().getYaw() + 180) % 360;
                    if (type.isShiftClick()) {
                        look("facing default", t -> t.withFacing(null, null, null));
                    } else if (type.isRightClick()) {
                        look("facing fixed", t -> t.withFacing(HologramTemplate.Facing.FIXED, yaw, null));
                    } else {
                        HologramTemplate.Facing next = next(List.of(HologramTemplate.Facing.values()),
                                effective.facingOrDefault());
                        look("facing " + next.key(), t -> t.withFacing(next,
                                next == HologramTemplate.Facing.FIXED ? Float.valueOf(yaw) : null, t.pitch()));
                    }
                });

        double floatHeight = effective.floatOrDefault();
        set(30, Icons.glow(Icons.item(Material.FEATHER, Icons.HOLOGRAM_FLOAT, player, floatHeight == 0
                        ? Message.GUI_OFF.component(player) : Component.text(MineMenus.number(floatHeight)),
                time(effective.floatTicksOrDefault()), sourceOf(hologram, HologramTemplate::floatHeight)),
                floatHeight != 0), type -> {
                    switch (type) {
                        case SHIFT_LEFT, SHIFT_RIGHT -> askTime(ticks -> look("float-time",
                                t -> t.withFloat(t.floatHeight(), ticks)));
                        case RIGHT -> look("float default", t -> t.withFloat(null, null));
                        default -> look("float", t -> t.withFloat(next(FLOATS, floatHeight), t.floatTicks()));
                    }
                });

        Integer spin = effective.spin();
        set(31, Icons.glow(Icons.item(Material.CLOCK, Icons.HOLOGRAM_SPIN, player, spin == null
                ? Message.GUI_OFF.component(player) : Component.text(time(spin)),
                sourceOf(hologram, HologramTemplate::spinTicks)), spin != null), type -> {
                    switch (type) {
                        case SHIFT_LEFT, SHIFT_RIGHT -> askTime(ticks -> look("spin",
                                t -> t.withSpin(ticks == null ? 0 : ticks)));
                        case RIGHT -> look("spin default", t -> t.withSpin(null));
                        default -> look("spin", t -> t.withSpin(next(SPINS, spin == null ? 0 : spin)));
                    }
                });

        Double range = effective.viewRange();
        set(32, Icons.item(Material.SPYGLASS, Icons.HOLOGRAM_VIEW_RANGE, player, range == null
                ? Message.GUI_HOLOGRAM_VIEW_DEFAULT.component(player) : Component.text(MineMenus.number(range)),
                sourceOf(hologram, HologramTemplate::viewRange)), type -> {
                    switch (type) {
                        case SHIFT_LEFT, SHIFT_RIGHT -> askNumber(Message.GUI_PROMPT_HOLOGRAM_RANGE, 1, 512,
                                value -> look("view-range", t -> t.withViewRange(value)));
                        case RIGHT -> look("view-range default", t -> t.withViewRange(null));
                        default -> look("view-range", t -> t.withViewRange(next(RANGES, range == null ? 64 : range)));
                    }
                });

        double spacing = effective.spacingOrDefault();
        set(33, Icons.item(Material.LADDER, Icons.HOLOGRAM_SPACING, player, MineMenus.number(spacing),
                sourceOf(hologram, HologramTemplate::spacing)), type -> {
                    switch (type) {
                        case SHIFT_LEFT, SHIFT_RIGHT -> askNumber(Message.GUI_PROMPT_HOLOGRAM_SPACING, -1, 2,
                                value -> look("spacing", t -> t.withSpacing(value)));
                        case RIGHT -> look("spacing default", t -> t.withSpacing(null));
                        default -> look("spacing", t -> t.withSpacing(next(SPACINGS, spacing)));
                    }
                });

        String where = hologram.world() + " " + MineMenus.number(hologram.x()) + " "
                + MineMenus.number(hologram.y()) + " " + MineMenus.number(hologram.z());
        set(34, Icons.item(Material.ENDER_PEARL, Icons.HOLOGRAM_PLACE, player, where), type -> {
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

        set(bar() + ADD, Icons.item(Material.LAVA_BUCKET, Icons.HOLOGRAM_REMOVE, player), type -> {
            if (!type.isShiftClick())
                return;
            editMine(mine, "hologram", "hologram " + (index + 1) + " remove", d -> {
                if (index >= d.holograms().size())
                    return d;
                List<Hologram> holograms = new ArrayList<>(d.holograms());
                holograms.remove(index);
                return d.withHolograms(holograms);
            });
            parent.open();
        });
        set(bar() + HELP, Icons.item(Material.KNOWLEDGE_BOOK, Icons.HOLOGRAM_HELP, player), null);
    }

    private void drawPreset(Hologram hologram) {
        List<String> presets = new ArrayList<>(defaults().hologramPresets().keySet());
        String preset = hologram.preset();
        Component name = preset == null ? Message.GUI_SETTING_NONE.component(player)
                : presets.contains(preset) ? Component.text(preset)
                : Message.GUI_HOLOGRAM_PRESET_UNKNOWN.component(player, preset);
        Component all = presets.isEmpty() ? Message.GUI_SETTING_NONE.component(player)
                : Component.text(String.join(", ", presets));
        set(3, Icons.glow(Icons.item(Material.ITEM_FRAME, Icons.HOLOGRAM_PRESET, player, name, all),
                preset != null), type -> {
                    if (type.isRightClick()) {
                        edit("preset none", h -> h.withPreset(null));
                    } else if (!presets.isEmpty()) {
                        // none → the presets in order → none
                        int at = preset == null ? -1 : presets.indexOf(preset);
                        String next = at + 1 < presets.size() ? presets.get(at + 1) : null;
                        edit("preset " + (next == null ? "none" : next), h -> h.withPreset(next));
                    }
                });
    }

    private void drawWhen(Hologram hologram) {
        Hologram.When when = hologram.when();
        Component state = Component.empty();
        Mine found = plugin.getMineRegistry().get(mine).orElse(null);
        if (!when.always() && found != null)
            state = (when.shown(found.currentPlan().variants(), plugin.getResetter().nextPlan(found).variants())
                    ? Message.GUI_HOLOGRAM_WHEN_SHOWN : Message.GUI_HOLOGRAM_WHEN_HIDDEN).component(player);
        set(5, Icons.glow(Icons.item(Material.LEVER, Icons.HOLOGRAM_WHEN, player, (when.always()
                ? Message.GUI_HOLOGRAM_WHEN_ALWAYS : Message.GUI_HOLOGRAM_WHEN_VARIANTS).component(player), state),
                !when.always()), type -> {
                    if (type.isRightClick()) {
                        if (!when.always())
                            edit("always shown", h -> h.withWhen(Hologram.When.ALWAYS));
                    } else {
                        new HologramWhenMenu(plugin, player, this, mine, index).open();
                    }
                });
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
