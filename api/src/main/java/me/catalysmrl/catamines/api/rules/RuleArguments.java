package me.catalysmrl.catamines.api.rules;

import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * The arguments of a rule line as written ({@code myaction{amount=5;msg=Hi}}), for checking them when a mine is
 * loaded. Several names for one argument (aliases) are tried in order: {@code raw("amount", "a")}.
 */
public interface RuleArguments {

    /** The value as written (placeholders not worked out), null if none of the names is given. */
    @Nullable String raw(String... names);

    /** Whether one of the names is given. */
    boolean has(String... names);

    /** @throws IllegalArgumentException if none of the names is given */
    void require(String... names);

    /**
     * @throws IllegalArgumentException if the value is given, has no placeholders and isn't a number (or math like
     *                                  {@code 60 * 5}) between min and max
     */
    void requireNumber(double min, double max, String... names);

    /** @throws IllegalArgumentException for arguments not in {@code allowed} (catches typos) */
    void allowOnly(Set<String> allowed);
}
