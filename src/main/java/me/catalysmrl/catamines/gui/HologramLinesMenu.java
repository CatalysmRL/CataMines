package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.items.ItemHooks;
import me.catalysmrl.catamines.items.ItemLibrary;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Hologram;
import me.catalysmrl.catamines.model.HologramLine;
import me.catalysmrl.catamines.model.HologramTemplate;
import me.catalysmrl.catamines.model.MineDefinition;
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
import java.util.function.Consumer;
import java.util.stream.IntStream;

/**
 * The lines a hologram shows, top to bottom: its own, else its preset's, else the default of holograms.yml. Changing
 * lines it doesn't have itself makes them its own first. Text lines: left click retypes them, right click changes how
 * they look or makes them take turns with other texts. Items and blocks: click for their size, spin and glow. Shift
 * click moves a line, Q removes it. The emerald adds a text line; clicking an item in the inventory adds it as a
 * floating item. Without any lines the hologram shows the language file's. Needs {@code catamines.hologram}.
 */
final class HologramLinesMenu extends PagedMenu<Integer> {

    private final String mine;
    private final int index;

    HologramLinesMenu(CataMines plugin, Player player, Menu parent, String mine, int index) {
        super(plugin, player, parent);
        this.mine = mine;
        this.index = index;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_HOLOGRAM_LINES.component(player, index + 1);
    }

    private @Nullable Hologram hologram() {
        return plugin.getMineRegistry().get(mine).map(Mine::definition).map(MineDefinition::holograms)
                .filter(list -> index < list.size()).map(list -> list.get(index)).orElse(null);
    }

    /** The lines it shows (empty: the language file's). */
    private List<HologramLine> lines(Hologram hologram) {
        return plugin.getResetter().defaults().effective(hologram).lines();
    }

    @Override
    protected List<Integer> entries() {
        Hologram hologram = hologram();
        return hologram == null ? List.of() : IntStream.range(0, lines(hologram).size()).boxed().toList();
    }

    @Override
    protected void draw() {
        Hologram hologram = hologram();
        if (hologram == null) {
            Bukkit.getScheduler().runTask(plugin, () -> parent.open());
            return;
        }
        super.draw();
        set(bar() + ADD, Icons.item(Material.EMERALD, Icons.HOLOGRAM_LINE_ADD, player), type -> {
            if (allowed("hologram", mine))
                ask(Message.GUI_PROMPT_HOLOGRAM_LINE, Input.text(null), line -> change("add line",
                        lines -> lines.add(HologramLine.Text.of(line.strip()))));
        });
        // Where the lines come from; own lines can go back to the inherited ones
        HologramTemplate inherited = plugin.getResetter().defaults().inherited(hologram);
        boolean own = !hologram.own().lines().isEmpty();
        Component from = own ? Message.GUI_HOLOGRAM_SOURCE_OWN.component(player)
                : !inherited.lines().isEmpty() && hologram.preset() != null
                && !plugin.getResetter().defaults().preset(hologram).lines().isEmpty()
                ? Message.GUI_HOLOGRAM_SOURCE_PRESET.component(player, hologram.preset())
                : !inherited.lines().isEmpty() ? Message.GUI_HOLOGRAM_SOURCE_DEFAULT.component(player)
                : Message.GUI_HOLOGRAM_DEFAULT_LINES.component(player);
        set(bar() + ROLL, Icons.glow(Icons.item(Material.BOOKSHELF, Icons.HOLOGRAM_LINES_FROM, player, from), own),
                type -> {
                    if (own && (type == ClickType.DROP || type == ClickType.CONTROL_DROP))
                        change("lines default", List::clear);
                });
        set(bar() + HELP, Icons.item(Material.KNOWLEDGE_BOOK, Icons.HOLOGRAM_LINES_HELP, player), null);
    }

