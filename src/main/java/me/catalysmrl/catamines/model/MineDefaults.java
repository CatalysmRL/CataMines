package me.catalysmrl.catamines.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * {@code mine-defaults} from {@code config.yml}: settings and mine-level triggers for every mine that doesn't set
 * them itself.
 *
 * <ul>
 *   <li>Settings are filled in key by key ({@code settings.drops-to}, {@code settings.actionbar}, ...).</li>
 *   <li>Triggers are filled in per trigger: a mine with its own {@code on-reset} doesn't get the default one
 *   ({@code on-reset: []} turns it off).</li>
 *   <li>Drops are added to every mine, on top of the mine's own {@code drops:} (see {@link #dropsFor}), unless it has
 *   {@code settings.default-drops: false}.</li>
 *   <li>Holograms get {@link #hologram()} (key by key) for what they and their preset don't set.</li>
 * </ul>
 *
 * @param hologramPresets {@code presets} of {@code holograms.yml}: named looks holograms can use
 */
public record MineDefaults(MineSettings settings, Triggers triggers, Drops drops, HologramTemplate hologram,
        Map<String, HologramTemplate> hologramPresets) {

    public static final MineDefaults NONE = new MineDefaults(MineSettings.NONE, Triggers.NONE, Drops.NONE);

    public MineDefaults {
        Objects.requireNonNull(settings);
        Objects.requireNonNull(triggers);
        Objects.requireNonNull(drops);
        Objects.requireNonNull(hologram);
        hologramPresets = Collections.unmodifiableMap(new TreeMap<>(hologramPresets));
    }

    public MineDefaults(MineSettings settings, Triggers triggers, Drops drops) {
        this(settings, triggers, drops, HologramTemplate.NONE, Map.of());
    }

    /** These with the hologram look and presets of {@code holograms.yml}. */
    public MineDefaults withHolograms(HologramTemplate hologram, Map<String, HologramTemplate> presets) {
        return new MineDefaults(settings, triggers, drops, hologram, presets);
    }

    /** The hologram's preset, or {@link HologramTemplate#NONE} for none or an unknown one. */
    public HologramTemplate preset(Hologram hologram) {
        return hologram.preset() == null ? HologramTemplate.NONE
                : hologramPresets.getOrDefault(hologram.preset(), HologramTemplate.NONE);
    }

    /** What the hologram inherits: its preset over the default. */
    public HologramTemplate inherited(Hologram hologram) {
        return preset(hologram).over(this.hologram);
    }

    /** The hologram as it shows: its own values, then its preset's, then the default. */
    public HologramTemplate effective(Hologram hologram) {
        return hologram.own().over(inherited(hologram));
    }

    /** The rules a mine runs for a trigger: its own (maybe none), else the default ones. */
    public List<Triggers.Rule> rules(MineDefinition mine, String trigger) {
        List<Triggers.Rule> own = mine.triggers().rules().get(trigger);
        return own != null ? own : triggers.get(trigger);
    }

    /** The mine with exactly these rules for a trigger: with none, the default ones are turned off too. */
    public MineDefinition withRules(MineDefinition mine, String trigger, List<Triggers.Rule> rules) {
        return mine.withTriggers(rules.isEmpty() && !triggers.get(trigger).isEmpty()
                ? mine.triggers().withOff(trigger) : mine.triggers().with(trigger, rules));
    }

    /** The mine without own rules for a trigger, so it gets the default ones. */
    public MineDefinition withDefaultRules(MineDefinition mine, String trigger) {
        return mine.withTriggers(mine.triggers().with(trigger, List.of()));
    }

    /** The default drops this mine gets: all of them, or none if it turns them off. */
    public Drops dropsFor(MineDefinition mine) {
        return MineSettings.on(mine.settings().orElse(settings).orElse(MineSettings.BUILT_IN).defaultDrops())
                ? drops : Drops.NONE;
    }

    /** The mine with the default drops on or off. Nothing is stored if that's what it gets anyway. */
    public MineDefinition withDefaultDrops(MineDefinition mine, boolean on) {
        boolean inherited = MineSettings.on(settings.orElse(MineSettings.BUILT_IN).defaultDrops());
        return mine.withSettings(mine.settings().withDefaultDrops(on == inherited ? null : on));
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
