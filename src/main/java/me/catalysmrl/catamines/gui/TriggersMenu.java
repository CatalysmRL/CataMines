package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The rules of one level (mine, variant, step or block), by trigger. Shows the triggers that work on that level:
 * player triggers on the first row, mine events on the second. Triggers with rules glow. Click one for its rules.
 */
public final class TriggersMenu extends Menu {

    /** Icon of each trigger. */
    private record Look(Material material, Icons.Icon icon) {
    }

    private static final Map<String, Look> LOOKS = Map.of(
            "break", new Look(Material.IRON_PICKAXE, Icons.RULES_BREAK),
            "hit", new Look(Material.ANVIL, Icons.RULES_HIT),
            "place", new Look(Material.BRICKS, Icons.RULES_PLACE),
            "enter", new Look(Material.OAK_DOOR, Icons.RULES_ENTER),
            "leave", new Look(Material.IRON_DOOR, Icons.RULES_LEAVE),
            "remaining", new Look(Material.HOPPER, Icons.RULES_REMAINING),
            "timer", new Look(Material.DAYLIGHT_DETECTOR, Icons.RULES_TIMER),
            "warning", new Look(Material.BELL, Icons.RULES_WARNING),
            "reset", new Look(Material.CLOCK, Icons.RULES_RESET));

    /** Triggers caused by a player; the rest are mine events. */
    private static final Set<String> PLAYER_TRIGGERS = Set.of("break", "hit", "place", "enter", "leave");

    private final String mine;
    private final RuleScope scope;
    private final Component where;

    /** @param where what the rules belong to, for the title ("diamonds", "rare » step 2") */
    TriggersMenu(CataMines plugin, Player player, Menu parent, String mine, RuleScope scope, Component where) {
        super(plugin, player, parent);
        this.mine = mine;
        this.scope = scope;
        this.where = where;
    }

    @Override
    protected Component title() {
        return Message.GUI_TITLE_RULES.component(player, where);
    }

    @Override
    protected int rows() {
        return 5;
    }

    @Override
    protected void draw() {
        Triggers triggers = plugin.getMineRegistry().get(mine).map(Mine::definition).map(scope::get).orElse(null);
        Triggers.Level level = scope.triggerLevel();
        if (triggers == null || level == null) {
            Bukkit.getScheduler().runTask(plugin, () -> parent.open());
            return;
        }
        List<Triggers.Kind> kinds = Triggers.kinds(level);
        row(1, kinds.stream().filter(k -> PLAYER_TRIGGERS.contains(k.name())).toList(), triggers);
        row(2, kinds.stream().filter(k -> !PLAYER_TRIGGERS.contains(k.name())).toList(), triggers);
    }

    /** Lays the triggers out centered on {@code row}, with a gap between them if they fit. */
    private void row(int row, List<Triggers.Kind> kinds, Triggers triggers) {
        int n = kinds.size();
        int gap = n <= 4 ? 2 : 1;
        int first = 4 - (n - 1) * gap / 2;
        for (int i = 0; i < n; i++)
            button(row * 9 + first + i * gap, kinds.get(i).name(), triggers);
    }

    private void button(int slot, String trigger, Triggers triggers) {
        Look look = LOOKS.get(trigger);
        Icons.Icon icon = trigger.equals("reset") && scope.level() == RuleScope.Level.MINE ? Icons.RULES_RESET_MINE
                : look.icon();
        int count = triggers.get(trigger).size();
        set(slot, Icons.glow(Icons.item(look.material(), icon, player, count), count > 0), type ->
                new RuleListMenu(plugin, player, this, mine, scope, trigger, where).open());
    }
}
