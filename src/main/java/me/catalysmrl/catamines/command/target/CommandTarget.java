package me.catalysmrl.catamines.command.target;

import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A parsed command target: {@code mine}, {@code mine:region} or {@code mine:variant:region}, each segment a
 * name or {@code *}. What the second and third segment mean depends on the command's
 * {@link me.catalysmrl.catamines.command.argument.MineTargetArgument.Kind}.
 */
public record CommandTarget(String raw, String mine, @Nullable String second, @Nullable String third) {

    public static final String WILDCARD = "*";

    /** Every mine ({@code *...}): needs {@code catamines.admin} and a confirmation. */
    public boolean isGlobal() {
        return WILDCARD.equals(mine);
    }

    /** The mines this target covers right now. */
    public List<Mine> mines(MineRegistry registry) {
        if (isGlobal())
            return List.copyOf(registry.all());
        return registry.get(mine).map(List::of).orElse(List.of());
    }

    /**
     * The region of a step segment ({@code region} or {@code region#2}), without the step number. Null stays null.
     */
    public static @Nullable String stepRegion(@Nullable String segment) {
        if (segment == null)
            return null;
        int hash = segment.indexOf('#');
        return hash < 0 ? segment : segment.substring(0, hash);
    }

    /**
     * Which of the steps filling the region a step segment means: {@code region#2} = the 2nd one of its variant.
     * 0 for all of them (no number), -1 if the number isn't one.
     */
    public static int stepNumber(@Nullable String segment) {
        int hash = segment == null ? -1 : segment.indexOf('#');
        if (hash < 0)
            return 0;
        try {
            int number = Integer.parseInt(segment.substring(hash + 1));
            return number >= 1 ? number : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Whether a name matches a segment: null (not given) and {@code *} match everything. */
    public static boolean matches(@Nullable String segment, String name) {
        return segment == null || WILDCARD.equals(segment) || segment.equals(name);
    }
}
