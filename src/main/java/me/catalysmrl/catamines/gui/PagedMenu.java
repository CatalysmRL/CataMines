package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A menu listing entries in the first four rows, with previous/next page buttons next to close. The row above the
 * navigation bar holds the settings of what the list belongs to.
 */
public abstract class PagedMenu<T> extends Menu {

    private int page;

    protected PagedMenu(CataMines plugin, Player player, @Nullable Menu parent) {
        super(plugin, player, parent);
    }

    /** How many entries fit on a page; fewer leaves rows above the navigation bar for other buttons. */
    protected int perPage() {
        return 36;
    }

    @Override
    protected int fillerStart() {
        return bar() - 9;
    }

    /** The entries, in order; read on every redraw. */
    protected abstract List<T> entries();

    protected abstract ItemStack icon(T entry);

    protected abstract @Nullable Click click(T entry);

    @Override
    protected void draw() {
        List<T> entries = entries();
        int pages = Math.max(1, (entries.size() + perPage() - 1) / perPage());
        page = Math.min(page, pages - 1);
        int start = page * perPage();
        for (int i = 0; i < perPage() && start + i < entries.size(); i++) {
            T entry = entries.get(start + i);
            set(i, icon(entry), click(entry));
        }
        if (page > 0)
            set(bar() + PREVIOUS, Icons.item(Material.SPECTRAL_ARROW, Icons.PREVIOUS_PAGE, player, page, pages), type -> {
                page--;
                refresh();
            });
        if (page < pages - 1)
            set(bar() + NEXT, Icons.item(Material.SPECTRAL_ARROW, Icons.NEXT_PAGE, player, page + 2, pages), type -> {
                page++;
                refresh();
            });
    }
}
