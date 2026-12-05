package me.catalysmrl.catamines.skript;

import ch.njol.skript.lang.Effect;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser;
import ch.njol.util.Kleenean;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.ResetCause;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;

/** {@code reset mine "diamonds"}: resets mines like {@code /cm reset}, with the reset cause {@code plugin}. */
public final class EffResetMine extends Effect {

    private Expression<String> mines;

    @Override
    @SuppressWarnings("unchecked")
    public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed,
            SkriptParser.ParseResult parseResult) {
        mines = (Expression<String>) exprs[0];
        return true;
    }

    @Override
    protected void execute(Event event) {
        CataMines plugin = CataMines.getInstance();
        for (String name : mines.getArray(event))
            plugin.getMineRegistry().get(name).ifPresent(mine -> plugin.getResetter().reset(mine, ResetCause.PLUGIN)
                    .exceptionally(e -> null)); // problems are logged by the resetter
    }

    @Override
    public String toString(@Nullable Event event, boolean debug) {
        return "reset mine " + mines.toString(event, debug);
    }
}
