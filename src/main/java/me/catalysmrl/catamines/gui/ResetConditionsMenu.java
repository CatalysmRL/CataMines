package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.ResetConditions;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.Optional;

/**
 * When a mine resets: the timer and the blocks-left percentage. Left click types a value, right click turns it off,
 * shift click steps it up or down. Runs {@code /cm timer} and {@code /cm resetpercentage}.
 */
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
        return 3;
    }

    @Override
    protected void draw() {
        Optional<Mine> found = plugin.getMineRegistry().get(name);
        if (found.isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> new MineListMenu(plugin, player).open());
            return;
        }
        ResetConditions reset = found.get().definition().reset();
        long timer = reset.timer() == null ? 0 : reset.timer().toSeconds();
        set(11, Icons.item(Material.CLOCK, Icons.MINE_TIMER, player, timer(player, reset)), type -> {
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
        set(15, Icons.item(Material.STONE_PICKAXE, Icons.MINE_REMAINING, player, remaining(player, reset)), type -> {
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
    }

    private void setTimer(long seconds) {
        command("timer", name, "timer " + name + " " + (seconds <= 0 ? "off" : seconds + "s"));
    }

    private void setRemaining(double percent) {
        double clamped = Math.min(99, percent);
        command("resetpercentage", name, "resetpercentage " + name + " "
                + (clamped <= 0 ? "off" : MineMenus.number(clamped)));
    }

    static Object timer(Player player, ResetConditions reset) {
        return reset.timer() == null ? Message.GUI_OFF.component(player)
                : Lang.get().time(reset.timer().toSeconds(), "short", player);
    }

    static Object remaining(Player player, ResetConditions reset) {
        return reset.remainingBelow() == null ? Message.GUI_OFF.component(player)
                : MineMenus.number(reset.remainingBelow()) + "%";
    }
}
