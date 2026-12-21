package me.catalysmrl.catamines.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.commands.generic.ConfirmCommand;
import me.catalysmrl.catamines.commands.generic.HelpCommand;
import me.catalysmrl.catamines.commands.generic.ItemCommand;
import me.catalysmrl.catamines.commands.generic.VarCommand;
import me.catalysmrl.catamines.commands.generic.ListCommand;
import me.catalysmrl.catamines.commands.generic.StatsCommand;
import me.catalysmrl.catamines.commands.generic.TopCommand;
import me.catalysmrl.catamines.commands.generic.RedoCommand;
import me.catalysmrl.catamines.commands.generic.ReloadCommand;
import me.catalysmrl.catamines.commands.generic.UndoCommand;
import me.catalysmrl.catamines.commands.generic.VersionCommand;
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
        SubCommand.onIncomplete(help::showCommand);
        this.subCommands = List.of(
                help,
                new ListCommand(plugin),
                new StatsCommand(plugin),
                new TopCommand(plugin),
                new InfoCommand(plugin),
                new CreateCommand(plugin),
                new DeleteCommand(plugin),
                new RenameCommand(plugin),
                new DisplayNameCommand(plugin),
                new RedefineCommand(plugin),
                new CopyCommand(plugin),
                new SelectCommand(plugin),
                new HologramCommand(plugin),
                new ShowCommand(plugin),
                new RegionCommand(plugin),
                new VariantCommand(plugin),
                new PatternCommand(plugin),
                new SetCommand(plugin),
                new UnsetCommand(plugin),
                new ResetCommand(plugin),
                new TeleportCommand(plugin),
                new TimerCommand(plugin),
                new RemainingCommand(plugin),
                new WorldGuardCommand(plugin),
                new GuiCommand(plugin),
                new ReloadCommand(plugin),
                new VersionCommand(plugin),
                new ItemCommand(plugin),
                new VarCommand(plugin),
                new ConfirmCommand(plugin),
                new UndoCommand(plugin),
                new RedoCommand(plugin));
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
