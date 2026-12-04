package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A menu listing entries in the first five rows, with previous/next page buttons next to close.
 */
public abstract class PagedMenu<T> extends Menu {

    private static final int PER_PAGE = 45;

    private int page;

    protected PagedMenu(CataMines plugin, Player player, @Nullable Menu parent) {
        super(plugin, player, parent);
    }

    /** The entries, in order; read on every redraw. */
    protected abstract List<T> entries();

    protected abstract ItemStack icon(T entry);

    protected abstract @Nullable Click click(T entry);

    @Override
    protected void draw() {
        List<T> entries = entries();
        int pages = Math.max(1, (entries.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.min(page, pages - 1);
        int start = page * PER_PAGE;
        for (int i = 0; i < PER_PAGE && start + i < entries.size(); i++) {
            T entry = entries.get(start + i);
            set(i, icon(entry), click(entry));
        }
        if (page > 0)
            set(bar() + 3, Icons.item(Material.SPECTRAL_ARROW, Icons.PREVIOUS_PAGE, player, page, pages), type -> {
                page--;
                refresh();
            });
        if (page < pages - 1)
            set(bar() + 5, Icons.item(Material.SPECTRAL_ARROW, Icons.NEXT_PAGE, player, page + 2, pages), type -> {
                page++;
                refresh();
            });
    }
}
