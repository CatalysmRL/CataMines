package me.catalysmrl.catamines.skript;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.runtime.Mine;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;

/** {@code all mines}: the names of all mines. */
public final class ExprAllMines extends SimpleExpression<String> {

    @Override
    public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed,
            SkriptParser.ParseResult parseResult) {
        return true;
    }

    @Override
    protected String[] get(Event event) {
        return CataMines.getInstance().getMineRegistry().all().stream().map(Mine::name).sorted()
                .toArray(String[]::new);
    }

    @Override
    public boolean isSingle() {
        return false;
    }

    @Override
    public Class<? extends String> getReturnType() {
        return String.class;
    }

    @Override
    public String toString(@Nullable Event event, boolean debug) {
        return "all mines";
    }
}
