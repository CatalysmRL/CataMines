package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Hologram;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * A mine's holograms: left click edits a hologram's lines (none = the language file's), right click goes there, Q
 * removes it, the button adds one where the player stands ({@code /cm hologram add}). Needs {@code catamines.hologram}.
 */
final class HologramsMenu extends PagedMenu<Integer> {

    private final String mine;

    HologramsMenu(CataMines plugin, Player player, Menu parent, String mine) {
        super(plugin, player, parent);
        this.mine = mine;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_HOLOGRAMS.component(player, mine);
    }

    private @Nullable List<Hologram> holograms() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition).map(MineDefinition::holograms).orElse(null);
    }

    @Override
    protected List<Integer> entries() {
        List<Hologram> holograms = holograms();
        return holograms == null ? List.of() : IntStream.range(0, holograms.size()).boxed().toList();
    }

    @Override
    protected void draw() {
        if (holograms() == null) {
            Bukkit.getScheduler().runTask(plugin, () -> parent.open());
            return;
        }
        super.draw();
        set(bar() + ADD, Icons.item(Material.EMERALD, Icons.HOLOGRAM_ADD, player), type -> {
            if (command("hologram", mine, "hologram add " + mine))
                refresh();
        });
    }

    @Override
    protected ItemStack icon(Integer index) {
        Hologram hologram = holograms().get(index);
        String where = hologram.world() + " " + MineMenus.number(hologram.x()) + " " + MineMenus.number(hologram.y())
                + " " + MineMenus.number(hologram.z());
        Object lines = hologram.lines().isEmpty() ? Message.GUI_HOLOGRAM_DEFAULT_LINES.component(player)
                : RuleListMenu.summary(hologram.lines());
        return Icons.item(Material.ARMOR_STAND, Icons.HOLOGRAM, player, index + 1, where, lines);
    }

    @Override
    protected @Nullable Click click(Integer index) {
        return type -> {
            List<Hologram> holograms = holograms();
            if (holograms == null || index >= holograms.size())
                return;
            Hologram hologram = holograms.get(index);
            switch (type) {
                case LEFT -> {
                    LinesMenu.Kind kind = new LinesMenu.Kind(
                            Message.GUI_TITLE_HOLOGRAM_LINES.component(player, index + 1), Icons.HOLOGRAM_LINE_ADD,
                            Message.GUI_PROMPT_HOLOGRAM_LINE, 0, null, "hologram");
                    new LinesMenu(plugin, player, this, mine, kind, "hologram " + (index + 1) + " lines",
                            d -> index < d.holograms().size() ? d.holograms().get(index).lines() : null,
                            (d, lines) -> {
                                if (index >= d.holograms().size())
                                    return d;
                                List<Hologram> changed = new ArrayList<>(d.holograms());
                                changed.set(index, changed.get(index).withLines(lines));
                                return d.withHolograms(changed);
                            }).open();
                }
                case RIGHT -> {
                    World world = Bukkit.getWorld(hologram.world());
                    if (world != null && allowed("hologram", mine)) {
                        player.closeInventory();
                        player.teleport(new Location(world, hologram.x(), hologram.y() - 1.6, hologram.z(),
                                player.getLocation().getYaw(), player.getLocation().getPitch()));
                    }
                }
                case DROP, CONTROL_DROP -> editMine(mine, "hologram", "hologram " + (index + 1) + " remove", d -> {
                    if (index >= d.holograms().size())
                        return d;
                    List<Hologram> changed = new ArrayList<>(d.holograms());
                    changed.remove((int) index);
                    return d.withHolograms(changed);
                });
                default -> {
                }
            }
        };
    }
}
