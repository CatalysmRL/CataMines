package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Kind;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.BlocksLeft;
import org.jetbrains.annotations.Nullable;

import java.util.stream.Stream;

/**
 * {@code /cm remaining <mine> <amount|off>}: the mine resets once this many blocks or fewer are left, as a percent
 * ({@code 25%}) or a number of blocks ({@code 100}, {@code 0} = fully mined).
 */
public class RemainingCommand extends SubCommand {

    public RemainingCommand(CataMines plugin) {
        super(plugin, "remaining", Message.REMAINING_USAGE, Message.REMAINING_DESCRIPTION, "resetpercentage");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Kind.MINE)
                .then(Commands.literal("off").executes(ctx -> set(ctx, null)))
                // greedy: % isn't allowed in a plain word
                .then(argument("amount", StringArgumentType.greedyString())
                        .suggests((ctx, builder) -> {
                            String partial = builder.getRemaining();
                            Stream.of("25%", "10%", "100", "0").filter(s -> s.startsWith(partial))
                                    .forEach(builder::suggest);
                            return builder.buildFuture();
                        })
                        .executes(ctx -> set(ctx, StringArgumentType.getString(ctx, "amount")))));
    }

    private int set(CommandContext<CommandSourceStack> ctx, @Nullable String input) throws CommandSyntaxException {
        BlocksLeft amount = input == null ? null : BlocksLeft.parse(input);
        if (input != null && amount == null)
            throw fail(ctx.getSource().getSender(), Message.REMAINING_INVALID, input);
        return forEachTarget(ctx, (sender, mine, target) -> {
            if (amount == null)
                Message.REMAINING_OFF.send(sender, mine.name());
            else
                Message.REMAINING_SUCCESS.send(sender, mine.name(), amount.toString());
            return mine.definition().withReset(mine.definition().reset().withRemaining(amount));
        });
    }
}
