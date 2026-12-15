package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.gui.Menu;
import me.catalysmrl.catamines.gui.MineListMenu;
import me.catalysmrl.catamines.gui.MineMenu;
import me.catalysmrl.catamines.lang.Message;

/** {@code /cm gui [mine]}: the menu the player was in last (else the mine list), or one mine's menu. */
public class GuiCommand extends SubCommand {

    public GuiCommand(CataMines plugin) {
        super(plugin, "gui", Message.GUI_USAGE, Message.GUI_DESCRIPTION, "menu");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> {
            if (!Menu.reopenLast(player(ctx)))
                new MineListMenu(plugin, player(ctx)).open();
            return Command.SINGLE_SUCCESS;
        }).then(singleMine().executes(ctx -> {
            new MineMenu(plugin, player(ctx), new MineListMenu(plugin, player(ctx)), mine(ctx).name()).open();
            return Command.SINGLE_SUCCESS;
        }));
    }
}
