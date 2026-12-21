package me.catalysmrl.catamines.commands.generic;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.runtime.MiningStats;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.Map;

/** {@code /cm stats [player]}: how many blocks a player mined, in total and per mine. */
public class StatsCommand extends SubCommand {

    public StatsCommand(CataMines plugin) {
        super(plugin, "stats", Message.STATS_USAGE, Message.STATS_DESCRIPTION);
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.executes(this::show).then(argument("player", StringArgumentType.word())
                .suggests((ctx, b) -> {
                    String typed = b.getRemainingLowerCase();
                    Bukkit.getOnlinePlayers().stream().map(Player::getName)
                            .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(typed)).forEach(b::suggest);
                    return b.buildFuture();
                })
                .executes(this::show));
    }

    private int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSender sender = sender(ctx);
        OfflinePlayer player;
        String name;
        try {
            name = StringArgumentType.getString(ctx, "player");
            player = Bukkit.getPlayerExact(name);
            if (player == null)
                player = Bukkit.getOfflinePlayerIfCached(name);
            if (player == null)
                throw fail(sender, Message.STATS_UNKNOWN_PLAYER, name);
        } catch (IllegalArgumentException e) {
            if (!(sender instanceof Player self))
                throw fail(sender, Message.STATS_UNKNOWN_PLAYER, "-");
            player = self;
        }
        name = player.getName() == null ? String.valueOf(player.getUniqueId()) : player.getName();
        MiningStats stats = plugin.getStats();
        long total = stats.blocks(player.getUniqueId(), null);
        if (total == 0) {
            Message.STATS_NONE.send(sender, name);
            return Command.SINGLE_SUCCESS;
        }
        Message.STATS_HEADER.send(sender, name, total);
        for (Map.Entry<String, Long> mine : stats.mines(player.getUniqueId()).entrySet())
            Message.STATS_ENTRY.send(sender, mine.getKey(), mine.getValue());
        return Command.SINGLE_SUCCESS;
    }
}
