package me.catalysmrl.catamines.commands.mine;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.command.SubCommand;
import me.catalysmrl.catamines.command.argument.ChoiceArgument;
import me.catalysmrl.catamines.command.argument.MineTargetArgument.Kind;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.Message;
import me.catalysmrl.catamines.model.yaml.Durations;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * {@code /cm timer <mine> <time>} with a time like {@code 90}, {@code 30s}, {@code 7m30s} or {@code 1h}
 * (a plain number is seconds), {@code /cm timer <mine> <amount> <unit>}, or {@code /cm timer <mine> off}.
 */
public class TimerCommand extends SubCommand {

    private static final Map<String, String> UNITS = Map.of(
            "seconds", "s", "s", "s",
            "minutes", "m", "m", "m",
            "hours", "h", "h", "h",
            "days", "d", "d", "d");
    private static final List<String> UNIT_ORDER = List.of("seconds", "minutes", "hours", "days", "s", "m", "h", "d");
    private static final List<String> EXAMPLES = List.of("30s", "1m", "5m", "10m", "30m", "1h");

    public TimerCommand(CataMines plugin) {
        super(plugin, "timer", Message.TIMER_USAGE, Message.TIMER_DESCRIPTION, "delay", "setdelay");
    }

    @Override
    protected void build(LiteralArgumentBuilder<CommandSourceStack> node) {
        node.then(target(Kind.MINE)
                .then(Commands.literal("off").executes(ctx -> setTimer(ctx, null)))
                .then(argument("time", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            String partial = builder.getRemainingLowerCase();
                            EXAMPLES.stream().filter(e -> e.startsWith(partial)).forEach(builder::suggest);
                            return builder.buildFuture();
                        })
                        .executes(ctx -> setTimer(ctx, parse(ctx, StringArgumentType.getString(ctx, "time"))))
                        .then(argument("unit", ChoiceArgument.of(UNIT_ORDER, s -> s, Message.TIMER_INVALID_FORMAT))
                                .executes(ctx -> setTimer(ctx, parse(ctx, StringArgumentType.getString(ctx, "time")
                                        + UNITS.get(ctx.getArgument("unit", String.class))))))));
    }

    private Duration parse(CommandContext<CommandSourceStack> ctx, String input) throws CommandSyntaxException {
        String time = input.toLowerCase(Locale.ROOT);
        if (time.chars().allMatch(Character::isDigit))
            time += "s";
        Optional<Duration> parsed = Durations.parse(time);
        if (parsed.isEmpty() || parsed.get().isZero())
            throw fail(sender(ctx), Message.TIMER_INVALID_FORMAT, input);
        return parsed.get();
    }

    private int setTimer(CommandContext<CommandSourceStack> ctx, @Nullable Duration timer) throws CommandSyntaxException {
        return forEachTarget(ctx, (sender, mine, target) -> {
            if (timer == null)
                Message.TIMER_OFF.send(sender, mine.name());
            else
                Message.TIMER_SUCCESS.send(sender, mine.name(), Lang.get().time(timer.toSeconds(), "short", sender));
            return mine.definition().withReset(mine.definition().reset().withTimer(timer));
        });
    }
}
