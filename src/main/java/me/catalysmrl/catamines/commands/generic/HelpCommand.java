package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.CataCommand;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.utils.message.Message;
import me.catalysmrl.catamines.utils.message.Messages;
import org.bukkit.command.CommandSender;

public class HelpCommand extends SubCommand {

    private final CataCommand root;

    public HelpCommand(CataMines plugin, CataCommand root) {
        super(plugin, "help", Message.HELP_USAGE, Message.HELP_DESCRIPTION);
        this.root = root;
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(ctx -> {
            show(sender(ctx));
            return Command.SINGLE_SUCCESS;
        });
    }

    /** Lists the commands the sender can use, or just the version banner without help permission. */
    public void show(CommandSender sender) {
        String version = plugin.getPluginMeta().getVersion();
        if (!hasAccess(sender)) {
            String versionString = "&7Running version &a" + version;
            String mineString = " ".repeat((versionString.length() - 11) / 2) + "&4&lC&ca&6t&ea&a&lM&bi&3n&9e&1s";
            sender.sendMessage("");
            Messages.sendColorized(sender, mineString);
            Messages.sendColorized(sender, versionString);
            sender.sendMessage("");
            return;
        }

        StringBuilder sb = new StringBuilder(Message.HELP_HEADER.format(sender, version));
        for (SubCommand command : root.getSubCommands()) {
            if (command.getUsage() == null || !command.hasAccess(sender))
                continue;
            sb.append("\n&7&l- &6").append(command.getUsage().format(sender));
        }
        Messages.sendColorized(sender, sb.toString());
    }
}
