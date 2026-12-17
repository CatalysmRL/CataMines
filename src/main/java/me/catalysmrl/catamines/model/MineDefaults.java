package me.catalysmrl.catamines.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * {@code mine-defaults} from {@code config.yml}: settings and mine-level triggers for every mine that doesn't set
 * them itself.
 *
 * <ul>
 *   <li>Settings are filled in key by key ({@code settings.drops-to}, {@code settings.actionbar}, ...).</li>
 *   <li>Triggers are filled in per trigger: a mine with its own {@code on-reset} doesn't get the default one
 *   ({@code on-reset: []} turns it off).</li>
 *   <li>Drops are added to every mine, on top of the mine's own {@code drops:} (see {@link #drops()}).</li>
 * </ul>
 */
public record MineDefaults(MineSettings settings, Triggers triggers, Drops drops) {

    public static final MineDefaults NONE = new MineDefaults(MineSettings.NONE, Triggers.NONE, Drops.NONE);

    public MineDefaults {
        Objects.requireNonNull(settings);
        Objects.requireNonNull(triggers);
        Objects.requireNonNull(drops);
    }

    public MineDefaults(MineSettings settings, Triggers triggers) {
        this(settings, triggers, Drops.NONE);
    }

    /** The mine as it runs: its own values, then these defaults, then the built-in defaults. */
    public MineDefinition applyTo(MineDefinition mine) {
        MineSettings settings = mine.settings().orElse(this.settings).orElse(MineSettings.BUILT_IN);
        Map<String, List<Triggers.Rule>> rules = new LinkedHashMap<>(triggers.rules());
        rules.putAll(mine.triggers().rules());
        rules.values().removeIf(List::isEmpty);
        return new MineDefinition(mine.name(), mine.displayName(), mine.regions(), mine.variants(),
                mine.variantsRoll(), mine.reset(), rules.isEmpty() ? Triggers.NONE : new Triggers(rules), settings,
                mine.icon(), mine.holograms(), mine.drops(), mine.blockSettings());
    }
}