    @Override
    protected ItemStack icon(Integer line) {
        HologramLine entry = lines(hologram()).get(line);
        return switch (entry) {
            case HologramLine.Text text -> Icons.glow(Icons.item(Material.PAPER, Icons.HOLOGRAM_TEXT_LINE, player,
                    line + 1, text.frames().getFirst(), text.frames().size()), !text.style().isNone());
            case HologramLine.Item item -> Icons.item(preview(plugin, mine, item), Icons.HOLOGRAM_ITEM_LINE, player, line + 1,
                    item.id(), MineMenus.number(item.size()));
        };
    }

    /** What an item or block line shows, as a menu item (a barrier if it can't be made). */
    static ItemStack preview(CataMines plugin, String mine, HologramLine.Item item) {
        if (item.isIcon())
            return plugin.getMineRegistry().get(mine).map(m -> MineMenus.hologramIcon(plugin, m, item.iconKind()))
                    .orElse(new ItemStack(Material.BOOK));
        try {
            if (item.block()) {
                Material material = Bukkit.createBlockData(item.id()).getMaterial();
                return new ItemStack(material.isItem() ? material : Material.STONE);
            }
            return CataMines.getInstance().getItemLibrary().create(item.id());
        } catch (RuntimeException e) {
            return new ItemStack(Material.BARRIER);
        }
    }

    @Override
    protected @Nullable Click click(Integer line) {
        return type -> {
            Hologram hologram = hologram();
            if (hologram == null || line >= lines(hologram).size())
                return;
            HologramLine entry = lines(hologram).get(line);
            switch (type) {
                case LEFT -> {
                    if (entry instanceof HologramLine.Text text) {
                        if (!allowed("hologram", mine))
                            return;
                        // Retypes the text (the first one, for lines that take turns)
                        ask(Message.GUI_PROMPT_HOLOGRAM_LINE,
                                Input.text(text.frames().getFirst()), answer -> change("line " + (line + 1), lines -> {
                            if (line < lines.size() && lines.get(line) instanceof HologramLine.Text t) {
                                List<String> frames = new ArrayList<>(t.frames());
                                frames.set(0, answer.strip());
                                lines.set(line, t.withFrames(frames));
                            }
                        }));
                    } else {
                        new HologramLineMenu(plugin, player, this, mine, index, line).open();
                    }
                }
                case RIGHT -> new HologramLineMenu(plugin, player, this, mine, index, line).open();
                case SHIFT_LEFT -> move(line, -1);
                case SHIFT_RIGHT -> move(line, 1);
                case DROP, CONTROL_DROP -> change("remove line " + (line + 1), lines -> {
                    if (line < lines.size())
                        lines.remove((int) line);
                });
                default -> {
                }
            }
        };
    }

    /** An item from the inventory becomes a floating item line at the bottom. */
    @Override
    protected boolean ownItemClicked(ItemStack item, ClickType type) {
        if (!allowed("hologram", mine))
            return false;
        String id = ItemHooks.idOf(item);
        String line = id != null ? id : ItemLibrary.toGiveSyntax(item);
        change("add item", lines -> lines.add(HologramLine.Item.of(line, false)));
        return true;
    }

    private void move(int line, int by) {
        change("move line " + (line + 1), lines -> {
            int to = line + by;
            if (line < lines.size() && to >= 0 && to < lines.size())
                lines.add(to, lines.remove(line));
        });
    }

    /** Changes the lines it shows, which become its own (none left: it inherits them again). */
    private void change(String what, Consumer<List<HologramLine>> edit) {
        editMine(mine, "hologram", "hologram " + (index + 1) + " " + what, d -> {
            if (index >= d.holograms().size())
                return d;
            List<Hologram> holograms = new ArrayList<>(d.holograms());
            Hologram hologram = holograms.get(index);
            List<HologramLine> lines = new ArrayList<>(lines(hologram));
            edit.accept(lines);
            holograms.set(index, hologram.edit(t -> t.withLines(lines)));
            return d.withHolograms(holograms);
        });
    }
}
