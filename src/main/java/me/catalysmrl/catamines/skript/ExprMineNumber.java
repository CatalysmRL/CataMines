package me.catalysmrl.catamines.skript;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.runtime.Mine;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;

/** A mine's block counts: blocks left, total blocks, percent left. */
public final class ExprMineNumber extends SimpleExpression<Number> {

    static final String[] PATTERNS = {
            "[the] (blocks left|remaining blocks) (in|of) [the] mine %string%",
            "[the] total blocks (in|of) [the] mine %string%",
            "[the] percent[age] [of blocks] left (in|of) [the] mine %string%",
    };

    private Expression<String> mine;
    private int what;

    @Override
    @SuppressWarnings("unchecked")
    public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed,
            SkriptParser.ParseResult parseResult) {
        mine = (Expression<String>) exprs[0];
        what = matchedPattern;
        return true;
    }

    @Override
    protected Number @Nullable [] get(Event event) {
        String name = mine.getSingle(event);
        Mine found = name == null ? null : CataMines.getInstance().getMineRegistry().get(name).orElse(null);
        if (found == null)
            return new Number[0];
        Number value = switch (what) {
            case 0 -> found.state().remainingBlocks();
            case 1 -> found.state().totalBlocks();
            default -> Math.round(found.state().remainingPercent() * 10) / 10.0;
        };
        return new Number[] { value };
    }

    @Override
    public boolean isSingle() {
        return true;
    }

    @Override
    public Class<? extends Number> getReturnType() {
        return Number.class;
    }

    @Override
    public String toString(@Nullable Event event, boolean debug) {
        String[] names = { "blocks left", "total blocks", "percent left" };
        return names[what] + " of mine " + mine.toString(event, debug);
    }
}
