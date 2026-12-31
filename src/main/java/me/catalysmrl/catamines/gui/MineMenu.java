package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.items.ItemLibrary;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.yaml.MineReader;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * One mine: the mine itself on top (icon, names, status), what can be edited in the middle and actions below. Everything
 * else about it is in the settings ({@link MineSettingsMenu}). Actions run the matching command for the player.
 */
public final class MineMenu extends Menu {

    private String name;

    public MineMenu(CataMines plugin, Player player, @Nullable Menu parent, String name) {
        super(plugin, player, parent);
        this.name = name;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_MINE.component(player, name);
    }

    @Override
    protected boolean live() {
        return true;
    }

    @Override
    protected void draw() {
        Optional<Mine> found = plugin.getMineRegistry().get(name);
        if (found.isEmpty()) {
            // Deleted or renamed meanwhile
            Bukkit.getScheduler().runTask(plugin, () -> new MineListMenu(plugin, player).open());
            return;
        }
        Mine mine = found.get();
        MineDefinition own = mine.definition();
        MineSettings effective = plugin.getResetter().effective(mine).settings();

        header(mine);

        int blocks = own.variants().values().stream().flatMap(v -> v.steps().stream())
                .mapToInt(s -> s.content() instanceof Step.Blocks b ? b.entries().size() : 0).sum();
        set(10, Icons.item(Material.DIAMOND_ORE, Icons.MINE_COMPOSITION, player, blocks, own.variants().size()),
                type -> new VariantListMenu(plugin, player, this, name).open());
        set(12, Icons.item(Material.MAP, Icons.MINE_REGIONS, player, own.regions().size()),
                type -> new RegionsMenu(plugin, player, this, name).open());
        set(14, Icons.item(Material.CLOCK, Icons.MINE_RESET_CONDITIONS, player,
                SettingButtons.timer(player, own.reset()), SettingButtons.remaining(player, own.reset())),
                type -> new ResetConditionsMenu(plugin, player, this, name).open());
        set(16, Icons.item(Material.COMPARATOR, Icons.MINE_SETTINGS, player, onOff(effective.warnings()),
                onOff(effective.resetMessage()), SettingButtons.countdown(player, effective.countdown())),
                type -> new MineSettingsMenu(plugin, player, this, name).open());
        set(bar() + RULES, Icons.item(Material.WRITABLE_BOOK, Icons.MINE_RULES, player,
                MineMenus.ruleCount(plugin.getResetter().effective(mine).triggers())),
                type -> new TriggersMenu(plugin, player, this, name, RuleScope.mine(), Component.text(name)).open());
        set(bar() + ROLL, Icons.item(Material.ARMOR_STAND, Icons.MINE_HOLOGRAMS, player, own.holograms().size()),
                type -> new HologramsMenu(plugin, player, this, name).open());

        set(29, Icons.item(Material.REDSTONE, Icons.MINE_RESET, player), type -> {
            if (command("reset", name, "reset " + name))
                Bukkit.getScheduler().runTaskLater(plugin, this::refresh, 5L);
        });
        set(31, Icons.item(Material.ENDER_PEARL, Icons.MINE_TELEPORT, player), type -> {
            if (!allowed("teleport", name))
                return;
            player.closeInventory();
            if (command("teleport", name, "teleport " + name))
                sound(Sound.ITEM_CHORUS_FRUIT_TELEPORT);
        });
        set(33, Icons.item(Icons.REMOVE, Icons.MINE_DELETE, player, name), type -> {
            if (allowed("delete", name))
                new ConfirmMenu(plugin, player, this, Icons.CONFIRM_DELETE, name, () -> {
                    command("delete", name, "delete " + name);
                    if (plugin.getMineRegistry().get(name).isEmpty())
                        new MineListMenu(plugin, player).open();
                    else
                        open();
                }).open();
        });
    }

    /**
     * The mine itself on top: its icon, names and how it's doing. A click opens a window with its names, an item
     * clicked in the inventory becomes its icon and Q goes back to the picked one.
     */
    private void header(Mine mine) {
        MineDefinition own = mine.definition();
        Component displayName = MineMenus.displayName(mine, player);
        List<String> problems = plugin.getResetter().problems(mine);
        set(4, problems.isEmpty()
                ? Icons.item(MineMenus.icon(own), Icons.MINE_HEADER, player, displayName, name,
                        mine.state().remainingBlocks(), mine.state().totalBlocks(),
                        Math.round(mine.state().remainingPercent()), MineMenus.nextReset(plugin, mine))
                : Icons.item(MineMenus.icon(own), Icons.MINE_HEADER_SUSPENDED, player, displayName, name,
                        problems.size()), type -> {
            if (type == ClickType.DROP || type == ClickType.CONTROL_DROP) {
                if (own.icon() != null)
                    editMine(name, "settings", "icon default", d -> d.withIcon(null));
            } else {
                changeNames(own.displayName());
            }
        });
    }

    /** Asks for the names the player may change. Runs the commands, so each name has its own undo step. */
    private void changeNames(String displayName) {
        List<Field> fields = new ArrayList<>();
        if (may("rename"))
            fields.add(new Field.Text("name", Message.GUI_WINDOW_NAME, name));
        if (may("displayname"))
            fields.add(new Field.Text("display-name", Message.GUI_WINDOW_DISPLAY_NAME, displayName));
        if (fields.isEmpty()) {
            allowed("displayname", name); // says so
            return;
        }
        form(fields, answers -> {
            String newName = answers.changed("name") && !answers.get("name").isEmpty() ? answers.get("name") : name;
            if (!MineReader.NAME.matcher(newName).matches())
                throw new Prompts.Refused(Message.CREATE_INVALID_NAME);
            if (!newName.equals(name) && plugin.getMineRegistry().contains(newName))
                throw new Prompts.Refused(Message.CREATE_MINE_EXISTS, newName);
            if (answers.changed("display-name"))
                command("displayname", name, "displayname " + name + " " + (answers.get("display-name").isEmpty()
                        ? newName : answers.get("display-name")));
            if (!newName.equals(name) && command("rename", name, "rename " + name + " " + newName)
                    && plugin.getMineRegistry().contains(newName))
                name = newName;
        });
    }

    private boolean may(String permission) {
        return player.hasPermission("catamines." + permission)
                || player.hasPermission("catamines." + permission + "." + name);
    }

    private Component onOff(@Nullable Boolean value) {
        return (MineSettings.on(value) ? Message.GUI_ON : Message.GUI_OFF).component(player);
    }

    /** An item clicked in the player's inventory becomes the mine's icon. */
    @Override
    protected boolean ownItemClicked(ItemStack item, ClickType type) {
        String icon = ItemLibrary.toGiveSyntax(item);
        return editMine(name, "settings", "icon " + icon, d -> d.withIcon(icon));
    }
}
