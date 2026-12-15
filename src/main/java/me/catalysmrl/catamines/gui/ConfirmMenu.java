package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** "Are you sure?" in one row, like v2: confirm on the left, cancel (back) on the right. */
public final class ConfirmMenu extends Menu {

    private final Icons.Icon question;
    private final Object arg;
    private final Runnable onConfirm;

    public ConfirmMenu(CataMines plugin, Player player, Menu parent, Icons.Icon question, Object arg,
            Runnable onConfirm) {
        super(plugin, player, parent);
        this.question = question;
        this.arg = arg;
        this.onConfirm = onConfirm;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_CONFIRM.component(player);
    }

    @Override
    protected int rows() {
        return 1;
    }

    @Override
    protected boolean remembered() {
        return false;
    }

    @Override
    protected void draw() {
        set(0, Icons.item(Material.LIME_STAINED_GLASS_PANE, question, player, arg), type -> onConfirm.run());
        set(8, Icons.item(Material.RED_STAINED_GLASS_PANE, Icons.CANCEL, player), type -> parent.open());
    }
}
