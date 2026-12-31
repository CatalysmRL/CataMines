package me.catalysmrl.catamines.model.yaml;

import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.BlocksLeft;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.Hologram;
import me.catalysmrl.catamines.model.HologramLine;
import me.catalysmrl.catamines.model.HologramStyle;
import me.catalysmrl.catamines.model.HologramTemplate;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.RegionDefinition.Vec3;
import me.catalysmrl.catamines.model.RollMode;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.Triggers;
import me.catalysmrl.catamines.model.Variant;
import me.catalysmrl.catamines.model.Xp;
import org.jetbrains.annotations.Nullable;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.nodes.Tag;
import org.yaml.snakeyaml.representer.Representer;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Writes mines in the format {@link MineReader} reads. Default values are left out to keep files short.
 * <p>
 * The output is regenerated from the model: YAML comments and anchors in a hand-written file are not kept.
 */
public final class MineWriter {

    private MineWriter() {
    }

    public static String write(MineDefinition mine) {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setIndent(2);
        options.setIndicatorIndent(2);
        options.setIndentWithIndicator(true);
        options.setWidth(Integer.MAX_VALUE);
        options.setSplitLines(false);
        options.setAllowUnicode(true);
        return new Yaml(new InlineRepresenter(options), options).dump(toMap(mine));
    }

    static Map<String, Object> toMap(MineDefinition mine) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("format-version", MineDefinition.FORMAT_VERSION);
        map.put("name", mine.name());
        if (!mine.displayName().equals(mine.name()))
            map.put("display-name", mine.displayName());
        if (mine.icon() != null)
            map.put("icon", mine.icon());

        Map<String, Object> regions = new LinkedHashMap<>();
        mine.regions().forEach((name, region) -> regions.put(name, region(region)));
        map.put("regions", regions);

        Map<String, Object> variants = new LinkedHashMap<>();
        mine.variants().forEach((name, variant) -> variants.put(name, variant(variant)));
        map.put("variants", variants);
        if (!mine.variantsRoll().equals(RollMode.WEIGHTED))
            map.put("variants-roll", mine.variantsRoll().toString());

        Map<String, Object> reset = new LinkedHashMap<>();
        mine.reset().timerOptional().ifPresent(timer -> reset.put("timer", Durations.format(timer)));
        mine.reset().remainingOptional().ifPresent(r -> reset.put("remaining", blocksLeft(r)));
        if (!reset.isEmpty())
            map.put("reset", reset);

