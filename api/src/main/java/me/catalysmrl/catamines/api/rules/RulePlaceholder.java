package me.catalysmrl.catamines.api.rules;

import org.jetbrains.annotations.Nullable;

/**
 * Placeholders for rules and every other CataMines text that has them (messages, holograms, drop amounts), like
 * {@code <myplugin.level>}. Register it with {@link me.catalysmrl.catamines.api.CataMinesApi#registerPlaceholder}.
 * <p>
 * Values are inserted as plain text: in messages they can't add formatting, in commands quotes, brackets,
 * backslashes and line breaks are left out (values can contain what players typed).
 */
@FunctionalInterface
public interface RulePlaceholder {

    /**
     * @param call where it's used ({@link RuleCall#target()}: for whom; arguments are empty)
     * @param key  what comes after the prefix: {@code level} for {@code <myplugin.level>}
     * @return the value, null if there's no such placeholder (it then stays as written)
     */
    @Nullable String value(RuleCall call, String key);
}
