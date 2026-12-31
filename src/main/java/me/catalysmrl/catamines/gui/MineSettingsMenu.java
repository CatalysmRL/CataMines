package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.gui.SettingButtons.Setting;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Optional;

/**
 * A mine's settings (v2's flags menu), a row per topic with its name first; {@link SettingButtons} makes the buttons.
 * Changes can be undone with {@code /cm undo}.
 */
public final class MineSettingsMenu extends Menu {

    /** What belongs together, in the order it's shown. */
    private enum Topic {
        RESETS(Material.REDSTONE, Icons.SETTINGS_TOPIC_RESETS, List.of(Setting.RESET_STYLE, Setting.WARNINGS,
                Setting.RESET_TELEPORT)),
        DISPLAY(Material.ITEM_FRAME, Icons.SETTINGS_TOPIC_DISPLAY, List.of(Setting.COUNTDOWN, Setting.GLOW)),
        MINING(Material.DIAMOND_PICKAXE, Icons.SETTINGS_TOPIC_MINING, List.of(Setting.BREAK_REQUIRES,
                Setting.BREAK_DENIED, Setting.HITS, Setting.REGENERATE)),
        DROPS(Material.DIAMOND, Icons.SETTINGS_TOPIC_DROPS, List.of(Setting.DROPS_TO, Setting.XP,
                Setting.DROP_MULTIPLIER, Setting.MINE_DROPS));

        final Material material;
        final Icons.Icon icon;
        final List<Setting> settings;

        Topic(Material material, Icons.Icon icon, List<Setting> settings) {
            this.material = material;
            this.icon = icon;
            this.settings = settings;
        }
    }

    private final String name;

    public MineSettingsMenu(CataMines plugin, Player player, Menu parent, String name) {
        super(plugin, player, parent);
        this.name = name;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_SETTINGS.component(player, name);
    }

    @Override
    protected void draw() {
        Optional<Mine> found = plugin.getMineRegistry().get(name);
        if (found.isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> new MineListMenu(plugin, player).open());
            return;
        }
        SettingButtons buttons = new SettingButtons(this, plugin, player, found.get());
        for (Topic topic : Topic.values()) {
            int row = topic.ordinal() * 9;
            set(row, Icons.item(topic.material, topic.icon, player), null);
            set(row + 1, Icons.divider(topic.ordinal() % 2 == 0), null);
            for (int i = 0; i < topic.settings.size(); i++)
                buttons.place(topic.settings.get(i), row + 2 + i);
        }
    }
}
