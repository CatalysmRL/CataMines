package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A named rule in {@code rules.yml} that mine rules call with {@code rule{r=name, param=value}}.
 *
 * @param params parameter name → default value, in file order; a null default means it must be given
 */
public record LibraryRule(String name, Map<String, @Nullable String> params, Triggers.Rule rule) {

    public LibraryRule {
        params = Collections.unmodifiableMap(new LinkedHashMap<>(params));
    }
}
