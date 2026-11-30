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

    /** Whether a name matches a segment: null (not given) and {@code *} match everything. */
    public static boolean matches(@Nullable String segment, String name) {
        return segment == null || WILDCARD.equals(segment) || segment.equals(name);
    }
}
