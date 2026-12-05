package me.catalysmrl.catamines.skript;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.skript.util.Timespan;
import ch.njol.util.Kleenean;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.runtime.Mine;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;

import java.util.OptionalLong;

/** {@code time until reset of mine "diamonds"}: none if the mine has no timer. */
public final class ExprTimeUntilReset extends SimpleExpression<Timespan> {

    private Expression<String> mine;

    @Override
    @SuppressWarnings("unchecked")
    public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed,
            SkriptParser.ParseResult parseResult) {
        mine = (Expression<String>) exprs[0];
        return true;
    }

    @Override
    protected Timespan @Nullable [] get(Event event) {
        String name = mine.getSingle(event);
        CataMines plugin = CataMines.getInstance();
        Mine found = name == null ? null : plugin.getMineRegistry().get(name).orElse(null);
        if (found == null)
            return new Timespan[0];
        OptionalLong seconds = plugin.getResetScheduler().secondsUntilReset(found, System.currentTimeMillis());
        return seconds.isEmpty() ? new Timespan[0]
                : new Timespan[] { new Timespan(Timespan.TimePeriod.SECOND, seconds.getAsLong()) };
    }

    @Override
    public boolean isSingle() {
        return true;
    }

    @Override
    public Class<? extends Timespan> getReturnType() {
        return Timespan.class;
    }

    @Override
    public String toString(@Nullable Event event, boolean debug) {
        return "time until reset of mine " + mine.toString(event, debug);
    }
}
