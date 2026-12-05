package me.catalysmrl.catamines.gui;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.runtime.Mine;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/**
 * The rules of one level (mine, variant, step or block), by trigger: on break, on reset and (mine only) on warning.
 * Click a trigger for its rules.
 */
public final class TriggersMenu extends Menu {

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
        return 4;
    }

    @Override
    protected void draw() {
        Triggers triggers = plugin.getMineRegistry().get(mine).map(Mine::definition).map(scope::get).orElse(null);
        if (triggers == null) {
            Bukkit.getScheduler().runTask(plugin, () -> parent.open());
            return;
        }
        boolean mineLevel = scope.level() == RuleScope.Level.MINE;
        button(mineLevel ? 11 : 12, Material.IRON_PICKAXE, Icons.RULES_BREAK, "break", triggers);
        button(mineLevel ? 13 : 14, Material.CLOCK, mineLevel ? Icons.RULES_RESET_MINE : Icons.RULES_RESET, "reset",
                triggers);
        if (mineLevel)
            button(15, Material.BELL, Icons.RULES_WARNING, "warning", triggers);
    }

    private void button(int slot, Material material, Icons.Icon icon, String trigger, Triggers triggers) {
        set(slot, Icons.item(material, icon, player, triggers.get(trigger).size()), type ->
                new RuleListMenu(plugin, player, this, mine, scope, trigger, where).open());
    }
}
