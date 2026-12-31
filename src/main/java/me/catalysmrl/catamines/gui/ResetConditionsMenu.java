package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Optional;

/** When a mine resets: the timer and the blocks left (see {@link SettingButtons} for their clicks). */
public final class ResetConditionsMenu extends Menu {

    private final String name;

    public ResetConditionsMenu(CataMines plugin, Player player, Menu parent, String name) {
        super(plugin, player, parent);
        this.name = name;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_RESET_CONDITIONS.component(player, name);
    }

    @Override
    protected int rows() {
        return 4;
    }

    @Override
    protected void draw() {
        Optional<Mine> found = plugin.getMineRegistry().get(name);
        if (found.isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> new MineListMenu(plugin, player).open());
            return;
        }
        SettingButtons buttons = new SettingButtons(this, plugin, player, found.get());
        buttons.place(SettingButtons.Setting.TIMER, 11);
        buttons.place(SettingButtons.Setting.REMAINING, 15);
    }
}