        Map<String, Object> settings = settings(mine.settings());
        if (!settings.isEmpty())
            map.put("settings", settings);
        if (!mine.drops().isEmpty())
            map.put("drops", drops(mine.drops(), true));
        if (!mine.blockSettings().isEmpty())
            map.put("block-settings", mine.blockSettings().stream().map(e -> block(e, false)).toList());
        if (!mine.holograms().isEmpty())
            map.put("holograms", mine.holograms().stream().map(MineWriter::hologram).toList());
        triggers(map, mine.triggers());
        return map;
    }

    /** Only settings that differ from the defaults. */
    private static void putIfSet(Map<String, Object> map, String key, @Nullable Object value) {
        if (value != null)
            map.put(key, value);
    }

    private static Map<String, Object> settings(MineSettings settings) {
        // Only what the mine sets itself; the rest comes from mine-defaults
        Map<String, Object> map = new LinkedHashMap<>();
        if (settings.resetTeleport() != null)
            map.put("reset-teleport", choice(settings.resetTeleport()));
        if (settings.resetTeleportLocation() != null) {
            MineSettings.Position p = settings.resetTeleportLocation();
            Map<String, Object> location = new LinkedHashMap<>();
            location.put("world", p.world());
            location.put("x", number(p.x()));
            location.put("y", number(p.y()));
            location.put("z", number(p.z()));
            location.put("yaw", number(p.yaw()));
            location.put("pitch", number(p.pitch()));
            map.put("reset-teleport-location", location);
        }
        if (settings.dropsTo() != null)
            map.put("drops-to", choice(settings.dropsTo()));
        putIfSet(map, "warnings", settings.warnings());
        if (settings.warningTimes() != null)
            map.put("warning-times", new Inline(settings.warningTimes().stream().map(Durations::format).toList()));
        putIfSet(map, "reset-message", settings.resetMessage());
        if (settings.countdown() != null)
            map.put("countdown", choice(settings.countdown()));
        if (settings.messagesTo() != null)
            map.put("messages-to", settings.messagesTo());
        if (settings.countdownTo() != null)
            map.put("countdown-to", settings.countdownTo());
        putIfSet(map, "warning-text", settings.warningText());
        putIfSet(map, "reset-text", settings.resetText());
        putIfSet(map, "countdown-text", settings.countdownText());
        if (settings.bossbarColor() != null)
            map.put("bossbar-color", choice(settings.bossbarColor()));
        if (settings.bossbarStyle() != null)
            map.put("bossbar-style", choice(settings.bossbarStyle()));
        if (settings.hitDisplay() != null)
            map.put("hit-display", choice(settings.hitDisplay()));
        putIfSet(map, "hit-text", settings.hitText());
        if (settings.hitRange() != null)
            map.put("hit-range", number(settings.hitRange()));
        if (settings.xp() != null)
            map.put("xp", xp(settings.xp()));
        if (settings.dropMultiplier() != null)
            map.put("drop-multiplier", numberOrText(settings.dropMultiplier()));
        if (settings.fullInventory() != null)
            map.put("full-inventory", choice(settings.fullInventory()));
        if (settings.fullInventoryText() != null)
            map.put("full-inventory-text", settings.fullInventoryText());
        if (settings.glowRange() != null)
            map.put("glow-range", number(settings.glowRange()));
        putIfSet(map, "default-drops", settings.defaultDrops());
        putIfSet(map, "glow-in-mine", settings.glowInMine());
        putIfSet(map, "glow-limit", settings.glowLimit());
        if (settings.resetStyle() != null)
            map.put("reset-style", choice(settings.resetStyle()));
        if (settings.resetTime() != null)
            map.put("reset-time", Durations.format(settings.resetTime()));
        if (settings.regenerate() != null)
            map.put("regenerate", settings.regenerate().text());
        if (settings.regenerateBlock() != null)
            map.put("regenerate-block", choice(settings.regenerateBlock()));
        if (settings.regeneratePlaceholder() != null)
            map.put("regenerate-placeholder", settings.regeneratePlaceholder());
        if (settings.breakRequires() != null)
            map.put("break-requires", new ArrayList<>(settings.breakRequires()));
        if (settings.breakDenied() != null)
            map.put("break-denied", settings.breakDenied());
        if (settings.breakDeniedDisplay() != null)
            map.put("break-denied-display", choice(settings.breakDeniedDisplay()));
        if (settings.breakDeniedCooldown() != null)
            map.put("break-denied-cooldown", settings.breakDeniedCooldown().isZero() ? "none"
                    : Durations.format(settings.breakDeniedCooldown()));
        return map;
    }

    /** {@code 2} and {@code 1.5} as numbers, math as text. */
    private static Object numberOrText(String value) {
        if (value.matches("\\d{1,9}"))
            return Integer.parseInt(value);
        if (value.matches("\\d{1,9}\\.\\d{1,6}"))
            return Double.parseDouble(value);
        return value;
    }

    /** A number when it is one, else {@code vanilla} or {@code 2-6}. */
    private static Object xp(Xp xp) {
        return !xp.vanilla() && xp.min() == xp.max() ? (Object) xp.min() : xp.toString();
    }

    private static String choice(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static Map<String, Object> region(RegionDefinition region) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", region.type());
        map.put("world", region.world());
        switch (region) {
            case RegionDefinition.Cuboid c -> {
                map.put("min", vec(c.min()));
                map.put("max", vec(c.max()));
            }
            case RegionDefinition.Poly2d p -> {
                map.put("points", p.points().stream().map(v -> new Inline(List.of(v.x(), v.z()))).toList());
                map.put("min-y", p.minY());
                map.put("max-y", p.maxY());
            }
            case RegionDefinition.Ellipsoid e -> {
                map.put("center", vec(e.center()));
                map.put("radius", new Inline(List.of(number(e.radius().x()), number(e.radius().y()), number(e.radius().z()))));
                if (e.minY() != null)
                    map.put("min-y", e.minY());
                if (e.maxY() != null)
                    map.put("max-y", e.maxY());
            }
            case RegionDefinition.Cylinder c -> {
                map.put("center", vec(c.center()));
                map.put("radius", new Inline(List.of(number(c.radius().x()), number(c.radius().z()))));
                map.put("min-y", c.minY());
                map.put("max-y", c.maxY());
            }
            case RegionDefinition.Convex c -> map.put("points", c.points().stream().map(MineWriter::vec).toList());
            case RegionDefinition.Schematic s -> {
                map.put("file", s.file());
                map.put("origin", vec(s.origin()));
                if (s.rotate() != 0)
                    map.put("rotate", s.rotate());
            }
        }
        return map;
    }

    private static Map<String, Object> variant(Variant variant) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("weight", number(variant.weight()));
        if (variant.icon() != null)
            map.put("icon", variant.icon());
        if (!variant.stepsRoll().equals(RollMode.ALL))
            map.put("steps-roll", variant.stepsRoll().toString());
        map.put("steps", variant.steps().stream().map(MineWriter::step).toList());
        triggers(map, variant.triggers());
        return map;
    }

    private static Map<String, Object> step(Step step) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("fill", step.region());
        switch (step.content()) {
            case Step.Blocks blocks -> map.put("blocks", blocks.entries().stream().map(e -> block(e, true)).toList());
            case Step.Pattern pattern -> map.put("pattern", pattern.pattern());
            case Step.Schematic ignored -> {
            }
        }
        if (step.chance() != Step.DEFAULT_CHANCE)
            map.put("chance", number(step.chance()));
        if (step.refill() != Step.Refill.ALL)
            map.put("refill", choice(step.refill()));
        if (step.regenerate() != null)
            map.put("regenerate", step.regenerate().text());
        if (step.regenerateBlock() != null)
            map.put("regenerate-block", choice(step.regenerateBlock()));
        if (step.regeneratePlaceholder() != null)
            map.put("regenerate-placeholder", step.regeneratePlaceholder());
        triggers(map, step.triggers());
        return map;
    }

    /** @param weight false for {@code block-settings:}, which have none */
    private static Map<String, Object> block(BlockEntry entry, boolean weight) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("block", entry.block());
        if (weight)
            map.put("weight", number(entry.weight()));
        if (entry.vein() != null)
            map.put("vein", entry.vein().min() == entry.vein().max() ? (Object) entry.vein().min()
                    : entry.vein().toString());
        if (entry.matchBy() != BlockEntry.MatchBy.TYPE)
            map.put("match-by", choice(entry.matchBy()));
        if (entry.hardness() != BlockEntry.DEFAULT_HARDNESS)
            map.put("hardness", number(entry.hardness()));
        if (entry.hits() != BlockEntry.DEFAULT_HITS)
            map.put("hits", entry.hits());
        if (entry.xp() != null)
            map.put("xp", xp(entry.xp()));
        if (entry.glow() != null) {
            BlockEntry.Glow glow = entry.glow();
            map.put("glow", glow.color().equals(Drops.Effects.AUTO) ? (Object) true : glow.color());
            if (glow.range() != null)
                map.put("glow-range", number(glow.range()));
            putIfSet(map, "glow-in-mine", glow.inMine());
        }
        if (!entry.drops().isEmpty())
            map.put("drops", drops(entry.drops(), false));
        triggers(map, entry.triggers());
        return map;
    }

    /**
     * The short list form for drops that roll {@code each} and replace the vanilla drops (a block's own) or are
     * {@code extra} (a mine's, a table: those never replace); the long form otherwise.
     */
    public static Object drops(Drops drops, boolean extra) {
        List<Object> items = drops.items().stream().map(MineWriter::dropItem).toList();
        if (drops.roll().equals(RollMode.EACH) && (drops.replace() || extra) && drops.chance() == Drops.DEFAULT_CHANCE)
            return items;
        Map<String, Object> map = new LinkedHashMap<>();
        if (!drops.replace() && !extra)
            map.put("replace", false);
        if (!drops.roll().equals(RollMode.EACH))
            map.put("roll", drops.roll().toString());
        if (drops.chance() != Drops.DEFAULT_CHANCE)
            map.put("chance", drops.chance());
        map.put("items", items);
        return map;
    }

    private static Object dropItem(Drops.Item item) {
        boolean simple = !item.table() && item.min() == 1 && item.max() == 1 && item.amountMath() == null
                && item.chance() == Drops.Item.DEFAULT_CHANCE && item.chanceMath() == null && !item.fortune()
                && item.owner() == null && item.pity() == 0 && item.effects().isNone() && item.conditions().isEmpty()
                && item.triggers().isEmpty();
        if (simple)
            return item.item();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(item.table() ? "table" : "item", item.item());
        if (item.amountMath() != null)
            map.put("amount", item.amountMath());
        else if (item.min() != 1 || item.max() != 1)
            map.put("amount", item.min() == item.max() ? (Object) item.min() : item.min() + "-" + item.max());
        if (item.chanceMath() != null)
            map.put("chance", item.chanceMath());
        else if (item.chance() != Drops.Item.DEFAULT_CHANCE)
            map.put("chance", number(item.chance()));
        if (item.fortune())
            map.put("fortune", true);
        if (item.pity() > 0)
            map.put("pity", item.pity());
        if (item.owner() != null)
            map.put("owner", item.owner().equals(Drops.Item.OWNER_FOREVER) ? (Object) true
                    : Durations.format(item.owner()));
        effect(map, "glow", item.effects().glow());
        effect(map, "beam", item.effects().beam());
        if (item.effects().pillar())
            map.put("beam-style", "pillar");
        effect(map, "show-name", item.effects().name());
        if (!item.conditions().isEmpty())
            map.put("if", new ArrayList<>(item.conditions()));
        triggers(map, item.triggers());
        return map;
    }

    private static void effect(Map<String, Object> map, String key, @Nullable String value) {
        if (value != null)
            map.put(key, value.equals(Drops.Effects.AUTO) ? (Object) true : value);
    }

    private static void triggers(Map<String, Object> map, Triggers triggers) {
        triggers.rules().forEach((trigger, rules) ->
                map.put("on-" + trigger, rules.stream().map(MineWriter::rule).toList()));
    }

    private static Object rule(Triggers.Rule rule) {
        if (rule.shorthand() && rule.match() == null && rule.conditions().isEmpty() && rule.actions().size() == 1
                && rule.elseActions().isEmpty()
                && !rule.isFinal() && rule.at().isEmpty() && rule.atLeft().isEmpty() && rule.every() == null
                && rule.cooldown() == null && rule.distance() == null
                && rule.regions().isEmpty())
            return rule.actions().getFirst();
        Map<String, Object> map = new LinkedHashMap<>();
        if (!rule.at().isEmpty())
            map.put("at", rule.at().stream().map(Durations::format).toList());
        if (!rule.atLeft().isEmpty())
            map.put("at", rule.atLeft().stream().map(MineWriter::blocksLeft).toList());
        if (rule.every() != null)
            map.put("every", Durations.format(rule.every()));
        if (!rule.regions().isEmpty())
            map.put("region", rule.regions().size() == 1 ? rule.regions().getFirst()
                    : new ArrayList<>(rule.regions()));
        if (rule.distance() != null)
            map.put("distance", rule.distance());
        if (rule.match() != null)
            map.put("match", rule.match());
        if (!rule.conditions().isEmpty())
            map.put("if", new ArrayList<>(rule.conditions()));
        map.put("do", new ArrayList<>(rule.actions()));
        if (!rule.elseActions().isEmpty())
            map.put("else", new ArrayList<>(rule.elseActions()));
        if (rule.isFinal())
            map.put("final", true);
        if (rule.cooldown() != null)
            map.put("cooldown", Durations.format(rule.cooldown()));
        return map;
    }

    private static List<Object> vec(Vec3 v) {
        return new Inline(List.of(v.x(), v.y(), v.z()));
    }

    /** A list written on one line, like {@code [100, 50, 100]} (coordinates, times). */
    private static final class Inline extends ArrayList<Object> {
        Inline(Collection<?> values) {
            super(values);
        }
    }

    private static final class InlineRepresenter extends Representer {
        InlineRepresenter(DumperOptions options) {
            super(options);
            representers.put(Inline.class, data -> representSequence(Tag.SEQ,
                    (Inline) data, DumperOptions.FlowStyle.FLOW));
        }
    }

    /** {@code 50%}, {@code 12.5%}. */
    public static String percent(double value) {
        return (value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value)) + "%";
    }

    /** {@code 25%} as text, a number of blocks as a YAML number. */
    private static Object blocksLeft(BlocksLeft amount) {
        return amount.percent() ? amount.toString() : number(amount.amount());
    }

    /** Whole numbers without ".0". */
    private static Map<String, Object> hologram(Hologram h) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("world", h.world());
        map.put("x", number(h.x()));
        map.put("y", number(h.y()));
        map.put("z", number(h.z()));
        if (h.preset() != null)
            map.put("preset", h.preset());
        when(map, "show", h.when().showNow(), h.when().showNext());
        when(map, "hide", h.when().hideNow(), h.when().hideNext());
        template(map, h.own());
        return map;
    }

    /** {@code show:} or {@code hide:} of a hologram, if it names variants; one variant without a list. */
    private static void when(Map<String, Object> map, String key, List<String> now, List<String> next) {
        Map<String, Object> lists = new LinkedHashMap<>();
        if (!now.isEmpty())
            lists.put("now", now.size() == 1 ? now.getFirst() : now);
        if (!next.isEmpty())
            lists.put("next", next.size() == 1 ? next.getFirst() : next);
        if (!lists.isEmpty())
            map.put(key, lists);
    }

    /** The look keys that are set (a hologram's own, or config's defaults and presets). */
    static void template(Map<String, Object> map, HologramTemplate t) {
        if (t.facing() != null)
            map.put("facing", t.facing().key());
        if (t.yaw() != null)
            map.put("yaw", number(t.yaw()));
        if (t.pitch() != null)
            map.put("pitch", number(t.pitch()));
        if (t.viewRange() != null)
            map.put("view-range", number(t.viewRange()));
        if (t.spacing() != null)
            map.put("spacing", number(t.spacing()));
        if (t.floatHeight() != null)
            map.put("float", number(t.floatHeight()));
        if (t.floatTicks() != null)
            map.put("float-time", time(t.floatTicks()));
        if (t.spinTicks() != null)
            map.put("spin", t.spinTicks() == 0 ? "off" : time(t.spinTicks()));
        style(map, t.style());
        if (!t.lines().isEmpty())
            map.put("lines", t.lines().stream().map(MineWriter::hologramLine).toList());
    }

    private static Object hologramLine(HologramLine line) {
        Map<String, Object> map = new LinkedHashMap<>();
        switch (line) {
            case HologramLine.Text text -> {
                if (text.plain())
                    return text.frames().getFirst();
                if (text.frames().size() == 1) {
                    map.put("text", text.frames().getFirst());
                } else {
                    map.put("frames", new ArrayList<>(text.frames()));
                }
                if (text.frameTicks() != null)
                    map.put("frame-time", time(text.frameTicks()));
                style(map, text.style());
            }
            case HologramLine.Item item -> {
                map.put(item.block() ? "block" : "item", item.id());
                if (item.size() != 1)
                    map.put("size", number(item.size()));
                if (item.spinTicks() != null)
                    map.put("spin", time(item.spinTicks()));
                if (item.glow() != null)
                    map.put("glow", item.glow());
                if (item.brightness() != null)
                    map.put("brightness", item.brightness());
            }
        }
        return map;
    }

    private static void style(Map<String, Object> map, HologramStyle style) {
        if (style.size() != null)
            map.put("size", number(style.size()));
        if (style.shadow() != null)
            map.put("shadow", style.shadow());
        if (style.outline() != null)
            map.put("outline", style.outline());
        if (style.outlineWidth() != null)
            map.put("outline-width", style.outlineWidth());
        if (style.background() != null)
            map.put("background", style.background());
        if (style.opacity() != null)
            map.put("opacity", style.opacity());
        if (style.brightness() != null)
            map.put("brightness", style.brightness());
        if (style.seeThrough() != null)
            map.put("see-through", style.seeThrough());
        if (style.align() != null)
            map.put("align", style.align());
        if (style.lineWidth() != null)
            map.put("line-width", style.lineWidth());
    }

    /** Ticks as a time {@link Ticks} reads back: {@code 2m}, {@code 3s}, {@code 1.5s}. */
    static String time(int ticks) {
        if (ticks % 1200 == 0)
            return ticks / 1200 + "m";
        if (ticks % 20 == 0)
            return ticks / 20 + "s";
        return BigDecimal.valueOf(ticks).divide(BigDecimal.valueOf(20)).stripTrailingZeros()
                .toPlainString() + "s";
    }

    private static Number number(double value) {
        return value == Math.rint(value) && Math.abs(value) < Integer.MAX_VALUE ? (Number) (int) value : value;
    }
}
