package me.catalysmrl.catamines.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.commands.generic.ConfirmCommand;
import me.catalysmrl.catamines.commands.generic.HelpCommand;
import me.catalysmrl.catamines.commands.generic.ListCommand;
import me.catalysmrl.catamines.commands.generic.RedoCommand;
import me.catalysmrl.catamines.commands.generic.ReloadCommand;
import me.catalysmrl.catamines.commands.generic.RewardDebugCommand;
import me.catalysmrl.catamines.commands.generic.UndoCommand;
import me.catalysmrl.catamines.commands.mine.*;

import java.util.List;

/**
 * The {@code /catamines} (alias {@code /cm}) root command. Register new subcommands in the list below.
 */
public final class CataCommand {

    private static final List<String> ALIASES = List.of("cm", "cmine", "cmines");

    private final HelpCommand help;
    private final List<SubCommand> subCommands;

    public CataCommand(CataMines plugin) {
        this.help = new HelpCommand(plugin, this);
        this.subCommands = List.of(
                help,
                new ListCommand(plugin),
                new ReloadCommand(plugin),
                new ConfirmCommand(plugin),
                new UndoCommand(plugin),
                new RedoCommand(plugin),
                new RewardDebugCommand(plugin),
                new CreateCommand(plugin),
                new DeleteCommand(plugin),
                new RenameCommand(plugin),
                new DisplayNameCommand(plugin),
                new RedefineCommand(plugin),
                new SetCommand(plugin),
                new UnsetCommand(plugin),
                new ResetCommand(plugin),
                new ResetModeCommand(plugin),
                new ResetPercentageCommand(plugin),
                new TimerCommand(plugin),
                new StartCommand(plugin),
                new StopCommand(plugin),
                new StartTasksCommand(plugin),
                new StopTasksCommand(plugin),
                new SetTeleportCommand(plugin),
                new SetResetTeleportCommand(plugin),
                new TeleportCommand(plugin),
                new TeleportPlayersCommand(plugin),
                new GuiCommand(plugin),
                new SyncCommand(plugin),
                new DebugCommand(plugin));
    }

    public void register(Commands registrar) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("catamines")
                .executes(ctx -> {
                    help.show(ctx.getSource().getSender());
                    return Command.SINGLE_SUCCESS;
                });
        subCommands.forEach(sub -> sub.createNodes().forEach(root::then));
        registrar.register(root.build(), "CataMines command", ALIASES);
    }

    public List<SubCommand> getSubCommands() {
        return subCommands;
    }
}
