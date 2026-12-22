package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.engine.ResetPlan;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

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
            if (state.created() > 0)
                map.put("created", state.created());
            map.put("last-reset", state.lastReset());
            map.put("total-blocks", state.totalBlocks());
            map.put("remaining-blocks", state.remainingBlocks());
            map.put("last-plan", refs(state.lastPlan()));
            if (state.peekNextPlan() != null)
                map.put("next-plan", refs(state.peekNextPlan()));
            if (state.planAfterForced() != null)
                map.put("plan-after-forced", refs(state.planAfterForced()));
            if (!state.cycles().isEmpty())
                map.put("cycles", new LinkedHashMap<>(state.cycles()));
            if (!state.placedBlocks().isEmpty()) {
                // world: [ "x y z type", ... ]
                Map<String, List<String>> byWorld = new TreeMap<>();
                state.placedBlocks().forEach((pos, type) -> byWorld.computeIfAbsent(pos.world(), w -> new ArrayList<>())
                        .add(pos.x() + " " + pos.y() + " " + pos.z() + " " + type));
                byWorld.values().forEach(Collections::sort);
                map.put("placed-blocks", byWorld);
            }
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

        List<ResetPlan.StepRef> steps = plan(map.get("last-plan"));
        Map<String, Integer> cycles = new HashMap<>();
        if (map.get("cycles") instanceof Map<?, ?> c) {
            c.forEach((key, value) -> {
                if (value instanceof Number n)
                    cycles.put(String.valueOf(key), n.intValue());
            });
        }
        Map<MineState.Pos, String> placed = new HashMap<>();
        if (map.get("placed-blocks") instanceof Map<?, ?> worlds) {
            worlds.forEach((world, blocks) -> {
                if (!(blocks instanceof List<?> list))
                    return;
                for (Object entry : list) {
                    String[] parts = String.valueOf(entry).trim().split(" ");
                    if (parts.length != 4 || placed.size() >= MineState.MAX_PLACED)
                        continue;
                    try {
                        placed.put(new MineState.Pos(String.valueOf(world), Integer.parseInt(parts[0]),
                                Integer.parseInt(parts[1]), Integer.parseInt(parts[2])), parts[3]);
                    } catch (NumberFormatException ignored) {
                    }
                }
            });
        }
        state.load(cycles, new ResetPlan(steps), number(map.get("last-reset")), number(map.get("total-blocks")),
                number(map.get("remaining-blocks")), placed);
        state.setCreated(number(map.get("created")));
        if (map.get("next-plan") instanceof List<?>)
            state.setNextPlan(new ResetPlan(plan(map.get("next-plan"))));
        if (map.get("next-plan") instanceof List<?> && map.get("plan-after-forced") instanceof List<?>)
            state.setPlanAfterForced(new ResetPlan(plan(map.get("plan-after-forced"))));
    }

    private static List<String> refs(ResetPlan plan) {
        List<String> refs = new ArrayList<>();
        for (ResetPlan.StepRef ref : plan.steps())
            refs.add(ref.variant() + "#" + ref.index());
        return refs;
    }

    /** Steps written as {@code variant#index}. */
    private static List<ResetPlan.StepRef> plan(Object value) {
        List<ResetPlan.StepRef> steps = new ArrayList<>();
        if (!(value instanceof List<?> list))
            return steps;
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
        return steps;
    }

    private static long number(Object value) {
        return value instanceof Number n ? Math.max(0, n.longValue()) : 0;
    }
}
