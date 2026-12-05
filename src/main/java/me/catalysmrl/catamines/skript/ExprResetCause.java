package me.catalysmrl.catamines.skript;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import me.catalysmrl.catamines.api.event.CataMineResetCompleteEvent;
import me.catalysmrl.catamines.api.event.CataMineResetEvent;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/** {@code reset cause} in the reset events: {@code timer}, {@code remaining}, {@code command} or {@code plugin}. */
public final class ExprResetCause extends SimpleExpression<String> {

    @Override
    public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed,
            SkriptParser.ParseResult parseResult) {
        if (!getParser().isCurrentEvent(CataMineResetEvent.class, CataMineResetCompleteEvent.class)) {
            Skript.error("The reset cause can only be used in the mine reset events");
            return false;
        }
        return true;
    }

    @Override
    protected String @Nullable [] get(Event event) {
        Enum<?> cause = switch (event) {
            case CataMineResetEvent e -> e.getCause();
            case CataMineResetCompleteEvent e -> e.getCause();
            default -> null;
        };
        return cause == null ? new String[0] : new String[] { cause.name().toLowerCase(Locale.ROOT) };
    }

    @Override
    public boolean isSingle() {
        return true;
    }

    @Override
    public Class<? extends String> getReturnType() {
        return String.class;
    }

    @Override
    public String toString(@Nullable Event event, boolean debug) {
        return "reset cause";
    }
}
