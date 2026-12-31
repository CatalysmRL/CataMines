package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.Map;

/**
 * The rules of one level (mine, variant, step or block), by trigger. Shows the triggers that work on that level:
 * player triggers on the first row, mine events on the second. Triggers with rules glow. Click one for its rules.
 * For a mine, Q turns the rules of {@code mine-defaults} off and on.
 */
public final class TriggersMenu extends Menu {

    /** Icon of each trigger. */
    private record Look(Material material, Icons.Icon icon) {
    }

    private static final Map<String, Look> LOOKS = Map.ofEntries(
            Map.entry("break", new Look(Material.IRON_PICKAXE, Icons.RULES_BREAK)),
            Map.entry("break-denied", new Look(Material.BARRIER, Icons.RULES_BREAK_DENIED)),
            Map.entry("hit", new Look(Material.ANVIL, Icons.RULES_HIT)),
            Map.entry("place", new Look(Material.BRICKS, Icons.RULES_PLACE)),
            Map.entry("interact", new Look(Material.LEVER, Icons.RULES_INTERACT)),
            Map.entry("enter", new Look(Material.OAK_DOOR, Icons.RULES_ENTER)),
            Map.entry("leave", new Look(Material.IRON_DOOR, Icons.RULES_LEAVE)),
            Map.entry("kill", new Look(Material.IRON_SWORD, Icons.RULES_KILL)),
            Map.entry("death", new Look(Material.SKELETON_SKULL, Icons.RULES_DEATH)),
            Map.entry("remaining", new Look(Material.HOPPER, Icons.RULES_REMAINING)),
            Map.entry("timer", new Look(Material.DAYLIGHT_DETECTOR, Icons.RULES_TIMER)),
            Map.entry("warning", new Look(Material.BELL, Icons.RULES_WARNING)),
            Map.entry("reset", new Look(Material.CLOCK, Icons.RULES_RESET)));

    /**
     * Where each trigger goes, the same at every level (a step has only some of them). Top row: mining and clicking on the left,
     * walking in and out on the right, denied breaks, kills and deaths below. Third row: blocks left and the timer on the left, the reset on the right.
     */
    private static final Map<String, Integer> SLOTS = Map.ofEntries(
            Map.entry("break", 10), Map.entry("hit", 11), Map.entry("place", 12), Map.entry("interact", 13),
            Map.entry("break-denied", 19),
            Map.entry("enter", 15), Map.entry("leave", 16),
            Map.entry("kill", 24), Map.entry("death", 25),
            Map.entry("remaining", 28), Map.entry("timer", 29),
            Map.entry("warning", 33), Map.entry("reset", 34));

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
    protected void draw() {
        Triggers triggers = plugin.getMineRegistry().get(mine).map(Mine::definition).map(scope::get).orElse(null);
        Triggers.Level level = scope.triggerLevel();
        if (triggers == null || level == null) {
            Bukkit.getScheduler().runTask(plugin, () -> parent.open());
            return;
        }
        for (Triggers.Kind kind : Triggers.kinds(level)) {
            Integer slot = SLOTS.get(kind.name());
            if (slot != null)
                button(slot, kind.name(), triggers);
        }
    }

    private void button(int slot, String trigger, Triggers triggers) {
        Look look = LOOKS.get(trigger);
        Icons.Icon icon = trigger.equals("reset") && scope.level() == RuleScope.Level.MINE ? Icons.RULES_RESET_MINE
                : look.icon();
        RuleListMenu.DefaultRules defaults = RuleListMenu.DefaultRules.of(plugin, mine, scope, trigger);
        boolean used = defaults != null && defaults.use() == RuleListMenu.DefaultRules.Use.USED;
        int count = used ? defaults.count() : triggers.get(trigger).size();
        ItemStack item = Icons.glow(Icons.item(look.material(), icon, player, count), count > 0);
        // Own rules are only removed in their list, where they can be seen
        boolean canSwitch = defaults != null && defaults.use() != RuleListMenu.DefaultRules.Use.REPLACED;
        if (defaults != null)
            Icons.addLore(item, 1, Message.GUI_RULES_DEFAULT_LINE.component(player,
                    defaults.use().state.component(player)));
        if (canSwitch)
            Icons.addLore(item, Integer.MAX_VALUE, defaults.use().hint.component(player));
        set(slot, item, type -> {
            if (type != ClickType.DROP && type != ClickType.CONTROL_DROP)
                new RuleListMenu(plugin, player, this, mine, scope, trigger, where).open();
            else if (canSwitch)
                RuleListMenu.switchDefaults(this, mine, trigger, defaults.use());
        });
    }
}
