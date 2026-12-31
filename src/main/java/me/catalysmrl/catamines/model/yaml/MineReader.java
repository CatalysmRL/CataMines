package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.BlocksLeft;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.Hologram;
import me.catalysmrl.catamines.model.HologramLine;
import me.catalysmrl.catamines.model.HologramStyle;
import me.catalysmrl.catamines.model.HologramTemplate;
import me.catalysmrl.catamines.model.LibraryRule;
import me.catalysmrl.catamines.model.MineDefaults;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.Regenerate;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.RegionDefinition.Radius2;
import me.catalysmrl.catamines.model.RegionDefinition.Radius3;
import me.catalysmrl.catamines.model.RegionDefinition.Vec2;
import me.catalysmrl.catamines.model.RegionDefinition.Vec3;
import me.catalysmrl.catamines.model.ResetConditions;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.model.VeinSize;
import me.catalysmrl.catamines.model.Xp;
import org.jetbrains.annotations.Nullable;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Reads mine files (see {@code docs/mine-format.md}). Strict: unknown keys and unknown triggers are errors, so
 * typos are reported instead of silently ignored. All problems are collected before failing.
 */
public final class MineReader {

    public static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]+");

    private static final Set<String> MINE_KEYS = Set.of("format-version", "name", "display-name", "icon", "regions",
            "variants", "variants-roll", "reset", "settings", "holograms", "drops", "block-settings");
    private static final Set<String> VARIANT_KEYS = Set.of("weight", "icon", "steps", "steps-roll");
    private static final Set<String> STEP_KEYS = Set.of("fill", "blocks", "pattern", "chance", "refill", "replace",
            "regenerate", "regenerate-block", "regenerate-placeholder");
    private static final Set<String> BLOCK_KEYS = Set.of("block", "weight", "chance", "drops", "match-by", "hardness", "hits", "xp",
            "glow", "glow-range", "glow-in-mine", "vein");
    /** {@code block-settings:} entries: like a block entry, without what places it. */
    private static final Set<String> BLOCK_SETTING_KEYS = BLOCK_KEYS.stream()
            .filter(key -> !key.equals("weight") && !key.equals("chance") && !key.equals("vein"))
            .collect(Collectors.toUnmodifiableSet());
    private static final Set<String> DROPS_KEYS = Set.of("replace", "roll", "items", "chance");
    private static final Set<String> DROP_KEYS = Set.of("item", "table", "amount", "chance", "fortune", "owner", "pity",
            "glow", "beam", "beam-style", "show-name", "if", "on-drop");
    private static final Pattern AMOUNT = Pattern.compile("(\\d{1,5})(?:\\s*-\\s*(\\d{1,5}))?");
    private static final Pattern MATH = Pattern.compile("[<%+*/()^]");
    private static final Set<String> RULE_KEYS = Set.of("match", "if", "do", "else", "final", "at", "every", "cooldown",
            "distance", "region");
    private static final Set<String> RESET_KEYS = Set.of("timer", "remaining", "remaining-below");
    private static final Set<String> SETTINGS_KEYS = Set.of("reset-teleport", "reset-teleport-location", "drops-to",
            "full-inventory", "full-inventory-text", "xp", "drop-multiplier",
            "warnings", "warning-times", "reset-message", "messages-to", "countdown-to", "broadcast-distance", "warning-text", "reset-text",
            "countdown", "countdown-text", "bossbar-color", "bossbar-style", "actionbar", "actionbar-text", "break-requires", "break-denied",
            "break-denied-display", "break-denied-cooldown",
            "hit-display", "hit-text", "hit-range", "glow-range", "glow-in-mine", "glow-limit", "reset-style", "reset-time", "regenerate", "regenerate-block",
            "regenerate-placeholder", "default-drops");

    private final List<String> problems = new ArrayList<>();

    private MineReader() {
    }

    /**
     * @param yaml     the file content
     * @param fileName the file name without {@code .yml}, used as default name; may be null
     */
    public static MineDefinition read(String yaml, @Nullable String fileName) throws MineFormatException {
        String source = fileName == null ? "<mine>" : fileName + ".yml";
        Object root;
        try {
            root = new Yaml(new SafeConstructor(new LoaderOptions())).load(yaml);
        } catch (YAMLException e) {
            throw new MineFormatException(source, List.of("invalid YAML: " + e.getMessage()));
        }

        MineReader reader = new MineReader();
        MineDefinition mine = reader.mine(root, fileName);
        if (!reader.problems.isEmpty() || mine == null)
            throw new MineFormatException(source, reader.problems);
        return mine;
    }

    private static final Pattern REGIONS_SECTION = Pattern.compile("(?m)^regions:.*(?:\\R(?:[ \\t#].*)?)*");

    /**
     * The regions of a mine file with problems, those that can be read. With invalid YAML only the {@code regions:}
     * section counts, so a slip further down doesn't matter.
     */
    public static List<RegionDefinition> readRegions(String yaml) {
        Object root = lenient(yaml);
        if (root == null) {
            Matcher section = REGIONS_SECTION.matcher(yaml);
            root = section.find() ? lenient(section.group()) : null;
        }
        List<RegionDefinition> regions = new ArrayList<>();
        if (root instanceof Map<?, ?> map && map.get("regions") instanceof Map<?, ?> found) {
            MineReader reader = new MineReader();
            for (Object value : found.values()) {
                RegionDefinition region = reader.region(value, "regions");
                if (region != null)
                    regions.add(region);
            }
        }
        return regions;
    }

    private static @Nullable Object lenient(String yaml) {
        try {
            return new Yaml(new SafeConstructor(new LoaderOptions())).load(yaml);
        } catch (YAMLException e) {
            return null;
        }
    }

    /**
     * Reads the {@code mine-defaults} section of {@code config.yml}.
     *
     * @param configYaml the whole {@code config.yml}
     * @return {@link MineDefaults#NONE} if there's no such section
     */
    public static MineDefaults readDefaults(String configYaml) throws MineFormatException {
        Object root;
        try {
            root = new Yaml(new SafeConstructor(new LoaderOptions())).load(configYaml);
        } catch (YAMLException e) {
            throw new MineFormatException("config.yml", List.of("invalid YAML: " + e.getMessage()));
        }
        if (!(root instanceof Map<?, ?> config) || config.get("mine-defaults") == null)
            return MineDefaults.NONE;
        MineReader reader = new MineReader();
        MineDefaults defaults = reader.defaults(config.get("mine-defaults"), "mine-defaults");
        if (!reader.problems.isEmpty() || defaults == null)
            throw new MineFormatException("config.yml", reader.problems);
        return defaults;
    }

    /**
     * Reads {@code holograms.yml}: {@code defaults:} (the look every hologram starts with) and {@code presets:} (looks
     * holograms can pick by name).
     *
     * @return these on top of {@code defaults} (from {@link #readDefaults})
     */
    public static MineDefaults readHolograms(String hologramsYaml, MineDefaults defaults) throws MineFormatException {
        Object root;
        try {
            root = new Yaml(new SafeConstructor(new LoaderOptions())).load(hologramsYaml);
        } catch (YAMLException e) {
            throw new MineFormatException("holograms.yml", List.of("invalid YAML: " + e.getMessage()));
        }
        if (root == null)
            return defaults.withHolograms(HologramTemplate.NONE, Map.of());
        MineReader reader = new MineReader();
        Map<String, Object> file = reader.map(root, "holograms.yml");
        if (file == null)
            throw new MineFormatException("holograms.yml", reader.problems);
        reader.checkKeys(file, "", Set.of("defaults", "presets"), false);
        HologramTemplate look = file.get("defaults") == null ? HologramTemplate.NONE
                : reader.hologramDefaults(file.get("defaults"), "defaults");
        Map<String, HologramTemplate> presets = file.get("presets") == null ? Map.of()
                : reader.presets(file.get("presets"), "presets");
        if (!reader.problems.isEmpty() || look == null)
            throw new MineFormatException("holograms.yml", reader.problems);
        return defaults.withHolograms(look, presets);
    }

    private static final Pattern LIBRARY_NAME = Pattern.compile("[a-z0-9_-]+");
    private static final Pattern PARAM_USE = Pattern.compile("<param\\.([A-Za-z0-9_-]+)>");

    /**
     * Reads {@code rules.yml}: named rules with parameters, called from mines with {@code rule{r=name}}.
     *
     * @return name → rule, in file order; empty for an empty file
     */
    public static Map<String, LibraryRule> readLibrary(String yaml) throws MineFormatException {
        Object root;
        try {
            root = new Yaml(new SafeConstructor(new LoaderOptions())).load(yaml);
        } catch (YAMLException e) {
            throw new MineFormatException("rules.yml", List.of("invalid YAML: " + e.getMessage()));
        }
        Map<String, LibraryRule> rules = new LinkedHashMap<>();
        if (root == null)
            return rules;
        MineReader reader = new MineReader();
        Map<String, Object> map = reader.map(root, "");
        if (map != null) {
            map.forEach((name, value) -> {
                LibraryRule rule = reader.libraryRule(name, value);
                if (rule != null)
                    rules.put(name, rule);
            });
        }
        if (!reader.problems.isEmpty())
            throw new MineFormatException("rules.yml", reader.problems);
        return rules;
    }

    private @Nullable LibraryRule libraryRule(String name, Object value) {
        if (!LIBRARY_NAME.matcher(name).matches()) {
            problem(name, "rule names may only use a-z, 0-9, _ and -");
            return null;
        }
        int before = problems.size();
        Map<String, @Nullable String> params = new LinkedHashMap<>();
        Object ruleValue = value;
        if (value instanceof Map<?, ?> m && m.containsKey("params")) {
            Object raw = m.get("params");
            if (raw instanceof List<?> list) {
                // [ amount, sound ]: all required
                for (Object param : list)
                    params.put(String.valueOf(param), null);
            } else if (raw instanceof Map<?, ?> defaults) {
                // { amount: 10, sound: ~ }: defaults, ~ means required
                defaults.forEach((param, def) -> params.put(String.valueOf(param),
                        def == null ? null : def instanceof Double d ? number(d) : String.valueOf(def)));
            } else {
                problem(name + ".params", "must be a list of names or a section of name: default");
            }
            for (String param : params.keySet()) {
                if (!LIBRARY_NAME.matcher(param).matches())
                    problem(name + ".params." + param, "parameter names may only use a-z, 0-9, _ and -");
                else if (List.of("r", "rule", "repeat", "every").contains(param))
                    problem(name + ".params." + param, "is taken by rule{...} itself");
            }
            Map<Object, Object> rest = new LinkedHashMap<>(m);
            rest.remove("params");
            ruleValue = rest;
        }
        if (ruleValue instanceof List<?>)
            ruleValue = Map.of("do", ruleValue); // just the actions
        if (ruleValue instanceof Map<?, ?> m && m.containsKey("match"))
            problem(name + ".match", "only works in mine files");
        Triggers.Rule rule = rule(ruleValue, name, "library");
        if (rule == null || problems.size() > before)
            return null;

        // <param.x> must be declared, so typos show up here
        List<String> lines = new ArrayList<>(rule.conditions());
        lines.addAll(rule.actions());
        lines.addAll(rule.elseActions());
        for (String line : lines) {
            Matcher used = PARAM_USE.matcher(line);
            while (used.find()) {
                String param = used.group(1).toLowerCase(Locale.ROOT);
                if (!params.containsKey(param))
                    problem(name, "uses <param." + param + "> but has no parameter '" + param + "'"
                            + (params.isEmpty() ? " (add params: [ " + param + " ])" : " (" + String.join(", ", params.keySet()) + ")"));
            }
        }
        return problems.size() > before ? null : new LibraryRule(name, params, rule);
    }

    private static String number(double d) {
        return d == Math.rint(d) ? Long.toString((long) d) : Double.toString(d);
    }

    private @Nullable MineDefaults defaults(Object value, String path) {
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        checkKeys(map, path, Set.of("settings", "drops"), true);
        Triggers triggers = triggers(map, path, Triggers.Level.MINE);
        MineSettings settings = map.containsKey("settings") ? settings(map.get("settings"), path + ".settings")
                : MineSettings.NONE;
        Drops drops = map.containsKey("drops") ? extraDrops(map.get("drops"), path + ".drops") : Drops.NONE;
        return settings == null || drops == null ? null : new MineDefaults(settings, triggers, drops);
    }

    // ---- Mine ----

    private @Nullable MineDefinition mine(Object root, @Nullable String fileName) {
        Map<String, Object> map = map(root, "");
        if (map == null)
            return null;
        checkKeys(map, "", MINE_KEYS, true);

        Integer version = integer(map, "format-version", "", null);
        if (version != null && version != MineDefinition.FORMAT_VERSION) {
            problem("format-version", version > MineDefinition.FORMAT_VERSION
                    ? "made by a newer CataMines (version " + version + ", this one reads "
                            + MineDefinition.FORMAT_VERSION + ")"
                    : "unsupported version " + version);
        }

        String name = string(map, "name", "", fileName);
        if (name != null && !NAME.matcher(name).matches())
            problem("name", "'" + name + "' may only contain letters, numbers, - and _");
        if (name != null && fileName != null && !name.equals(fileName))
            problem("name", "'" + name + "' doesn't match the file name '" + fileName + ".yml'");
        String displayName = string(map, "display-name", "", name);
        String icon = icon(map, "");

        Map<String, RegionDefinition> regions = namedMap(map, "regions", "", this::region);
        Map<String, Variant> variants = namedMap(map, "variants", "",
                (value, path) -> variant(value, path, regions));
        RollMode variantsRoll = rollMode(map, "variants-roll", "", RollMode.WEIGHTED);
        if (variantsRoll.count() == 0)
            problem("variants-roll", "a reset needs a variant, start the count at 1 or more");
        ResetConditions reset = map.containsKey("reset") ? reset(map.get("reset"), "reset") : ResetConditions.NONE;
        Triggers triggers = triggers(map, "", Triggers.Level.MINE);
        MineSettings settings = map.containsKey("settings") ? settings(map.get("settings"), "settings")
                : MineSettings.NONE;
        List<Hologram> holograms = map.containsKey("holograms") ? list(map, "holograms", "",
                (value, path) -> hologram(value, path, variants == null ? null : variants.keySet())) : List.of();
        Drops drops = map.containsKey("drops") ? extraDrops(map.get("drops"), "drops") : Drops.NONE;
        List<BlockEntry> blockSettings = map.containsKey("block-settings")
                ? list(map, "block-settings", "", (value, path) -> blockEntry(value, path, true)) : List.of();
        if (blockSettings != null)
            checkBlockSettings(blockSettings);

        if (name == null || displayName == null || regions == null || variants == null || reset == null
                || settings == null || holograms == null || drops == null || blockSettings == null)
            return null;
        return new MineDefinition(name, displayName, regions, variants, variantsRoll, reset, triggers, settings,
                icon, holograms, drops, blockSettings);
    }

    // ---- Settings ----

    private @Nullable MineSettings settings(Object value, String path) {
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        int before = problemCount();
        checkKeys(map, path, SETTINGS_KEYS, false);
        boolean failed = false;

        MineSettings.ResetTeleport resetTeleport = null;
        if (map.containsKey("reset-teleport")) {
            resetTeleport = choice(map, "reset-teleport", path, MineSettings.ResetTeleport.class, null);
            failed |= resetTeleport == null;
        }
        MineSettings.Position location = null;
        if (map.containsKey("reset-teleport-location"))
            location = position(map.get("reset-teleport-location"), path + ".reset-teleport-location");

        MineSettings.DropsTo dropsTo = null;
        if (map.containsKey("drops-to")) {
            dropsTo = choice(map, "drops-to", path, MineSettings.DropsTo.class, null);
            failed |= dropsTo == null;
        }

        Boolean warnings = optionalBool(map, "warnings", path);
        Boolean resetMessage = optionalBool(map, "reset-message", path);
        MineSettings.Countdown countdown = null;
        if (map.containsKey("countdown")) {
            countdown = choice(map, "countdown", path, MineSettings.Countdown.class, null);
            failed |= countdown == null;
        }
        // Older files: actionbar: true/false
        if (map.get("actionbar") instanceof Map<?, ?>) {
            problem(path + ".actionbar", "is now countdown: actionbar; the text goes in countdown-text and who "
                    + "sees it in countdown-to");
        } else if (map.containsKey("actionbar")) {
            if (map.containsKey("countdown"))
                problem(path + ".actionbar", "is the old name of countdown; keep only countdown");
            Boolean on = optionalBool(map, "actionbar", path);
            if (on != null && countdown == null)
                countdown = on ? MineSettings.Countdown.ACTIONBAR : MineSettings.Countdown.NONE;
        }
        List<Duration> warningTimes = null;
        if (map.containsKey("warning-times")) {
            warningTimes = durations(map.get("warning-times"), path + ".warning-times");
            failed |= warningTimes == null;
        }
        String messagesTo = map.containsKey("messages-to") ? targeter(map, "messages-to", path) : null;
        String countdownTo = map.containsKey("countdown-to") ? targeter(map, "countdown-to", path) : null;
        failed |= map.containsKey("messages-to") && messagesTo == null;
        failed |= map.containsKey("countdown-to") && countdownTo == null;
        // Older files: one distance for both
        if (map.containsKey("broadcast-distance")) {
            Double distance = number(map, "broadcast-distance", path, null);
            if (distance != null && distance < 0)
                problem(path + ".broadcast-distance", "must be 0 or more");
            failed |= distance == null;
            if (distance != null) {
                String near = MineSettings.near(distance);
                messagesTo = messagesTo == null ? near : messagesTo;
                countdownTo = countdownTo == null ? near : countdownTo;
            }
        }
        String warningText = map.containsKey("warning-text") ? string(map, "warning-text", path, null) : null;
        String resetText = map.containsKey("reset-text") ? string(map, "reset-text", path, null) : null;
        String countdownText = map.containsKey("countdown-text") ? string(map, "countdown-text", path, null) : null;
        if (map.containsKey("actionbar-text")) {
            if (map.containsKey("countdown-text"))
                problem(path + ".actionbar-text", "is the old name of countdown-text; keep only countdown-text");
            else
                countdownText = string(map, "actionbar-text", path, null);
        }

        MineSettings.BarColor bossbarColor = null;
        if (map.containsKey("bossbar-color")) {
            bossbarColor = choice(map, "bossbar-color", path, MineSettings.BarColor.class, null);
            failed |= bossbarColor == null;
        }
        MineSettings.BarStyle bossbarStyle = null;
        if (map.containsKey("bossbar-style")) {
            bossbarStyle = choice(map, "bossbar-style", path, MineSettings.BarStyle.class, null);
            failed |= bossbarStyle == null;
        }

        List<String> breakRequires = null;
        if (map.containsKey("break-requires")) {
            breakRequires = map.get("break-requires") instanceof List<?> l && l.isEmpty() ? List.of()
                    : lines(map.get("break-requires"), path + ".break-requires");
            failed |= breakRequires == null;
        }
        String breakDenied = map.containsKey("break-denied") ? string(map, "break-denied", path, null) : null;
        MineSettings.DeniedDisplay breakDeniedDisplay = null;
        if (map.containsKey("break-denied-display")) {
            breakDeniedDisplay = choice(map, "break-denied-display", path, MineSettings.DeniedDisplay.class, null);
            failed |= breakDeniedDisplay == null;
        }
        Duration breakDeniedCooldown = null;
        if (map.containsKey("break-denied-cooldown")) {
            breakDeniedCooldown = cooldownOrNone(map.get("break-denied-cooldown"), path + ".break-denied-cooldown");
            failed |= breakDeniedCooldown == null;
        }
        MineSettings.HitDisplay hitDisplay = null;
        if (map.containsKey("hit-display")) {
            hitDisplay = choice(map, "hit-display", path, MineSettings.HitDisplay.class, null);
            failed |= hitDisplay == null;
        }
        String hitText = map.containsKey("hit-text") ? string(map, "hit-text", path, null) : null;
        Xp xp = map.containsKey("xp") ? xp(map, path) : null;
        failed |= map.containsKey("xp") && xp == null;
        String dropMultiplier = map.containsKey("drop-multiplier")
                ? string(map, "drop-multiplier", path, null) : null;
        if (dropMultiplier != null && dropMultiplier.isBlank())
            problem(path + ".drop-multiplier", "is empty");
        MineSettings.FullInventory fullInventory = null;
        if (map.containsKey("full-inventory")) {
            fullInventory = choice(map, "full-inventory", path, MineSettings.FullInventory.class, null);
            failed |= fullInventory == null;
        }
        String fullInventoryText = map.containsKey("full-inventory-text")
                ? string(map, "full-inventory-text", path, null) : null;
        Double hitRange = map.containsKey("hit-range") ? number(map, "hit-range", path, null) : null;
        if (hitRange != null && (hitRange < 1 || hitRange > 64)) {
            problem(path + ".hit-range", "must be 1 to 64 (blocks)");
            hitRange = null;
        }
        Double glowRange = map.containsKey("glow-range") ? number(map, "glow-range", path, null) : null;
        if (glowRange != null && (glowRange < 1 || glowRange > 256)) {
            problem(path + ".glow-range", "must be 1 to 256 (blocks)");
            glowRange = null;
        }
        Boolean glowInMine = optionalBool(map, "glow-in-mine", path);
        Integer glowLimit = map.containsKey("glow-limit")
                ? wholeRange(map, "glow-limit", path, 1, MineSettings.MAX_GLOW_LIMIT) : null;
        MineSettings.ResetStyle resetStyle = null;
        if (map.containsKey("reset-style")) {
            resetStyle = choice(map, "reset-style", path, MineSettings.ResetStyle.class, null);
            failed |= resetStyle == null;
        }
        Duration resetTime = null;
        if (map.containsKey("reset-time")) {
            List<Duration> time = durations(map.get("reset-time"), path + ".reset-time");
            if (time != null && time.size() == 1 && time.getFirst().toSeconds() <= 600)
                resetTime = time.getFirst();
            else if (time != null)
                problem(path + ".reset-time", "must be one duration up to 10m, like 3s");
            failed |= resetTime == null;
        }
        Regenerate regenerate = regenerate(map, path);
        failed |= map.containsKey("regenerate") && regenerate == null;
        Regenerate.Block regenerateBlock = regenerateBlock(map, path);
        failed |= map.containsKey("regenerate-block") && regenerateBlock == null;
        String regeneratePlaceholder = placeholder(map, path);
        Boolean defaultDrops = optionalBool(map, "default-drops", path);

        if (failed || problemCount() > before)
            return null;
        return new MineSettings(resetTeleport, location, dropsTo, breakRequires, breakDenied, breakDeniedDisplay,
                breakDeniedCooldown, warnings, warningTimes,
                resetMessage, countdown, messagesTo, countdownTo, warningText, resetText, countdownText, bossbarColor,
                bossbarStyle, hitDisplay, hitText, hitRange, xp, dropMultiplier, fullInventory, fullInventoryText, glowRange, glowInMine, glowLimit, resetStyle, resetTime,
                regenerate, regenerateBlock, regeneratePlaceholder, defaultDrops);
    }

    /** {@code regenerate-placeholder:} a block, or none. Only checked for being there: WorldEdit reads it later. */
    private @Nullable String placeholder(Map<String, Object> map, String path) {
        if (!map.containsKey("regenerate-placeholder"))
            return null;
        String value = string(map, "regenerate-placeholder", path, null);
        if (value != null && value.isBlank()) {
            problem(path + ".regenerate-placeholder", "is empty (use none for no placeholder)");
            return null;
        }
        return value == null ? null : value.trim();
    }

    /** {@code regenerate:} none, instant or a time; null if it's not there or wrong (a problem then). */
    private @Nullable Regenerate regenerate(Map<String, Object> map, String path) {
        if (!map.containsKey("regenerate"))
            return null;
        Object raw = map.get("regenerate");
        Regenerate value = raw == null ? null : Regenerate.parse(String.valueOf(raw));
        if (value == null)
            problem(path + ".regenerate", "must be none, instant or a time like 5s");
        return value;
    }

    private Regenerate.@Nullable Block regenerateBlock(Map<String, Object> map, String path) {
        return map.containsKey("regenerate-block")
                ? choice(map, "regenerate-block", path, Regenerate.Block.class, null) : null;
    }

    /** A block entry's {@code glow}, with its own {@code glow-range} and {@code glow-in-mine}. */
    private @Nullable BlockEntry.Glow blockGlow(Map<String, Object> map, String path) {
        String color = effect(map, "glow", path, true);
        Double range = map.containsKey("glow-range") ? number(map, "glow-range", path, null) : null;
        if (range != null && (range < 1 || range > 256)) {
            problem(path + ".glow-range", "must be 1 to 256 (blocks)");
            range = null;
        }
        Boolean inMine = optionalBool(map, "glow-in-mine", path);
        if (color == null) {
            for (String key : List.of("glow-range", "glow-in-mine")) {
                if (map.containsKey(key))
                    problem(path + "." + key, "only works with glow");
            }
            return null;
        }
        return new BlockEntry.Glow(color, range, inMine);
    }

    /** {@code xp:} vanilla, a number or a range; null (with a problem) if it's none of them. */
    private @Nullable Xp xp(Map<String, Object> map, String path) {
        try {
            return Xp.parse(String.valueOf(map.get("xp")));
        } catch (IllegalArgumentException e) {
            problem(path + ".xp", e.getMessage());
            return null;
        }
    }

    private @Nullable VeinSize vein(Map<String, Object> map, String path) {
        try {
            return VeinSize.parse(String.valueOf(map.get("vein")));
        } catch (IllegalArgumentException e) {
            problem(path + ".vein", e.getMessage());
            return null;
        }
    }

    /** null if not set; reports values that aren't true/false. */
    private @Nullable Boolean optionalBool(Map<String, Object> map, String key, String path) {
        if (!map.containsKey(key))
            return null;
        if (map.get(key) instanceof Boolean b)
            return b;
        if (!(map.get(key) instanceof Map<?, ?>))
            problem(join(path, key), "must be true or false");
        return null;
    }

    private int problemCount() {
        return problems.size();
    }

    /** The keys of a hologram's look (a hologram, or the defaults or a preset of holograms.yml). */
    private static final List<String> TEMPLATE_KEYS = concat(List.of("lines", "facing", "yaw", "pitch", "view-range",
            "spacing", "float", "float-time", "spin"), HologramStyle.KEYS);
    private static final Set<String> HOLOGRAM_KEYS = Set.copyOf(concat(List.of("world", "x", "y", "z", "preset", "show",
            "hide"), TEMPLATE_KEYS));
    private static final Set<String> TEXT_LINE_KEYS = Set.copyOf(concat(List.of("text", "frames", "frame-time"),
            HologramStyle.KEYS));
    private static final Set<String> ITEM_LINE_KEYS = Set.of("item", "block", "size", "spin", "glow", "brightness");
    private static final Set<String> WHEN_KEYS = Set.of("now", "next");
    private static final Pattern PRESET_NAME = Pattern.compile("[a-z0-9_-]+");

    private static List<String> concat(List<String> a, List<String> b) {
        List<String> all = new ArrayList<>(a);
        all.addAll(b);
        return all;
    }

    /**
     * {@code { world: w, x: 1.5, y: 70, z: 1.5 }} with an optional {@code preset}, {@code show}, {@code hide} and
     * look keys. What it doesn't set comes from its preset, then the defaults of holograms.yml, then the language
     * file's lines.
     */
    private @Nullable Hologram hologram(Object value, String path, @Nullable Set<String> variants) {
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        checkKeys(map, path, HOLOGRAM_KEYS, false);
        int before = problemCount();
        String world = string(map, "world", path, null);
        Double x = number(map, "x", path, null);
        Double y = number(map, "y", path, null);
        Double z = number(map, "z", path, null);
        String preset = null;
        if (map.containsKey("preset")) {
            preset = String.valueOf(map.get("preset")).trim().toLowerCase(Locale.ROOT);
            if (!PRESET_NAME.matcher(preset).matches())
                problem(path + ".preset", "must be a preset's name (letters, digits, - and _)");
        }
        HologramTemplate own = template(map, path);
        Hologram.When when = when(map, path, variants);
        if (problemCount() > before || world == null || x == null || y == null || z == null || own == null
                || when == null)
            return null;
        return new Hologram(world, x, y, z, preset, own, when);
    }

    /**
     * {@code show:} and {@code hide:} of a hologram: {@code now:} and {@code next:}, each a variant or a list of them.
     */
    private Hologram.@Nullable When when(Map<String, Object> map, String path, @Nullable Set<String> variants) {
        List<String> showNow = List.of(), showNext = List.of(), hideNow = List.of(), hideNext = List.of();
        int before = problemCount();
        for (String key : List.of("show", "hide")) {
            if (!map.containsKey(key))
                continue;
            String at = join(path, key);
            Map<String, Object> lists = map(map.get(key), at);
            if (lists == null)
                continue;
            checkKeys(lists, at, WHEN_KEYS, false);
            if (lists.isEmpty())
                problem(at, "needs now: or next: (a variant or a list of them)");
            List<String> now = lists.containsKey("now") ? variantNames(lists.get("now"), at + ".now", variants)
                    : List.of();
            List<String> next = lists.containsKey("next") ? variantNames(lists.get("next"), at + ".next", variants)
                    : List.of();
            if (now == null || next == null)
                continue;
            if (key.equals("show")) {
                showNow = now;
                showNext = next;
            } else {
                hideNow = now;
                hideNext = next;
            }
        }
        return problemCount() > before ? null : new Hologram.When(showNow, showNext, hideNow, hideNext);
    }

    private @Nullable List<String> variantNames(Object value, String path, @Nullable Set<String> variants) {
        List<String> names = lines(value, path);
        if (names == null)
            return null;
        names = names.stream().map(String::trim).distinct().toList();
        for (String name : names) {
            if (variants != null && !variants.contains(name))
                problem(path, "unknown variant '" + name + "' (variants: " + String.join(", ", variants) + ")");
        }
        return names;
    }

    /** {@code presets:} of holograms.yml: name → look. */
    private Map<String, HologramTemplate> presets(Object value, String path) {
        Map<String, Object> map = map(value, path);
        Map<String, HologramTemplate> presets = new LinkedHashMap<>();
        if (map == null)
            return presets;
        map.forEach((name, raw) -> {
            String key = join(path, name);
            if (!PRESET_NAME.matcher(name).matches()) {
                problem(key, "isn't a valid name (lowercase letters, digits, - and _)");
                return;
            }
            Map<String, Object> preset = map(raw, key);
            if (preset == null)
                return;
            checkKeys(preset, key, Set.copyOf(TEMPLATE_KEYS), false);
            HologramTemplate template = template(preset, key);
            if (template != null)
                presets.put(name, template);
        });
        return presets;
    }

    /** {@code defaults:} of holograms.yml. */
    private @Nullable HologramTemplate hologramDefaults(Object value, String path) {
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        checkKeys(map, path, Set.copyOf(TEMPLATE_KEYS), false);
        return template(map, path);
    }

    /** The look keys of a map (unset ones stay null). */
    private @Nullable HologramTemplate template(Map<String, Object> map, String path) {
        int before = problemCount();
        List<HologramLine> lines = List.of();
        if (map.containsKey("lines") && map.get("lines") != null) {
            Object raw = map.get("lines");
            lines = raw instanceof String s ? List.of(HologramLine.Text.of(s))
                    : list(raw, path + ".lines", this::hologramLine);
        }
        HologramStyle style = hologramStyle(map, path);
        HologramTemplate.Facing facing = null;
        if (map.containsKey("facing")) {
            facing = HologramTemplate.Facing.parse(String.valueOf(map.get("facing")));
            if (facing == null)
                problem(path + ".facing", "must be player, vertical, horizontal or fixed");
        }
        Double yaw = map.containsKey("yaw") ? number(map, "yaw", path, null) : null;
        Double pitch = map.containsKey("pitch") ? range(map, "pitch", path, -90, 90, "degrees") : null;
        Double viewRange = map.containsKey("view-range") ? range(map, "view-range", path, 1, 512, "blocks") : null;
        Double spacing = map.containsKey("spacing") ? range(map, "spacing", path, -1, 2, "blocks") : null;
        Double floatHeight = map.containsKey("float") ? range(map, "float", path, 0, 5, "blocks") : null;
        Integer floatTicks = map.containsKey("float-time") ? ticks(map, "float-time", path, 10) : null;
        Integer spin = null;
        if (map.containsKey("spin")) {
            Object raw = map.get("spin");
            spin = raw instanceof Boolean b && !b || "off".equalsIgnoreCase(String.valueOf(raw))
                    || "none".equalsIgnoreCase(String.valueOf(raw)) ? Integer.valueOf(0) : ticks(map, "spin", path, 10);
        }
        if (problemCount() > before || lines == null || style == null)
            return null;
        return new HologramTemplate(lines, style, facing, yaw == null ? null : yaw.floatValue(),
                pitch == null ? null : pitch.floatValue(), viewRange, spacing, floatHeight, floatTicks, spin);
    }

    /** A line: a string, {@code { text|frames, style... }} or {@code { item|block, size, spin, glow }}. */
    private @Nullable HologramLine hologramLine(Object value, String path) {
        if (value instanceof String || value instanceof Number || value instanceof Boolean)
            return HologramLine.Text.of(String.valueOf(value));
        if (value == null)
            return HologramLine.Text.of("");
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        int before = problemCount();
        if (map.containsKey("item") || map.containsKey("block")) {
            checkKeys(map, path, ITEM_LINE_KEYS, false);
            boolean block = map.containsKey("block");
            if (block && map.containsKey("item")) {
                problem(path, "has both item and block (one of them)");
                return null;
            }
            String id = string(map, block ? "block" : "item", path, null);
            if (id != null && id.isBlank())
                problem(path + (block ? ".block" : ".item"), "is empty");
            if (block && id != null && id.contains("{"))
                problem(path + ".block", "can't have NBT (use item: for a player head)");
            Double size = map.containsKey("size") ? range(map, "size", path, HologramStyle.MIN_SIZE,
                    HologramStyle.MAX_SIZE, "") : Double.valueOf(1);
            Integer spin = map.containsKey("spin") ? ticks(map, "spin", path, 10) : null;
            String glow = map.containsKey("glow") ? color(map, "glow", path) : null;
            Integer brightness = map.containsKey("brightness") ? wholeRange(map, "brightness", path, 0, 15) : null;
            if (problemCount() > before || id == null || size == null)
                return null;
            return new HologramLine.Item(id, block, size, spin, glow, brightness);
        }
        checkKeys(map, path, TEXT_LINE_KEYS, false);
        List<String> frames;
        if (map.containsKey("frames")) {
            if (map.containsKey("text")) {
                problem(path, "has both text and frames (one of them)");
                return null;
            }
            frames = list(map.get("frames"), path + ".frames", (v, p) -> v == null ? "" : String.valueOf(v));
            if (frames != null && frames.isEmpty()) {
                problem(path + ".frames", "is empty");
                frames = null;
            }
        } else if (map.containsKey("text")) {
            Object text = map.get("text");
            frames = List.of(text == null ? "" : String.valueOf(text));
        } else {
            problem(path, "needs text, frames, item or block");
            return null;
        }
        Integer frameTicks = map.containsKey("frame-time") ? ticks(map, "frame-time", path, 10) : null;
        HologramStyle style = hologramStyle(map, path);
        if (problemCount() > before || frames == null || style == null)
            return null;
        return new HologramLine.Text(frames, frameTicks, style);
    }

    /** The style keys of a hologram or a text line. */
    private @Nullable HologramStyle hologramStyle(Map<String, Object> map, String path) {
        int before = problemCount();
        Double size = map.containsKey("size") ? range(map, "size", path, HologramStyle.MIN_SIZE,
                HologramStyle.MAX_SIZE, "") : null;
        Boolean shadow = optionalBool(map, "shadow", path);
        String outline = null;
        if (map.containsKey("outline")) {
            outline = String.valueOf(map.get("outline")).trim();
            if (!outline.equalsIgnoreCase("none") && !HologramStyle.isColor(outline))
                problem(path + ".outline", "must be none, a color name like black or gold, or #rrggbb");
        }
        Integer outlineWidth = map.containsKey("outline-width") ? wholeRange(map, "outline-width", path, 1, 3) : null;
        String background = null;
        if (map.containsKey("background")) {
            background = String.valueOf(map.get("background")).trim();
            if (!HologramStyle.isBackground(background))
                problem(path + ".background", "must be default, none, #rrggbb or #aarrggbb");
        }
        Integer opacity = map.containsKey("opacity") ? wholeRange(map, "opacity", path, 10, 100) : null;
        Integer brightness = map.containsKey("brightness") ? wholeRange(map, "brightness", path, 0, 15) : null;
        Boolean seeThrough = optionalBool(map, "see-through", path);
        String align = null;
        if (map.containsKey("align")) {
            align = String.valueOf(map.get("align")).trim().toLowerCase(Locale.ROOT);
            if (!HologramStyle.ALIGNS.contains(align))
                problem(path + ".align", "must be left, center or right");
        }
        Integer lineWidth = map.containsKey("line-width") ? wholeRange(map, "line-width", path, 10, 1000) : null;
        if (problemCount() > before)
            return null;
        return new HologramStyle(size, shadow, outline, outlineWidth, background, opacity, brightness, seeThrough,
                align, lineWidth);
    }

    /** A number from min to max. */
    private @Nullable Double range(Map<String, Object> map, String key, String path, double min, double max,
            String unit) {
        Double value = number(map, key, path, null);
        if (value != null && (value < min || value > max)) {
            problem(join(path, key), "must be " + plain(min) + " to " + plain(max)
                    + (unit.isEmpty() ? "" : " (" + unit + ")"));
            return null;
        }
        return value;
    }

    private static String plain(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    /** A whole number from min to max. */
    private @Nullable Integer wholeRange(Map<String, Object> map, String key, String path, int min, int max) {
        Integer value = integer(map, key, path, null);
        if (value != null && (value < min || value > max)) {
            problem(join(path, key), "must be " + min + " to " + max);
            return null;
        }
        return value;
    }

    /** A time like {@code 3s}, {@code 1.5s} or {@code 40} (ticks), at least {@code min} ticks. */
    private @Nullable Integer ticks(Map<String, Object> map, String key, String path, int min) {
        OptionalLong ticks = Ticks.parse(String.valueOf(map.get(key)));
        if (ticks.isEmpty() || ticks.getAsLong() < min || ticks.getAsLong() > 72000 * 24) {
            problem(join(path, key), "must be a time like 3s, 1.5s or 1m (at least " + min / 20.0 + "s)");
            return null;
        }
        return (int) ticks.getAsLong();
    }

    /** A chat color name or {@code #rrggbb}. */
    private @Nullable String color(Map<String, Object> map, String key, String path) {
        String value = String.valueOf(map.get(key)).trim();
        if (!HologramStyle.isColor(value)) {
            problem(join(path, key), "must be a color name like gold or aqua, or #rrggbb");
            return null;
        }
        return value;
    }

    private @Nullable MineSettings.Position position(Object value, String path) {
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        checkKeys(map, path, Set.of("world", "x", "y", "z", "yaw", "pitch"), false);
        String world = string(map, "world", path, null);
        Double x = number(map, "x", path, null);
        Double y = number(map, "y", path, null);
        Double z = number(map, "z", path, null);
        Double yaw = number(map, "yaw", path, 0.0);
        Double pitch = number(map, "pitch", path, 0.0);
        if (world == null || x == null || y == null || z == null || yaw == null || pitch == null)
            return null;
        return new MineSettings.Position(world, x, y, z, yaw.floatValue(), pitch.floatValue());
    }

    /** An enum value written in lowercase with dashes, like {@code reset-teleport: top}. */
    private <E extends Enum<E>> @Nullable E choice(Map<String, Object> map, String key, String path, Class<E> type,
            E def) {
        if (!map.containsKey(key))
            return def;
        String raw = String.valueOf(map.get(key));
        for (E value : type.getEnumConstants()) {
            if (value.name().replace('_', '-').equalsIgnoreCase(raw.replace('_', '-')))
                return value;
        }
        List<String> names = Arrays.stream(type.getEnumConstants())
                .map(e -> e.name().toLowerCase(Locale.ROOT).replace('_', '-')).toList();
        problem(join(path, key), "'" + raw + "' isn't one of " + String.join(", ", names));
        return null;
    }

    // ---- Regions ----

    private @Nullable RegionDefinition region(Object value, String path) {
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        String type = string(map, "type", path, null);
        String world = string(map, "world", path, null);
        if (type == null || world == null)
            return null;

        return switch (type) {
            case "cuboid" -> {
                checkKeys(map, path, Set.of("type", "world", "min", "max"), false);
                Vec3 min = vec3(map, "min", path);
                Vec3 max = vec3(map, "max", path);
                yield min == null || max == null ? null : new RegionDefinition.Cuboid(world, min, max);
            }
            case "poly2d" -> {
                checkKeys(map, path, Set.of("type", "world", "points", "min-y", "max-y"), false);
                List<Vec2> points = list(map, "points", path, this::vec2);
                Integer minY = integer(map, "min-y", path, null);
                Integer maxY = integer(map, "max-y", path, null);
                if (points != null && points.size() < 3)
                    problem(path + ".points", "needs at least 3 points");
                yield points == null || minY == null || maxY == null ? null
                        : new RegionDefinition.Poly2d(world, points, minY, maxY);
            }
            case "ellipsoid" -> {
                checkKeys(map, path, Set.of("type", "world", "center", "radius", "min-y", "max-y"), false);
                Vec3 center = vec3(map, "center", path);
                List<Double> r = numbers(map, "radius", path, 3);
                // Optional: cut off below min-y / above max-y
                Integer minY = map.containsKey("min-y") ? integer(map, "min-y", path, null) : null;
                Integer maxY = map.containsKey("max-y") ? integer(map, "max-y", path, null) : null;
                if (center == null || r == null || (map.containsKey("min-y") && minY == null)
                        || (map.containsKey("max-y") && maxY == null))
                    yield null;
                RegionDefinition.Ellipsoid ellipsoid = new RegionDefinition.Ellipsoid(world, center,
                        new Radius3(r.get(0), r.get(1), r.get(2)), minY, maxY);
                if (minY != null && maxY != null && minY > maxY)
                    problem(path + ".min-y", "is above max-y");
                else if (ellipsoid.lowestY() > ellipsoid.highestY())
                    problem(path, "min-y/max-y cut away the whole ellipsoid (it goes from y "
                            + (int) Math.floor(center.y() - r.get(1)) + " to " + (int) Math.ceil(center.y() + r.get(1)) + ")");
                yield ellipsoid;
            }
            case "cylinder" -> {
                checkKeys(map, path, Set.of("type", "world", "center", "radius", "min-y", "max-y"), false);
                Vec3 center = vec3(map, "center", path);
                List<Double> r = numbers(map, "radius", path, 2);
                Integer minY = integer(map, "min-y", path, null);
                Integer maxY = integer(map, "max-y", path, null);
                yield center == null || r == null || minY == null || maxY == null ? null
                        : new RegionDefinition.Cylinder(world, center, new Radius2(r.get(0), r.get(1)), minY, maxY);
            }
            case "convex" -> {
                checkKeys(map, path, Set.of("type", "world", "points"), false);
                List<Vec3> points = list(map, "points", path, this::vec3);
                if (points != null && points.size() < 4)
                    problem(path + ".points", "needs at least 4 points");
                yield points == null ? null : new RegionDefinition.Convex(world, points);
            }
            case "schematic" -> {
                checkKeys(map, path, Set.of("type", "world", "file", "origin", "rotate"), false);
                String file = string(map, "file", path, null);
                Vec3 origin = vec3(map, "origin", path);
                Integer rotate = integer(map, "rotate", path, 0);
                if (rotate != null && rotate % 90 != 0)
                    problem(path + ".rotate", "must be 0, 90, 180 or 270");
                yield file == null || origin == null || rotate == null ? null
                        : new RegionDefinition.Schematic(world, file, origin, Math.floorMod(rotate, 360));
            }
            default -> {
                problem(path + ".type", "unknown region type '" + type
                        + "' (cuboid, poly2d, ellipsoid, cylinder, convex, schematic)");
                yield null;
            }
        };
    }

    // ---- Variants and steps ----

    private @Nullable Variant variant(Object value, String path,
            @Nullable Map<String, RegionDefinition> regions) {
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        checkKeys(map, path, VARIANT_KEYS, true);

        Double weight = number(map, "weight", path, Variant.DEFAULT_WEIGHT);
        if (weight != null && weight <= 0)
            problem(path + ".weight", "must be greater than 0");
        List<Step> steps = list(map, "steps", path, (v, p) -> step(v, p, regions));
        // May be empty: such a variant places nothing (e.g. a reset that leaves the mine as it is)
        RollMode stepsRoll = rollMode(map, "steps-roll", path, RollMode.ALL);
        Triggers triggers = triggers(map, path, Triggers.Level.VARIANT);

        String icon = icon(map, path);

        return weight == null || steps == null ? null : new Variant(weight, steps, stepsRoll, triggers, icon);
    }

    /**
     * {@code icon:} an item in /give syntax or {@code @library-item}. The menus check it and fall back to the
     * automatic icon if it doesn't work.
     */
    private @Nullable String icon(Map<String, Object> map, String path) {
        if (!map.containsKey("icon"))
            return null;
        String icon = string(map, "icon", path, null);
        if (icon != null && icon.isBlank()) {
            problem(join(path, "icon"), "is empty; leave it out for the automatic icon");
            return null;
        }
        return icon == null ? null : icon.trim();
    }

    private @Nullable Step step(Object value, String path, @Nullable Map<String, RegionDefinition> regions) {
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        checkKeys(map, path, STEP_KEYS, true);

        String regionName = string(map, "fill", path, null);
        RegionDefinition region = null;
        if (regionName != null && regions != null) {
            region = regions.get(regionName);
            if (region == null)
                problem(path + ".fill", "unknown region '" + regionName + "' (regions: "
                        + String.join(", ", regions.keySet()) + ")");
        }

        Double chance = number(map, "chance", path, Step.DEFAULT_CHANCE);
        if (chance != null && (chance < 0 || chance > 100))
            problem(path + ".chance", "must be between 0 and 100");

        boolean hasBlocks = map.containsKey("blocks");
        boolean hasPattern = map.containsKey("pattern");
        Step.Content content = null;
        if (region instanceof RegionDefinition.Schematic && !hasBlocks && !hasPattern) {
            // Pastes the schematic as it is; with blocks or a pattern it fills the schematic's shape instead
            content = new Step.Schematic();
        } else if (hasBlocks == hasPattern) {
            problem(path, hasBlocks ? "has both blocks and pattern, use one" : "needs blocks or pattern");
        } else if (hasBlocks) {
            // May be empty: a freshly created mine has no blocks yet. Such a step places nothing.
            List<BlockEntry> entries = list(map, "blocks", path, (v, p) -> blockEntry(v, p, false));
            content = entries == null ? null : new Step.Blocks(entries);
        } else {
            String pattern = string(map, "pattern", path, null);
            if (pattern != null) {
                if (pattern.isBlank())
                    problem(path + ".pattern", "is empty");
                Optional<List<BlockEntry>> asBlocks = PercentPattern.toBlocks(pattern);
                content = asBlocks.<Step.Content>map(Step.Blocks::new).orElse(new Step.Pattern(pattern));
            }
        }

        // replace is what early v3 builds wrote; it's read as refill and saved as that
        String refillKey = map.containsKey("refill") || !map.containsKey("replace") ? "refill" : "replace";
        if (map.containsKey("refill") && map.containsKey("replace"))
            problem(path + ".replace", "use only refill (replace is its old name)");
        Step.Refill replace = choice(map, refillKey, path, Step.Refill.class, Step.Refill.ALL);
        if (replace == Step.Refill.AIR && content instanceof Step.Schematic)
            problem(path + "." + refillKey, "schematic steps always paste the whole schematic");

        Triggers triggers = triggers(map, path, Triggers.Level.STEP);
        Regenerate regenerate = regenerate(map, path);
        Regenerate.Block regenerateBlock = regenerateBlock(map, path);
        String regeneratePlaceholder = placeholder(map, path);
        if (regionName == null || chance == null || content == null || replace == null
                || map.containsKey("regenerate") && regenerate == null
                || map.containsKey("regenerate-block") && regenerateBlock == null)
            return null;
        return new Step(regionName, content, chance, replace, triggers, regenerate, regenerateBlock,
                regeneratePlaceholder);
    }

    /** @param setting an entry of {@code block-settings:} (no weight) instead of a step's {@code blocks:} */
    private @Nullable BlockEntry blockEntry(Object value, String path, boolean setting) {
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        checkKeys(map, path, setting ? BLOCK_SETTING_KEYS : BLOCK_KEYS, true);
        String block = string(map, "block", path, null);
        if (block != null && block.isBlank())
            problem(path + ".block", "is empty");
        // chance is what early v3 builds wrote; it's read as weight and saved as that
        String weightKey = map.containsKey("weight") || !map.containsKey("chance") ? "weight" : "chance";
        if (map.containsKey("weight") && map.containsKey("chance"))
            problem(path + ".chance", "use only weight (chance is its old name)");
        Double weight = setting ? Double.valueOf(1) : number(map, weightKey, path, null);
        if (weight != null && weight <= 0)
            problem(path + "." + weightKey, "must be greater than 0");
        Triggers triggers = triggers(map, path, Triggers.Level.BLOCK);
        Drops drops = map.containsKey("drops") ? drops(map.get("drops"), path + ".drops") : Drops.NONE;
        BlockEntry.MatchBy matchBy = choice(map, "match-by", path, BlockEntry.MatchBy.class, BlockEntry.MatchBy.TYPE);
        Double hardness = number(map, "hardness", path, BlockEntry.DEFAULT_HARDNESS);
        if (hardness != null && (hardness < 0.01 || hardness > 1000)) {
            problem(path + ".hardness", "must be between 0.01 and 1000 (1 = normal, 2 = twice as long)");
            hardness = null;
        }
        Integer hits = integer(map, "hits", path, BlockEntry.DEFAULT_HITS);
        if (hits != null && (hits < 1 || hits > 10000)) {
            problem(path + ".hits", "must be between 1 and 10000");
            hits = null;
        }
        if (hits != null && hits == 1 && !triggers.get("hit").isEmpty())
            problem(path + ".on-hit", "only runs for blocks with hits: 2 or more (the last hit is on-break)");
        Xp xp = map.containsKey("xp") ? xp(map, path) : null;
        BlockEntry.Glow glow = blockGlow(map, path);
        VeinSize vein = map.containsKey("vein") ? vein(map, path) : null;
        if (map.containsKey("xp") && xp == null || map.containsKey("vein") && vein == null)
            return null;
        return block == null || weight == null || drops == null || matchBy == null || hardness == null || hits == null
                ? null : new BlockEntry(block, weight, triggers, drops, matchBy, hardness, hits, xp, glow, vein);
    }

    /** The same block can only have one entry in {@code block-settings:}. */
    private void checkBlockSettings(List<BlockEntry> settings) {
        for (int i = 0; i < settings.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (settings.get(j).block().equalsIgnoreCase(settings.get(i).block())) {
                    problem("block-settings[" + i + "].block", "'" + settings.get(i).block()
                            + "' is already in block-settings (block-settings[" + j + "])");
                    break;
                }
            }
        }
    }

    /**
     * {@code drops: [items]} replaces the vanilla drops; {@code drops: {replace: false, roll: weighted, items: [...]}}
     * can keep them and pick items by weight.
     */
    private @Nullable Drops drops(Object value, String path) {
        if (value instanceof List<?>) {
            List<Drops.Item> items = list(value, path, this::dropItem);
            return items == null ? null : new Drops(true, items);
        }
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        checkKeys(map, path, DROPS_KEYS, false);
        Boolean replace = bool(map, "replace", path, true);
        RollMode roll = rollMode(map, "roll", path, RollMode.EACH);
        if (roll.kind() != RollMode.Kind.EACH && roll.kind() != RollMode.Kind.WEIGHTED)
            problem(path + ".roll", "drops can only roll each or weighted");
        List<Drops.Item> items = map.containsKey("items") ? list(map, "items", path, this::dropItem) : List.of();
        checkPity(roll, items, path);
        Double chance = listChance(map, path);
        return replace == null || items == null || chance == null ? null : new Drops(replace, roll, items, chance);
    }

    /**
     * Drops that come on top of a block's own: a mine's {@code drops:}, {@code mine-defaults.drops} and the tables
     * of {@code drop-tables.yml}. {@code [items]} or {@code {roll: weighted, items: [...]}}; they never replace the
     * vanilla drops.
     */
    private @Nullable Drops extraDrops(Object value, String path) {
        if (value instanceof List<?>) {
            List<Drops.Item> items = list(value, path, this::dropItem);
            return items == null ? null : new Drops(false, items);
        }
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        if (map.containsKey("replace"))
            problem(path + ".replace", "only a block's own drops can replace its vanilla drops");
        checkKeys(map, path, DROPS_KEYS, false);
        RollMode roll = rollMode(map, "roll", path, RollMode.EACH);
        if (roll.kind() != RollMode.Kind.EACH && roll.kind() != RollMode.Kind.WEIGHTED)
            problem(path + ".roll", "drops can only roll each or weighted");
        List<Drops.Item> items = map.containsKey("items") ? list(map, "items", path, this::dropItem) : List.of();
        checkPity(roll, items, path);
        Double chance = listChance(map, path);
        return items == null || chance == null ? null : new Drops(false, roll, items, chance);
    }

    /** A drop list's {@code chance}: how often it rolls at all. */
    private @Nullable Double listChance(Map<String, Object> map, String path) {
        Double chance = number(map, "chance", path, Drops.DEFAULT_CHANCE);
        if (chance != null && (chance <= 0 || chance > 100)) {
            problem(path + ".chance", "must be more than 0 and up to 100");
            return null;
        }
        return chance;
    }

    /** Pity guarantees an item that rolls on its own; a weighted pick always gives something. */
    private void checkPity(RollMode roll, @Nullable List<Drops.Item> items, String path) {
        if (items == null || roll.kind() != RollMode.Kind.WEIGHTED)
            return;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).pity() > 0)
                problem(path + ".items[" + i + "].pity",
                        "only works when the items roll each (a weighted pick always drops one)");
        }
    }

    /**
     * Reads {@code drop-tables.yml}: named drop lists that drops use with {@code table: name}.
     *
     * @return name → table, in file order; empty for an empty file
     */
    public static Map<String, Drops> readDropTables(String yaml) throws MineFormatException {
        Object root;
        try {
            root = new Yaml(new SafeConstructor(new LoaderOptions())).load(yaml);
        } catch (YAMLException e) {
            throw new MineFormatException("drop-tables.yml", List.of("invalid YAML: " + e.getMessage()));
        }
        Map<String, Drops> tables = new LinkedHashMap<>();
        if (root == null)
            return tables;
        MineReader reader = new MineReader();
        Map<String, Object> map = reader.map(root, "");
        if (map != null) {
            map.forEach((name, value) -> {
                if (!LIBRARY_NAME.matcher(name).matches()) {
                    reader.problem(name, "a table name may only contain a-z, 0-9, - and _");
                    return;
                }
                Drops table = reader.extraDrops(value, name);
                if (table != null)
                    tables.put(name, table);
            });
        }
        if (!reader.problems.isEmpty())
            throw new MineFormatException("drop-tables.yml", reader.problems);
        return tables;
    }

    private @Nullable Drops.Item dropItem(Object value, String path) {
        if (value instanceof String s && !s.isBlank())
            return new Drops.Item(s, 1, 1, Drops.Item.DEFAULT_CHANCE, false, List.of());
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        checkKeys(map, path, DROP_KEYS, false);
        boolean table = map.containsKey("table");
        if (table == map.containsKey("item")) {
            problem(path, table ? "has both item and table, use one" : "needs an item (or a table)");
            return null;
        }
        String key = table ? "table" : "item";
        String item = string(map, key, path, null);
        if (item != null && item.isBlank())
            problem(path + "." + key, "is empty");
        if (table) {
            for (String itemOnly : List.of("fortune", "owner", "glow", "beam", "beam-style", "show-name", "on-drop")) {
                if (map.containsKey(itemOnly))
                    problem(path + "." + itemOnly, "only works on items; put it on the items in the table");
            }
        }

        Object rawAmount = map.getOrDefault("amount", 1);
        String amountMath = null;
        int[] amount = { 1, 1 };
        if (rawAmount instanceof String s && isMath(s)) {
            amountMath = s.trim(); // checked when the mine is compiled
        } else {
            amount = amount(rawAmount, path + ".amount");
        }

        Object rawChance = map.getOrDefault("chance", Drops.Item.DEFAULT_CHANCE);
        String chanceMath = null;
        double chance = Drops.Item.DEFAULT_CHANCE;
        if (rawChance instanceof Number n) {
            chance = n.doubleValue();
        } else {
            String s = String.valueOf(rawChance).trim();
            if (s.matches("\\d+(\\.\\d+)?\\s*%"))
                s = s.substring(0, s.indexOf('%')).trim(); // 5% is 5
            if (isMath(s)) {
                chanceMath = s; // checked when the mine is compiled
            } else {
                try {
                    chance = Double.parseDouble(s);
                } catch (NumberFormatException e) {
                    problem(path + ".chance", "'" + s + "' must be a percentage or math like 0.5 * <var.player.luck>");
                    chance = Drops.Item.DEFAULT_CHANCE;
                }
            }
        }
        if (chanceMath == null && (chance <= 0 || chance > 100))
            problem(path + ".chance", "must be a percentage above 0 and at most 100");

        Boolean fortune = bool(map, "fortune", path, false);
        Integer pity = integer(map, "pity", path, 0);
        if (pity != null && (pity < 0 || pity > 1_000_000)) {
            problem(path + ".pity", "must be a number of tries from 2 to 1000000 (or 0 for none)");
            pity = 0;
        } else if (pity != null && pity == 1) {
            problem(path + ".pity", "1 would drop it every time, leave out pity and use chance: 100");
            pity = 0;
        }
        Duration owner = null;
        Object rawOwner = map.get("owner");
        if (rawOwner instanceof Boolean b) {
            owner = b ? Drops.Item.OWNER_FOREVER : null;
        } else if (rawOwner != null) {
            Optional<Duration> parsed = rawOwner instanceof Number n
                    ? Optional.of(Duration.ofSeconds(n.longValue()))
                    : Durations.parse(String.valueOf(rawOwner));
            if (parsed.isEmpty() || parsed.get().isNegative() || parsed.get().isZero())
                problem(path + ".owner", "'" + rawOwner + "' must be true, false or a time like 30s or 5m");
            else
                owner = parsed.get();
        }
        String beam = effect(map, "beam", path, true);
        Object style = map.get("beam-style");
        boolean pillar = "pillar".equals(style);
        if (style != null && !pillar && !"particles".equals(style))
            problem(path + ".beam-style", "'" + style + "' must be particles or pillar");
        else if (style != null && beam == null)
            problem(path + ".beam-style", "needs a beam (beam: true or a color)");
        Drops.Effects effects = new Drops.Effects(effect(map, "glow", path, true), beam,
                effect(map, "show-name", path, false), pillar);
        List<String> conditions = map.containsKey("if") ? lines(map.get("if"), path + ".if") : List.of();
        Triggers triggers = Triggers.NONE;
        if (!table && map.containsKey("on-drop")) {
            List<Triggers.Rule> rules = list(map.get("on-drop"), path + ".on-drop",
                    (v, p) -> rule(v, p, Drops.Item.DROP));
            if (rules != null && !rules.isEmpty())
                triggers = new Triggers(Map.of(Drops.Item.DROP, rules));
        }
        if (item == null || amount == null || fortune == null || pity == null || conditions == null)
            return null;
        return new Drops.Item(item, table, amount[0], amount[1], amountMath, chance, chanceMath, fortune, owner, pity,
                effects, conditions, triggers);
    }

    /**
     * A drop's {@code glow}, {@code beam} or {@code show-name}: {@code true} ({@link Drops.Effects#AUTO}), {@code false}
     * (null), or a color ({@code color}) or text.
     */
    private @Nullable String effect(Map<String, Object> map, String key, String path, boolean color) {
        Object value = map.get(key);
        if (value == null || Boolean.FALSE.equals(value))
            return null;
        if (Boolean.TRUE.equals(value))
            return Drops.Effects.AUTO;
        String text = String.valueOf(value).trim();
        if (color && !Drops.Effects.isColor(text)) {
            problem(path + "." + key, "'" + text + "' must be true, false, a color like gold or aqua, or #rrggbb");
            return null;
        }
        if (text.isEmpty()) {
            problem(path + "." + key, "is empty");
            return null;
        }
        return text;
    }

    /** Whether a chance or amount is math (placeholders or operators) rather than a number or range. */
    private static boolean isMath(String value) {
        return MATH.matcher(value).find() && !AMOUNT.matcher(value.trim()).matches();
    }

    /** {@code 3} or {@code 1-3}. */
    private int @Nullable [] amount(Object value, String path) {
        String raw = String.valueOf(value).trim();
        Matcher m = AMOUNT.matcher(raw);
        if (!(value instanceof Integer || value instanceof String) || !m.matches()) {
            problem(path, "'" + raw + "' must be an amount like 2, a range like 1-3 or math like 1 + <var.player.luck>");
            return null;
        }
        int min = Integer.parseInt(m.group(1));
        int max = m.group(2) == null ? min : Integer.parseInt(m.group(2));
        if (min < 1 || max < min || max > 6400) {
            problem(path, "'" + raw + "' must be between 1 and 6400, smallest first");
            return null;
        }
        return new int[] { min, max };
    }

    // ---- Reset conditions ----

    private @Nullable ResetConditions reset(Object value, String path) {
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        checkKeys(map, path, RESET_KEYS, false);

        Duration timer = null;
        if (map.containsKey("timer")) {
            Object raw = map.get("timer");
            Optional<Duration> parsed = raw instanceof Number n
                    ? Optional.of(Duration.ofSeconds(n.longValue()))
                    : Durations.parse(String.valueOf(raw));
            if (parsed.isEmpty() || parsed.get().isZero() || parsed.get().isNegative())
                problem(path + ".timer", "'" + raw + "' isn't a duration like 30s, 10m, 1h30m or 2d");
            else
                timer = parsed.get();
        }

        BlocksLeft remaining = null;
        // remaining-below is what early v3 builds wrote; it's read as remaining and saved as that
        String key = map.containsKey("remaining") ? "remaining" : "remaining-below";
        if (map.containsKey(key)) {
            Object raw = map.get(key);
            remaining = BlocksLeft.parse(raw);
            if (remaining == null)
                problem(path + "." + key, "'" + raw + "' must be a percent from 0% to 99% (like 25%) or a number of "
                        + "blocks (like 100)");
        }
        return new ResetConditions(timer, remaining);
    }

    // ---- Triggers and rules ----

    /** @param level what these triggers belong to (some triggers only work on some levels) */
    private Triggers triggers(Map<String, Object> map, String path, Triggers.Level level) {
        Map<String, List<Triggers.Rule>> rules = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            if (!entry.getKey().startsWith("on-"))
                continue;
            String trigger = entry.getKey().substring(3);
            Triggers.Kind kind = Triggers.kind(trigger);
            if (kind == null)
                continue; // reported by checkKeys
            String triggerPath = join(path, entry.getKey());
            if (!kind.levels().contains(level)) {
                problem(triggerPath, "doesn't work on a " + level + ", only on a "
                        + String.join(" or ", kind.levels().stream().map(String::valueOf).toList()));
                continue;
            }
            List<Triggers.Rule> list = list(entry.getValue(), triggerPath, (v, p) -> rule(v, p, trigger));
            if (list != null)
                rules.put(trigger, list);
        }
        return rules.isEmpty() ? Triggers.NONE : new Triggers(rules);
    }

    private @Nullable Triggers.Rule rule(Object value, String path, String trigger) {
        Triggers.Kind kind = Triggers.kind(trigger);
        Triggers.Timing timing = kind == null ? Triggers.Timing.NONE : kind.timing();
        if (value instanceof String line) {
            if (line.isBlank()) {
                problem(path, "is empty");
                return null;
            }
            switch (timing) {
                case BEFORE_RESET -> problem(path, "warning rules need 'at:' (when to warn) and 'do:'");
                case BLOCKS_LEFT -> problem(path, "remaining rules need 'at:' (like [50%, 100, 0]) and 'do:'");
                case EVERY -> problem(path, "timer rules need 'every:' (like 30s) and 'do:'");
                case NONE -> {
                    return Triggers.Rule.shorthand(line);
                }
            }
            return null;
        }
        Map<String, Object> map = map(value, path);
        if (map == null)
            return null;
        checkKeys(map, path, RULE_KEYS, false);

        List<Duration> at = List.of();
        List<BlocksLeft> atLeft = List.of();
        if (timing == Triggers.Timing.BEFORE_RESET || timing == Triggers.Timing.BLOCKS_LEFT) {
            boolean percent = timing == Triggers.Timing.BLOCKS_LEFT;
            if (!map.containsKey("at"))
                problem(path + ".at", percent ? "is required (blocks left, as percents or numbers of blocks, like [50%, 100, 0])"
                        : "is required for warnings (like [60s, 10s, 5s])");
            else if (percent)
                atLeft = blocksLeft(map.get("at"), path + ".at");
            else
                at = durations(map.get("at"), path + ".at");
        } else if (map.containsKey("at")) {
            problem(path + ".at", "only works in on-warning and on-remaining");
        }
        Duration every = null;
        if (timing == Triggers.Timing.EVERY) {
            if (!map.containsKey("every")) {
                problem(path + ".every", "is required (how often, like 30s or 5m)");
            } else {
                List<Duration> parsed = durations(map.get("every"), path + ".every");
                if (parsed != null && parsed.size() == 1)
                    every = parsed.getFirst();
                else if (parsed != null)
                    problem(path + ".every", "must be one duration like 30s or 5m");
            }
        } else if (map.containsKey("every")) {
            problem(path + ".every", "only works in on-timer");
        }

        String match = map.containsKey("match") ? string(map, "match", path, null) : null;
        if (match != null && kind != null && !kind.block()) {
            problem(path + ".match", "only works in on-break, on-break-denied, on-hit, on-place and on-interact");
            match = null;
        }
        List<String> conditions = map.containsKey("if") ? lines(map.get("if"), path + ".if") : List.of();
        List<String> actions = null;
        if (!map.containsKey("do"))
            problem(path + ".do", "is required");
        else
            actions = lines(map.get("do"), path + ".do");
        if (actions != null && actions.isEmpty())
            problem(path + ".do", "needs at least one action");
        List<String> elseActions = map.containsKey("else") ? lines(map.get("else"), path + ".else") : List.of();
        Boolean isFinal = bool(map, "final", path, false);
        Duration cooldown = null;
        if (map.containsKey("cooldown")) {
            List<Duration> parsed = durations(map.get("cooldown"), path + ".cooldown");
            if (parsed != null && parsed.size() == 1 && !parsed.getFirst().isZero())
                cooldown = parsed.getFirst();
            else if (parsed != null)
                problem(path + ".cooldown", "must be one duration like 30s or 5m");
        }
        boolean area = kind != null && Triggers.WITH_AREA.contains(kind.name());
        List<String> regions = List.of();
        if (map.containsKey("region")) {
            if (!area)
                problem(path + ".region", "only works in on-enter, on-leave, on-kill and on-death");
            else
                regions = lines(map.get("region"), path + ".region");
        }
        Integer distance = null;
        if (map.containsKey("distance")) {
            if (!area) {
                problem(path + ".distance", "only works in on-enter, on-leave, on-kill and on-death");
            } else {
                distance = integer(map, "distance", path, null);
                if (distance != null && (distance < 1 || distance > 100)) {
                    problem(path + ".distance", "must be 1 to 100 (blocks around the mine or its regions)");
                    distance = null;
                }
            }
        }

        if (conditions == null || actions == null || elseActions == null || isFinal == null || at == null
                || atLeft == null || regions == null)
            return null;
        return new Triggers.Rule(match, conditions, actions, elseActions, isFinal, at, atLeft, every, cooldown,
                distance, regions, false);
    }

    /** A percent or a list of them, 0-99: {@code 50%} or {@code [50%, 10, 0%]}. Highest first. */
    private @Nullable List<BlocksLeft> blocksLeft(Object value, String path) {
        List<?> raw = value instanceof List<?> l ? l : List.of(value);
        TreeSet<BlocksLeft> result = new TreeSet<>(BlocksLeft.ORDER);
        for (int i = 0; i < raw.size(); i++) {
            Object entry = raw.get(i);
            String entryPath = value instanceof List<?> ? path + "[" + i + "]" : path;
            BlocksLeft parsed = BlocksLeft.parse(entry);
            if (parsed == null) {
                problem(entryPath, "'" + entry + "' isn't a percent from 0% to 99% or a number of blocks");
                return null;
            }
            result.add(parsed);
        }
        if (result.isEmpty())
            problem(path, "needs at least one amount");
        return List.copyOf(result);
    }

    /** A duration or a list of them: {@code 10s} or {@code [60s, 10s]}; plain numbers are seconds. */
    private @Nullable List<Duration> durations(Object value, String path) {
        List<?> raw = value instanceof List<?> l ? l : List.of(value);
        List<Duration> result = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            Object entry = raw.get(i);
            String entryPath = value instanceof List<?> ? path + "[" + i + "]" : path;
            Optional<Duration> parsed = entry instanceof Number n ? Optional.of(Duration.ofSeconds(n.longValue()))
                    : Durations.parse(String.valueOf(entry));
            if (parsed.isEmpty() || parsed.get().isZero() || parsed.get().isNegative()) {
                problem(entryPath, "'" + entry + "' isn't a duration like 30s, 10m, 1h30m or 2d");
                return null;
            }
            result.add(parsed.get());
        }
        if (result.isEmpty())
            problem(path, "needs at least one time");
        return result;
    }

    /** One duration, or {@code none} or 0 for {@link Duration#ZERO}. */
    private @Nullable Duration cooldownOrNone(Object value, String path) {
        String text = String.valueOf(value).trim();
        if (text.equalsIgnoreCase("none") || text.equals("0") || text.equals("0s"))
            return Duration.ZERO;
        List<Duration> parsed = durations(value, path);
        if (parsed == null || parsed.size() == 1)
            return parsed == null ? null : parsed.getFirst();
        problem(path, "must be one duration like 3s, or none");
        return null;
    }

    /** A single line or a list of lines. */
    private @Nullable List<String> lines(Object value, String path) {
        if (value instanceof String s)
            return List.of(s);
        return list(value, path, (v, p) -> {
            if (v instanceof String s && !s.isBlank())
                return s;
            problem(p, "must be a non-empty line");
            return null;
        });
    }

    // ---- Generic helpers ----

    private void problem(String path, String message) {
        problems.add((path.isEmpty() ? "" : path + ": ") + message);
    }

    private static String join(String path, String key) {
        return path.isEmpty() ? key : path + "." + key;
    }

    /** Reports keys that aren't allowed here. {@code on-<trigger>} keys are allowed if triggers are. */
    private void checkKeys(Map<String, Object> map, String path, Set<String> allowed, boolean allowTriggers) {
        for (String key : map.keySet()) {
            if (allowed.contains(key))
                continue;
            if (allowTriggers && key.startsWith("on-")) {
                if (!Triggers.KNOWN.contains(key.substring(3)))
                    problem(join(path, key), "unknown trigger (on-" + String.join(", on-", Triggers.KNOWN) + ")");
                continue;
            }
            problem(join(path, key), "unknown key");
        }
    }

    @SuppressWarnings("unchecked")
    private @Nullable Map<String, Object> map(Object value, String path) {
        if (value instanceof Map<?, ?> m) {
            for (Object key : m.keySet()) {
                if (!(key instanceof String)) {
                    problem(join(path, String.valueOf(key)), "keys must be text");
                    return null;
                }
            }
            return (Map<String, Object>) m;
        }
        problem(path.isEmpty() ? "file" : path, value == null ? "is empty" : "must be a section with keys");
        return null;
    }

    /** A required section of name → value, e.g. {@code regions}. Names must be valid; values parsed by {@code fn}. */
    private <T> @Nullable Map<String, T> namedMap(Map<String, Object> parent, String key, String path,
            BiFunction<Object, String, T> fn) {
        String here = join(path, key);
        if (!parent.containsKey(key)) {
            problem(here, "is required");
            return null;
        }
        Map<String, Object> map = map(parent.get(key), here);
        if (map == null)
            return null;
        if (map.isEmpty())
            problem(here, "needs at least one entry");

        Map<String, T> result = new LinkedHashMap<>();
        boolean failed = false;
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String entryPath = here + "." + entry.getKey();
            if (!NAME.matcher(entry.getKey()).matches())
                problem(entryPath, "name may only contain letters, numbers, - and _");
            T parsed = fn.apply(entry.getValue(), entryPath);
            if (parsed == null)
                failed = true;
            else
                result.put(entry.getKey(), parsed);
        }
        return failed ? null : result;
    }

    private <T> @Nullable List<T> list(Map<String, Object> parent, String key, String path,
            BiFunction<Object, String, T> fn) {
        if (!parent.containsKey(key)) {
            problem(join(path, key), "is required");
            return null;
        }
        return list(parent.get(key), join(path, key), fn);
    }

    private <T> @Nullable List<T> list(Object value, String path, BiFunction<Object, String, T> fn) {
        if (!(value instanceof List<?> raw)) {
            problem(path, "must be a list");
            return null;
        }
        List<T> result = new ArrayList<>();
        boolean failed = false;
        for (int i = 0; i < raw.size(); i++) {
            T parsed = fn.apply(raw.get(i), path + "[" + i + "]");
            if (parsed == null)
                failed = true;
            else
                result.add(parsed);
        }
        return failed ? null : result;
    }

    /** A targeter like {@code @playersNearMine{d=10}}; whether it exists is checked when the mine is compiled. */
    private @Nullable String targeter(Map<String, Object> map, String key, String path) {
        String value = string(map, key, path, null);
        if (value == null)
            return null;
        value = value.strip();
        if (!value.startsWith("@") || value.length() < 2) {
            problem(path + "." + key, "must be a targeter, like @playersNearMine{d=10}, @playersInMine or @world");
            return null;
        }
        return value;
    }

    /** @param def default if the key is missing; null means required */
    private @Nullable String string(Map<String, Object> map, String key, String path, @Nullable String def) {
        if (!map.containsKey(key)) {
            if (def == null)
                problem(join(path, key), "is required");
            return def;
        }
        Object value = map.get(key);
        if (value instanceof String || value instanceof Number || value instanceof Boolean)
            return String.valueOf(value);
        problem(join(path, key), "must be text");
        return null;
    }

    private @Nullable Integer integer(Map<String, Object> map, String key, String path, @Nullable Integer def) {
        if (!map.containsKey(key)) {
            if (def == null)
                problem(join(path, key), "is required");
            return def;
        }
        if (map.get(key) instanceof Integer i)
            return i;
        problem(join(path, key), "must be a whole number");
        return null;
    }

    private @Nullable Double number(Map<String, Object> map, String key, String path, @Nullable Double def) {
        if (!map.containsKey(key)) {
            if (def == null)
                problem(join(path, key), "is required");
            return def;
        }
        if (map.get(key) instanceof Number n)
            return n.doubleValue();
        problem(join(path, key), "must be a number");
        return null;
    }

    private @Nullable Boolean bool(Map<String, Object> map, String key, String path, Boolean def) {
        if (!map.containsKey(key))
            return def;
        if (map.get(key) instanceof Boolean b)
            return b;
        problem(join(path, key), "must be true or false");
        return null;
    }

    private RollMode rollMode(Map<String, Object> map, String key, String path, RollMode def) {
        if (!map.containsKey(key))
            return def;
        Object raw = map.get(key);
        Optional<RollMode> mode = RollMode.parse(String.valueOf(raw));
        if (mode.isEmpty())
            problem(join(path, key), "'" + raw + "' isn't a roll mode (weighted, weighted{count=N}, weighted{count=N-M}, each, all, cycle)");
        return mode.orElse(def);
    }

    private @Nullable List<Double> numbers(Map<String, Object> map, String key, String path, int size) {
        if (!map.containsKey(key)) {
            problem(join(path, key), "is required");
            return null;
        }
        Object value = map.get(key);
        if (value instanceof List<?> l && l.size() == size && l.stream().allMatch(Number.class::isInstance))
            return l.stream().map(n -> ((Number) n).doubleValue()).toList();
        problem(join(path, key), "must be a list of " + size + " numbers");
        return null;
    }

    private @Nullable Vec3 vec3(Map<String, Object> map, String key, String path) {
        if (!map.containsKey(key)) {
            problem(join(path, key), "is required");
            return null;
        }
        return vec3(map.get(key), join(path, key));
    }

    private @Nullable Vec3 vec3(Object value, String path) {
        if (value instanceof List<?> l && l.size() == 3 && l.stream().allMatch(Integer.class::isInstance))
            return new Vec3((Integer) l.get(0), (Integer) l.get(1), (Integer) l.get(2));
        problem(path, "must be [x, y, z] with whole numbers");
        return null;
    }

    private @Nullable Vec2 vec2(Object value, String path) {
        if (value instanceof List<?> l && l.size() == 2 && l.stream().allMatch(Integer.class::isInstance))
            return new Vec2((Integer) l.get(0), (Integer) l.get(1));
        problem(path, "must be [x, z] with whole numbers");
        return null;
    }
}
