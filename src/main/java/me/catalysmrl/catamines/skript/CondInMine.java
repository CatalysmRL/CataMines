package me.catalysmrl.catamines.skript;

import ch.njol.skript.lang.Condition;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser;
import ch.njol.util.Kleenean;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import org.bukkit.Location;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;

/** {@code player's location is in mine "diamonds"}: inside any region of the mine. */
public final class CondInMine extends Condition {

    private Expression<Location> locations;
    private Expression<String> mine;

    @Override
    @SuppressWarnings("unchecked")
    public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed,
            SkriptParser.ParseResult parseResult) {
        locations = (Expression<Location>) exprs[0];
        mine = (Expression<String>) exprs[1];
        setNegated(matchedPattern == 1);
        return true;
    }

    @Override
    public boolean check(Event event) {
        String name = mine.getSingle(event);
        Mine found = name == null ? null : CataMines.getInstance().getMineRegistry().get(name).orElse(null);
        CompiledMine compiled;
        try {
            compiled = found == null ? null : CataMines.getInstance().getResetter().compile(found);
        } catch (CompiledMine.CompileException e) {
            compiled = null;
        }
        if (compiled == null)
            return isNegated();
        CompiledMine finalCompiled = compiled;
        return locations.check(event, finalCompiled::contains, isNegated());
    }

    @Override
    public String toString(@Nullable Event event, boolean debug) {
        return locations.toString(event, debug) + (isNegated() ? " is not" : " is") + " in mine "
                + mine.toString(event, debug);
    }
}
