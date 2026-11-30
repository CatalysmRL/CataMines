package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.ChoiceArgument;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Kind;
import me.catalysmrl.catamines.model.yaml.Durations;
import me.catalysmrl.catamines.utils.message.Message;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/** {@code /cm timer <mine> <amount> [seconds|minutes|hours|days]} or {@code /cm timer <mine> off} */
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
        node.then(target(Kind.MINE)
                .then(Commands.literal("off").executes(ctx -> setTimer(ctx, null)))
                .then(argument("amount", IntegerArgumentType.integer(1))
                        .executes(ctx -> setTimer(ctx, seconds(ctx, 1)))
                        .then(argument("unit", ChoiceArgument.of(UNIT_ORDER, s -> s, Message.TIMER_INVALID_FORMAT))
                                .executes(ctx -> setTimer(ctx,
                                        seconds(ctx, UNITS.get(ctx.getArgument("unit", String.class))))))));
    }

    private static Duration seconds(CommandContext<CommandSourceStack> ctx, int multiplier) {
        return Duration.ofSeconds((long) IntegerArgumentType.getInteger(ctx, "amount") * multiplier);
    }

    private int setTimer(CommandContext<CommandSourceStack> ctx, @Nullable Duration timer) throws CommandSyntaxException {
        return forEachTarget(ctx, (sender, mine, target) -> {
            if (timer == null)
                Message.TIMER_OFF.send(sender, mine.name());
            else
                Message.TIMER_SUCCESS.send(sender, mine.name(), Durations.format(timer));
            return mine.definition().withReset(mine.definition().reset().withTimer(timer));
        });
    }
}
