package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.items.DropTables;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The drop tables {@code drop{table=...}} and {@code give{table=...}} roll, compiled once and again after
 * {@code drop-tables.yml} is reloaded.
 */
final class RuleTables {

    private static final Map<String, CompiledDrops> compiled = new ConcurrentHashMap<>();
    private static volatile int version = -1;

    private RuleTables() {
    }

    /**
     * The table, compiled.
     *
     * @throws IllegalArgumentException if there's no such table or it's broken
     */
    static CompiledDrops get(String name) {
        CataMines plugin = CataMines.getInstance();
        DropTables tables = plugin.getDropTables();
        if (tables.version() != version) {
            compiled.clear();
            version = tables.version();
        }
        CompiledDrops found = compiled.get(name);
        if (found != null)
            return found;
        List<String> problems = new ArrayList<>();
        CompiledDrops table = CompiledRules.compileTable(name, plugin.getRuleRegistry(), plugin.getLogger(), problems);
        if (table == null)
            throw new IllegalArgumentException(problems.isEmpty() ? "there's no table '" + name + "'"
                    : String.join("; ", problems));
        compiled.put(name, table);
        return table;
    }
}
