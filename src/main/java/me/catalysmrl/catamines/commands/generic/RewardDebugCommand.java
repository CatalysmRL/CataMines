package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.rewards.RewardActionLine;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.utils.message.Messages;
import org.bukkit.command.CommandSender;

/** Developer tool for the reward parser. Not listed in help. */
public class RewardDebugCommand extends SubCommand {

    public RewardDebugCommand(CataMines plugin) {
        super(plugin, "testreward", ADMIN_PERMISSION, null, null);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(argument("line", StringArgumentType.greedyString()).executes(ctx -> {
            CommandSender sender = sender(ctx);
            String raw = StringArgumentType.getString(ctx, "line");
            Messages.sendColorized(sender, "&eParsing: &f" + raw);
            try {
                RewardActionLine actionLine = plugin.getRewardParser().parseActionLine(raw);
                Messages.sendColorized(sender, "&aSuccessfully parsed!");
                Messages.sendColorized(sender, "&7Action: " + actionLine.getAction().getClass().getSimpleName());
                Messages.sendColorized(sender,
                        "&7Targeter: " + actionLine.getTargeter().getTargeter().getClass().getSimpleName());
                Messages.sendColorized(sender, "&7Conditions: " + actionLine.getConditions().size());
            } catch (Exception e) {
                Messages.sendColorized(sender, "&cFailed: " + e.getMessage());
            }
            return Command.SINGLE_SUCCESS;
        }));
    }
}
