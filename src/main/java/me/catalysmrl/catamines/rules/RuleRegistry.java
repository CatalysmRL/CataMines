package me.catalysmrl.catamines.rules;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/** Registered actions, targeters and conditions, by lowercase name (aliases included). */
public final class RuleRegistry {

    private final Map<String, RuleComponents.Action> actions = new ConcurrentHashMap<>();
    private final Map<String, RuleComponents.Targeter> targeters = new ConcurrentHashMap<>();
    private final Map<String, RuleComponents.Condition> conditions = new ConcurrentHashMap<>();

    public void registerAction(RuleComponents.Action action, String name, String... aliases) {
        put(actions, action, name, aliases);
    }

    public void registerTargeter(RuleComponents.Targeter targeter, String name, String... aliases) {
        put(targeters, targeter, name, aliases);
    }

    public void registerCondition(RuleComponents.Condition condition, String name, String... aliases) {
        put(conditions, condition, name, aliases);
    }

    public @Nullable RuleComponents.Action action(String name) {
        return actions.get(name.toLowerCase(Locale.ROOT));
    }

    public @Nullable RuleComponents.Targeter targeter(String name) {
        return targeters.get(name.toLowerCase(Locale.ROOT));
    }

    public @Nullable RuleComponents.Condition condition(String name) {
        return conditions.get(name.toLowerCase(Locale.ROOT));
    }

    public Set<String> actionNames() {
        return new TreeSet<>(actions.keySet());
    }

    public Set<String> targeterNames() {
        return new TreeSet<>(targeters.keySet());
    }

    public Set<String> conditionNames() {
        return new TreeSet<>(conditions.keySet());
    }

    private static <T> void put(Map<String, T> map, T component, String name, String... aliases) {
        map.put(name.toLowerCase(Locale.ROOT), component);
        for (String alias : aliases)
            map.put(alias.toLowerCase(Locale.ROOT), component);
    }
}
