package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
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
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * One mine, laid out like the v2 menu: composition, reset timer, blocks-left reset and settings in the second row;
 * name, reset, teleport and delete below; the mine's status in the corner. Actions run the matching command for the player.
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
        set(10, Icons.item(MineMenus.icon(own), Icons.MINE_COMPOSITION, player, blocks, own.variants().size()), null);

        // Reset conditions: type a value, right click turns it off, shift steps it up/down
        ResetConditions reset = own.reset();
        long timer = reset.timer() == null ? 0 : reset.timer().toSeconds();
        set(12, Icons.item(Material.CLOCK, Icons.MINE_TIMER, player, timer(reset)), type -> {
            switch (type) {
                case RIGHT -> command("timer", name, "timer " + name + " off");
                case SHIFT_LEFT -> setTimer(timer + 60);
                case SHIFT_RIGHT -> setTimer(timer - 60);
                case LEFT -> {
                    if (allowed("timer", name))
                        ask(Message.GUI_PROMPT_TIMER, answer -> command("timer", name, "timer " + name + " " + answer));
                }
                default -> {
                }
            }
            refresh();
        });
        double remaining = reset.remainingBelow() == null ? 0 : reset.remainingBelow();
        set(14, Icons.item(Material.STONE_PICKAXE, Icons.MINE_REMAINING, player, remaining(reset)), type -> {
            switch (type) {
                case RIGHT -> command("resetpercentage", name, "resetpercentage " + name + " off");
                case SHIFT_LEFT -> setRemaining(remaining + 5);
                case SHIFT_RIGHT -> setRemaining(remaining - 5);
                case LEFT -> {
                    if (allowed("resetpercentage", name))
                        ask(Message.GUI_PROMPT_REMAINING, answer -> command("resetpercentage", name,
                                "resetpercentage " + name + " " + answer.replace("%", "").trim()));
                }
                default -> {
                }
            }
            refresh();
        });

        set(16, Icons.item(Material.TORCH, Icons.MINE_SETTINGS, player, onOff(effective.warnings()),
                onOff(effective.resetMessage()), onOff(effective.actionbar())),
                type -> new MineSettingsMenu(plugin, player, this, name).open());

        set(28, Icons.item(Material.NAME_TAG, Icons.MINE_NAME, player, MineMenus.displayName(mine, player), name),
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

        set(30, Icons.item(Material.REDSTONE, Icons.MINE_RESET, player), type -> {
            if (command("reset", name, "reset " + name))
                Bukkit.getScheduler().runTaskLater(plugin, this::refresh, 5L);
        });
        set(32, Icons.item(Material.ENDER_PEARL, Icons.MINE_TELEPORT, player), type -> {
            if (!allowed("teleport", name))
                return;
            player.closeInventory();
            if (command("teleport", name, "teleport " + name))
                sound(Sound.ITEM_CHORUS_FRUIT_TELEPORT);
        });
        set(34, Icons.item(Material.REDSTONE_BLOCK, Icons.MINE_DELETE, player, name), type -> {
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
        set(bar() + 8, problems.isEmpty()
                ? Icons.item(Material.LIME_DYE, Icons.MINE_RUNNING, player, mine.state().remainingBlocks(),
                        mine.state().totalBlocks(), Math.round(mine.state().remainingPercent()),
                        MineMenus.nextReset(plugin, mine), lastText)
                : Icons.item(Material.GRAY_DYE, Icons.MINE_SUSPENDED, player, problems.size(), name), null);
    }

    private void setTimer(long seconds) {
        command("timer", name, "timer " + name + " " + (seconds <= 0 ? "off" : seconds + "s"));
    }

    private void setRemaining(double percent) {
        double clamped = Math.min(99, percent);
        command("resetpercentage", name, "resetpercentage " + name + " "
                + (clamped <= 0 ? "off" : MineMenus.number(clamped)));
    }

    private Object timer(ResetConditions reset) {
        return reset.timer() == null ? Message.GUI_OFF.component(player)
                : Lang.get().time(reset.timer().toSeconds(), "short", player);
    }

    private Object remaining(ResetConditions reset) {
        return reset.remainingBelow() == null ? Message.GUI_OFF.component(player)
                : MineMenus.number(reset.remainingBelow()) + "%";
    }

    private Component onOff(@Nullable Boolean value) {
        return (MineSettings.on(value) ? Message.GUI_ON : Message.GUI_OFF).component(player);
    }

    /** Asks in chat, then runs {@code answer} and reopens this menu. */
    private void ask(Message prompt, Consumer<String> answer) {
        ChatInput.ask(plugin, player, prompt, value -> {
            answer.accept(value);
            reopenLater();
        }, this::reopenLater);
    }
}
