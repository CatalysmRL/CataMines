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
 * A mine's holograms: left click opens a hologram (its look, lines, facing, animations), right click goes there, Q
 * removes it, the button adds one where the player stands ({@code /cm hologram add}). Needs {@code catamines.hologram}.
 */
public final class HologramsMenu extends PagedMenu<Integer> {

    private final String mine;

    HologramsMenu(CataMines plugin, Player player, Menu parent, String mine) {
        super(plugin, player, parent);
        this.mine = mine;
    }

    /**
     * Opens a mine's holograms ({@code /cm hologram edit}), or one of them ({@code index} 0 and up), with the mine's
     * menus behind it like {@code /cm gui}.
     */
    public static void open(CataMines plugin, Player player, String mine, int index) {
        Menu list = new MineListMenu(plugin, player);
        Menu settings = new MineSettingsMenu(plugin, player, new MineMenu(plugin, player, list, mine), mine);
        HologramsMenu holograms = new HologramsMenu(plugin, player, settings, mine);
        if (index < 0)
            holograms.open();
        else
            new HologramMenu(plugin, player, holograms, mine, index).open();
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
        List<me.catalysmrl.catamines.model.HologramLine> shown = plugin.getResetter().defaults().effective(hologram)
                .lines();
        Object lines = shown.isEmpty() ? Message.GUI_HOLOGRAM_DEFAULT_LINES.component(player)
                : RuleListMenu.summary(shown.stream().map(HologramsMenu::summary).toList());
        Object preset = hologram.preset() == null ? Message.GUI_SETTING_NONE.component(player) : hologram.preset();
        return Icons.item(Material.ARMOR_STAND, Icons.HOLOGRAM, player, index + 1, where, lines, preset);
    }

    /** A line as text: the text, or the item or block. */
    private static String summary(me.catalysmrl.catamines.model.HologramLine line) {
        return switch (line) {
            case me.catalysmrl.catamines.model.HologramLine.Text text -> text.frames().getFirst();
            case me.catalysmrl.catamines.model.HologramLine.Item item -> "[" + item.id() + "]";
        };
    }

    @Override
    protected @Nullable Click click(Integer index) {
        return type -> {
            List<Hologram> holograms = holograms();
            if (holograms == null || index >= holograms.size())
                return;
            Hologram hologram = holograms.get(index);
            switch (type) {
                case LEFT -> new HologramMenu(plugin, player, this, mine, index).open();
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
