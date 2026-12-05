package me.catalysmrl.catamines.skript;

import ch.njol.skript.lang.Literal;
import ch.njol.skript.lang.SkriptEvent;
import ch.njol.skript.lang.SkriptParser;
import me.catalysmrl.catamines.api.event.CataMineBlockBreakEvent;
import me.catalysmrl.catamines.api.event.CataMineResetCompleteEvent;
import me.catalysmrl.catamines.api.event.CataMineResetEvent;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/** The CataMines events, optionally only for some mines ({@code on mine reset of "diamonds"}). */
public abstract class EvtMine extends SkriptEvent {

    private @Nullable Literal<String> mines;

    @Override
    @SuppressWarnings("unchecked")
    public boolean init(Literal<?>[] args, int matchedPattern, SkriptParser.ParseResult parseResult) {
        mines = (Literal<String>) args[0];
        return true;
    }

    @Override
    public boolean check(Event event) {
        if (mines == null)
            return true;
        String name = mineName(event);
        return name != null && Arrays.stream(mines.getAll()).anyMatch(name::equalsIgnoreCase);
    }

    private static @Nullable String mineName(Event event) {
        return switch (event) {
            case CataMineResetEvent e -> e.getMineName();
            case CataMineResetCompleteEvent e -> e.getMineName();
            case CataMineBlockBreakEvent e -> e.getMineName();
            default -> null;
        };
    }

    protected abstract String what();

    @Override
    public String toString(@Nullable Event event, boolean debug) {
        return what() + (mines == null ? "" : " of " + mines.toString(event, debug));
    }

    public static final class Reset extends EvtMine {
        @Override
        protected String what() {
            return "mine reset";
        }
    }

    public static final class ResetComplete extends EvtMine {
        @Override
        protected String what() {
            return "mine reset complete";
        }
    }

    public static final class BlockBreak extends EvtMine {
        @Override
        protected String what() {
            return "mine block break";
        }
    }
}
