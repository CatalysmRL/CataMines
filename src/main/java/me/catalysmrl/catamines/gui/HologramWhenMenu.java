package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Hologram;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Which variants a hologram is shown or hidden for ({@code show:} and {@code hide:}): one entry per variant of the
 * mine, clicked through doesn't matter, shown while in the mine, shown when next, hidden while in the mine and hidden
 * when next.
 */
final class HologramWhenMenu extends PagedMenu<String> {

    private static final List<Hologram.When.Mode> MODES = List.of(Hologram.When.Mode.values());

    private final String mine;
    private final int index;

    HologramWhenMenu(CataMines plugin, Player player, Menu parent, String mine, int index) {
        super(plugin, player, parent);
        this.mine = mine;
        this.index = index;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_HOLOGRAM_WHEN.component(player, index + 1);
    }

    private @Nullable MineDefinition definition() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition).orElse(null);
    }

    private @Nullable Hologram hologram() {
        MineDefinition definition = definition();
        return definition == null || index >= definition.holograms().size() ? null
                : definition.holograms().get(index);
    }

    @Override
    protected List<String> entries() {
        MineDefinition definition = definition();
        return definition == null ? List.of() : List.copyOf(definition.variants().keySet());
    }

    @Override
    protected void draw() {
        if (hologram() == null) {
            Bukkit.getScheduler().runTask(plugin, () -> parent.open());
            return;
        }
        super.draw();
        set(bar() + HELP, Icons.item(Material.KNOWLEDGE_BOOK, Icons.HOLOGRAM_WHEN_HELP, player), null);
    }

    @Override
    protected ItemStack icon(String name) {
        MineDefinition definition = definition();
        Hologram hologram = hologram();
        Variant variant = definition == null ? null : definition.variants().get(name);
        Hologram.When.Mode mode = hologram == null ? Hologram.When.Mode.ANY : hologram.when().mode(name);
        ItemStack base = variant == null ? new ItemStack(Material.STONE) : MineMenus.iconItem(variant);
        return Icons.glow(Icons.item(base, Icons.HOLOGRAM_WHEN_VARIANT, player, name, mode(player, mode)),
                mode != Hologram.When.Mode.ANY);
    }

    @Override
    protected @Nullable Click click(String name) {
        return type -> {
            Hologram hologram = hologram();
            if (hologram == null)
                return;
            Hologram.When.Mode now = hologram.when().mode(name);
            Hologram.When.Mode next = type == ClickType.DROP || type == ClickType.CONTROL_DROP
                    ? Hologram.When.Mode.ANY
                    : MODES.get((MODES.indexOf(now) + 1) % MODES.size());
            if (next == now)
                return;
            editMine(mine, "hologram", "hologram " + (index + 1) + " " + name + " " + next.name().toLowerCase(Locale.ROOT),
                    d -> {
                        if (index >= d.holograms().size() || !d.variants().containsKey(name))
                            return d;
                        List<Hologram> holograms = new ArrayList<>(d.holograms());
                        Hologram h = holograms.get(index);
                        holograms.set(index, h.withWhen(h.when().with(name, next)));
                        return d.withHolograms(holograms);
                    });
        };
    }

    /** What a variant does for the hologram, as menu text. */
    static Component mode(Player player, Hologram.When.Mode mode) {
        return (switch (mode) {
            case ANY -> Message.GUI_HOLOGRAM_WHEN_ANY;
            case SHOW_NOW -> Message.GUI_HOLOGRAM_WHEN_SHOW_NOW;
            case SHOW_NEXT -> Message.GUI_HOLOGRAM_WHEN_SHOW_NEXT;
            case HIDE_NOW -> Message.GUI_HOLOGRAM_WHEN_HIDE_NOW;
            case HIDE_NEXT -> Message.GUI_HOLOGRAM_WHEN_HIDE_NEXT;
        }).component(player);
    }
}
