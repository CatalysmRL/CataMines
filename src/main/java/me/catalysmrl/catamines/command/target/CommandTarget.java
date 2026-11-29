package me.catalysmrl.catamines.command.target;

import me.catalysmrl.catamines.api.mine.CataMine;
import me.catalysmrl.catamines.managers.MineManager;
import me.catalysmrl.catamines.mine.components.composition.CataMineComposition;
import me.catalysmrl.catamines.mine.components.region.CataMineRegion;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A parsed {@code mine[:region[:composition]]} target. Every segment is either a name or {@code *}.
 * Examples: {@code mine}, {@code mine:lower}, {@code mine:*}, {@code *}, {@code *:*:*}, {@code *:default}.
 */
public record CommandTarget(String raw, String mine, @Nullable String region, @Nullable String composition) {

    public static final String WILDCARD = "*";

    /** True if the target spans every mine ({@code *...}). Requires confirmation. */
    public boolean isGlobal() {
        return WILDCARD.equals(mine);
    }

    /** True if the target can resolve to more than one mine, region or composition. */
    public boolean isMultiple() {
        return WILDCARD.equals(mine) || WILDCARD.equals(region) || WILDCARD.equals(composition);
    }

    /** Resolves this target against the currently loaded mines. */
    public List<MineTarget> expand(MineManager mineManager) {
        List<MineTarget> targets = new ArrayList<>();
        for (CataMine m : new ArrayList<>(mineManager.getMines())) {
            if (!matches(mine, m.getName()))
                continue;
            if (region == null) {
                targets.add(new MineTarget(m, null, null));
                continue;
            }
            for (CataMineRegion r : new ArrayList<>(m.getRegionManager().getChoices())) {
                if (!matches(region, r.getName()))
                    continue;
                if (composition == null) {
                    targets.add(new MineTarget(m, r, null));
                    continue;
                }
                for (CataMineComposition c : new ArrayList<>(r.getCompositionManager().getChoices())) {
                    if (matches(composition, c.getName()))
                        targets.add(new MineTarget(m, r, c));
                }
            }
        }
        return targets;
    }

    private static boolean matches(String pattern, String name) {
        return WILDCARD.equals(pattern) || pattern.equals(name);
    }
}
