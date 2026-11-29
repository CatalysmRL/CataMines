package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.ChoiceArgument;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Depth;
import me.catalysmrl.catamines.utils.message.Message;

import java.util.List;
import java.util.Map;

/** {@code /cm timer <mine> <amount> [seconds|minutes|hours|days]} */
public class TimerCommand extends SubCommand {

    private static final Map<String, Integer> UNITS = Map.of(
            "seconds", 1, "s", 1,
            "minutes", 60, "m", 60,
            "hours", 3600, "h", 3600,
            "days", 86400, "d", 86400);
    private static final List<String> UNIT_ORDER = List.of("seconds", "minutes", "hours", "days", "s", "m", "h", "d");

    public TimerCommand(CataMines plugin) {
        super(plugin, "timer", Message.TIMER_USAGE, Message.TIMER_DESCRIPTION, "delay", "setdelay");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Depth.MINE)
                .then(argument("amount", IntegerArgumentType.integer(1))
                        .executes(ctx -> setDelay(ctx, 1))
                        .then(argument("unit", ChoiceArgument.of(UNIT_ORDER, s -> s, Message.TIMER_INVALID_FORMAT))
                                .executes(ctx -> setDelay(ctx, UNITS.get(ctx.getArgument("unit", String.class)))))));
    }

    private int setDelay(CommandContext<CommandSourceStack> ctx, int multiplier) throws CommandSyntaxException {
        int seconds = IntegerArgumentType.getInteger(ctx, "amount") * multiplier;
        return forEachTarget(ctx, (sender, target) -> {
            target.getMine().getController().setResetDelay(seconds);
            Message.TIMER_SUCCESS.send(sender);
            return Outcome.CHANGED;
        });
    }
}
