package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.items.ItemLibrary;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.ResetConditions;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * One mine: blocks, regions, reset conditions (timer and blocks left) and settings in the second row; reset, teleport
 * and delete below; rules, the icon (click an item in your inventory to change it) and the name in the row above
 * the bar, with the mine's status in the corner. Actions run the matching command for the player.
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

        int blocks = own.variants().values().stream().flatMap(v -> v.steps().stream())
                .mapToInt(s -> s.content() instanceof Step.Blocks b ? b.entries().size() : 0).sum();
        set(10, Icons.item(MineMenus.icon(own), Icons.MINE_COMPOSITION, player, blocks, own.variants().size()),
                type -> new VariantListMenu(plugin, player, this, name).open());
        set(12, Icons.item(Material.MAP, Icons.MINE_REGIONS, player, own.regions().size()),
                type -> new RegionsMenu(plugin, player, this, name).open());

        ResetConditions reset = own.reset();
        set(14, Icons.item(Material.CLOCK, Icons.MINE_RESET_CONDITIONS, player, ResetConditionsMenu.timer(player, reset),
                ResetConditionsMenu.remaining(player, reset)),
                type -> new ResetConditionsMenu(plugin, player, this, name).open());

        set(16, Icons.item(Material.TORCH, Icons.MINE_SETTINGS, player, onOff(effective.warnings()),
                onOff(effective.resetMessage()), MineSettingsMenu.countdown(player, effective.countdown())),
                type -> new MineSettingsMenu(plugin, player, this, name).open());
        set(bar() + RULES, Icons.item(Material.WRITABLE_BOOK, Icons.MINE_RULES, player, MineMenus.ruleCount(own.triggers())),
                type -> new TriggersMenu(plugin, player, this, name, RuleScope.mine(), Component.text(name)).open());

        set(bar() + ROLL, Icons.item(Material.CHEST, Icons.MINE_DROPS, player, own.drops().items().size()),
                type -> DropsMenu.ofMine(plugin, player, this, name).open());
        set(bar() + HELP - 1, Icons.item(Material.CRAFTER, Icons.MINE_BLOCK_SETTINGS, player, own.blockSettings().size()),
                type -> new BlockSettingsMenu(plugin, player, this, name).open());

        set(bar() + HELP, Icons.item(Material.NAME_TAG, Icons.MINE_NAME, player, MineMenus.displayName(mine, player), name),
                type -> {
                    if (type.isRightClick()) {
                        if (allowed("rename", name))
                            ask(Message.GUI_PROMPT_RENAME, answer -> {
                                if (command("rename", name, "rename " + name + " " + answer)
                                        && plugin.getMineRegistry().get(answer).isPresent())
                                    name = answer;
                            });
                    } else if (allowed("displayname", name)) {
                        ask(Message.GUI_PROMPT_DISPLAY_NAME,
                                answer -> command("displayname", name, "displayname " + name + " " + answer));
                    }
                });

        set(bar() + ICON, Icons.item(MineMenus.icon(own), Icons.MINE_ICON, player,
                (own.icon() != null ? Message.GUI_ICON_OWN : Message.GUI_ICON_AUTO).component(player)), type -> {
            if (type.isRightClick() && own.icon() != null)
                editMine(name, "settings", "icon default", d -> d.withIcon(null));
        });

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
        set(33, Icons.item(Material.REDSTONE_BLOCK, Icons.MINE_DELETE, player, name), type -> {
            if (allowed("delete", name))
                new ConfirmMenu(plugin, player, this, Icons.CONFIRM_DELETE, name, () -> {
                    command("delete", name, "delete " + name);
                    if (plugin.getMineRegistry().get(name).isEmpty())
                        new MineListMenu(plugin, player).open();
                    else
                        open();
                }).open();
        });

        // Status in the corner, like v2
        List<String> problems = plugin.getResetter().problems(mine);
        long last = mine.state().lastReset();
        Object lastText = last == 0 ? Message.INFO_TIME_NEVER.component(player) : Message.INFO_TIME_AGO.component(
                player, Lang.get().time((System.currentTimeMillis() - last) / 1000, "short", player));
        set(bar() + ADD, problems.isEmpty()
                ? Icons.item(Material.LIME_DYE, Icons.MINE_RUNNING, player, mine.state().remainingBlocks(),
                        mine.state().totalBlocks(), Math.round(mine.state().remainingPercent()),
                        MineMenus.nextReset(plugin, mine), lastText)
                : Icons.item(Material.GRAY_DYE, Icons.MINE_SUSPENDED, player, problems.size(), name), null);
    }

    /** An item clicked in the player's inventory becomes the mine's icon. */
    @Override
    protected boolean ownItemClicked(ItemStack item, ClickType type) {
        String icon = ItemLibrary.toGiveSyntax(item);
        return editMine(name, "settings", "icon " + icon, d -> d.withIcon(icon));
    }

    private Component onOff(@Nullable Boolean value) {
        return (MineSettings.on(value) ? Message.GUI_ON : Message.GUI_OFF).component(player);
    }
}
