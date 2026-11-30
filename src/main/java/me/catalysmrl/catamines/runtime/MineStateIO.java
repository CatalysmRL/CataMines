package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.engine.ResetPlan;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads and writes {@link MineState}. Lenient: state is a cache CataMines rewrites freely, so anything
 * unreadable just falls back to "never reset".
 */
final class MineStateIO {

    private MineStateIO() {
    }

    static String write(MineState state) {
        Map<String, Object> map = new LinkedHashMap<>();
        synchronized (state) {
            map.put("last-reset", state.lastReset());
            map.put("total-blocks", state.totalBlocks());
            map.put("remaining-blocks", state.remainingBlocks());
            List<String> plan = new ArrayList<>();
            for (ResetPlan.StepRef ref : state.lastPlan().steps())
                plan.add(ref.variant() + "#" + ref.index());
            map.put("last-plan", plan);
            if (!state.cycles().isEmpty())
                map.put("cycles", new LinkedHashMap<>(state.cycles()));
        }
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        return "# Runtime state of a CataMines mine. Managed by the plugin, don't edit.\n"
                + new Yaml(options).dump(map);
    }

    static void read(String yaml, MineState state) {
        Object root;
        try {
            root = new Yaml(new SafeConstructor(new LoaderOptions())).load(yaml);
        } catch (RuntimeException e) {
            return;
        }
        if (!(root instanceof Map<?, ?> map))
            return;

        List<ResetPlan.StepRef> steps = new ArrayList<>();
        if (map.get("last-plan") instanceof List<?> list) {
            for (Object entry : list) {
                String s = String.valueOf(entry);
                int hash = s.lastIndexOf('#');
                if (hash <= 0)
                    continue;
                try {
                    steps.add(new ResetPlan.StepRef(s.substring(0, hash), Integer.parseInt(s.substring(hash + 1))));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        Map<String, Integer> cycles = new HashMap<>();
        if (map.get("cycles") instanceof Map<?, ?> c) {
            c.forEach((key, value) -> {
                if (value instanceof Number n)
                    cycles.put(String.valueOf(key), n.intValue());
            });
        }
        state.load(cycles, new ResetPlan(steps), number(map.get("last-reset")), number(map.get("total-blocks")),
                number(map.get("remaining-blocks")));
    }

    private static long number(Object value) {
        return value instanceof Number n ? Math.max(0, n.longValue()) : 0;
    }
}
