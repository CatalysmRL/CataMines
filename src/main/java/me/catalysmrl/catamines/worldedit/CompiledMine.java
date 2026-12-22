package me.catalysmrl.catamines.worldedit;

import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardReader;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.function.pattern.RandomPattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.transform.AffineTransform;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldedit.world.block.BaseBlock;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.engine.VeinPlanner;
import me.catalysmrl.catamines.engine.rules.Expression;
import me.catalysmrl.catamines.model.BlockEntry;
import me.catalysmrl.catamines.model.Drops;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.RegionDefinition;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.rules.CompiledDrops;
import me.catalysmrl.catamines.rules.CompiledRule;
import me.catalysmrl.catamines.rules.CompiledRules;
import me.catalysmrl.catamines.rules.RuleRegistry;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;

/**
 * A mine definition turned into WorldEdit objects: regions with their worlds, and a pattern (or schematic) per
 * step. Built on the main thread, then safe to use from a reset thread (nothing in it changes).
 */
public final class CompiledMine {

    /**
     * A region ready to fill. For schematic regions, {@code schematic} is set, {@code region} is its bounds and
     * {@code shape} the world positions of its non-air blocks (what a step with blocks or a pattern fills).
     */
    public record CompiledRegion(String name, World world, Region region, @Nullable Clipboard schematic,
            @Nullable AffineTransform transform, @Nullable BlockVector3 origin, @Nullable Set<BlockVector3> shape) {

        public boolean contains(Location location) {
            return location.getWorld() != null && location.getWorld().getName().equals(world.getName())
                    && region.contains(BlockVector3.at(location.getBlockX(), location.getBlockY(), location.getBlockZ()));
        }
    }

    /**
     * What a step does: paste the region's schematic ({@code paste}), or fill with {@code pattern} (the region, or
     * a schematic region's shape). {@code pattern} is null for an empty block list: the step places nothing.
     */
    public record CompiledStep(CompiledRegion region, @Nullable Pattern pattern, Step.Refill refill, boolean paste) {

        /**
         * The step for one reset: with {@code vein:} blocks, a pattern with new veins. The step itself picks every
         * block on its own, like for one that grows back.
         */
        public CompiledStep forReset(long seed) {
            return pattern instanceof VeinPattern veins
                    ? new CompiledStep(region, veins.planned(region.region(), region.shape(), seed), refill, paste)
                    : this;
        }

        /** Whether the step places anything. */
        public boolean places() {
            return paste || pattern != null;
        }

        /**
         * The positions it leaves a block at: a schematic's shape (its non-air blocks, also when pasting it as it is,
         * since the air it pastes isn't a block), else the whole region.
         */
        public Iterable<BlockVector3> positions() {
            return region.shape() != null ? region.shape() : region.region();
        }
    }

    private final MineDefinition definition;
    private final Map<String, CompiledRegion> regions;
    private final Map<ResetPlan.StepRef, CompiledStep> steps;
    private final CompiledRules rules;
    private final List<CompiledRule.Condition> breakRequires;
    private final @Nullable Location resetTeleportLocation;
    private final List<CompiledDrops> extraDrops;
    private final CompiledRules.Audience messagesTo;
    private final CompiledRules.Audience countdownTo;

    private CompiledMine(MineDefinition definition, Map<String, CompiledRegion> regions,
            Map<ResetPlan.StepRef, CompiledStep> steps, CompiledRules rules,
            List<CompiledRule.Condition> breakRequires, @Nullable Location resetTeleportLocation,
            List<CompiledDrops> extraDrops, CompiledRules.Audience messagesTo, CompiledRules.Audience countdownTo) {
        this.definition = definition;
        this.regions = regions;
        this.steps = steps;
        this.rules = rules;
        this.breakRequires = breakRequires;
        this.resetTeleportLocation = resetTeleportLocation;
        this.extraDrops = extraDrops;
        this.messagesTo = messagesTo;
        this.countdownTo = countdownTo;
    }

    public MineDefinition definition() {
        return definition;
    }

    public CompiledRules rules() {
        return rules;
    }

    /** Who gets the warnings and the reset message ({@code settings.messages-to}). */
    public CompiledRules.Audience messagesTo() {
        return messagesTo;
    }

    /** Who sees the countdown ({@code settings.countdown-to}). */
    public CompiledRules.Audience countdownTo() {
        return countdownTo;
    }

    /** The mine's own {@code drops:} and {@code mine-defaults.drops}: for every block of the mine. */
    public List<CompiledDrops> extraDrops() {
        return extraDrops;
    }

    /** {@code settings.break-requires}, compiled. */
    public List<CompiledRule.Condition> breakRequires() {
        return breakRequires;
    }

    /** {@code settings.reset-teleport-location}, or null if not set. */
    public @Nullable Location resetTeleportLocation() {
        return resetTeleportLocation == null ? null : resetTeleportLocation.clone();
    }

    public Map<String, CompiledRegion> regions() {
        return regions;
    }

    public Optional<CompiledStep> step(ResetPlan.StepRef ref) {
        return Optional.ofNullable(steps.get(ref));
    }

    /** Whether the location is inside any region of this mine. */
    public boolean contains(Location location) {
        return contains(location, List.of());
    }

    /** Whether the location is inside any of these regions of this mine (all of them if {@code only} is empty). */
    public boolean contains(Location location, Collection<String> only) {
        for (CompiledRegion region : regions.values()) {
            if ((only.isEmpty() || only.contains(region.name())) && region.contains(location))
                return true;
        }
        return false;
    }

    /**
     * Whether the location is within {@code distance} blocks of the mine: inside the bounding box of any region,
     * grown by {@code distance} in every direction. Includes everything inside the mine.
     */
    public boolean isNear(Location location, double distance) {
        return isNear(location, distance, List.of());
    }

    /** {@link #isNear(Location, double)} for only these regions (all of them if {@code only} is empty). */
    public boolean isNear(Location location, double distance, Collection<String> only) {
        if (location.getWorld() == null)
            return false;
        for (CompiledRegion region : regions.values()) {
            if (!only.isEmpty() && !only.contains(region.name()))
                continue;
            if (!region.world().getName().equals(location.getWorld().getName()))
                continue;
            BlockVector3 min = region.region().getMinimumPoint();
            BlockVector3 max = region.region().getMaximumPoint();
            // max + 1: a block at max covers up to max + 1 in world coordinates
            if (location.getX() >= min.x() - distance && location.getX() <= max.x() + 1 + distance
                    && location.getY() >= min.y() - distance && location.getY() <= max.y() + 1 + distance
                    && location.getZ() >= min.z() - distance && location.getZ() <= max.z() + 1 + distance)
                return true;
        }
        return false;
    }

    /** Blocks from the location to the nearest region's bounding box (0 inside it), infinite in another world. */
    public double distance(Location location) {
        double best = Double.POSITIVE_INFINITY;
        if (location.getWorld() == null)
            return best;
        for (CompiledRegion region : regions.values()) {
            if (!region.world().getName().equals(location.getWorld().getName()))
                continue;
            BlockVector3 min = region.region().getMinimumPoint();
            BlockVector3 max = region.region().getMaximumPoint();
            double dx = Math.max(0, Math.max(min.x() - location.getX(), location.getX() - (max.x() + 1)));
            double dy = Math.max(0, Math.max(min.y() - location.getY(), location.getY() - (max.y() + 1)));
            double dz = Math.max(0, Math.max(min.z() - location.getZ(), location.getZ() - (max.z() + 1)));
            best = Math.min(best, Math.max(dx, Math.max(dy, dz))); // the same box measure as isNear
        }
        return best;
    }

    /**
     * Standing spot on top of the mine: the middle of all its regions (in the first region's world), one block above
     * the highest point.
     */
    public Location topCenter() {
        return topCenter(null);
    }

    /** Like {@link #topCenter()}, but of one region ({@code null}: all of them). */
    public Location topCenter(@Nullable String only) {
        Collection<CompiledRegion> chosen = only == null || !regions.containsKey(only) ? regions.values()
                : List.of(regions.get(only));
        World world = chosen.iterator().next().world();
        BlockVector3 min = null;
        BlockVector3 max = null;
        for (CompiledRegion region : chosen) {
            if (!region.world().getName().equals(world.getName()))
                continue;
            min = min == null ? region.region().getMinimumPoint() : min.getMinimum(region.region().getMinimumPoint());
            max = max == null ? region.region().getMaximumPoint() : max.getMaximum(region.region().getMaximumPoint());
        }
        return new Location(BukkitAdapter.adapt(world), (min.x() + max.x()) / 2 + 0.5, max.y() + 1,
                (min.z() + max.z()) / 2 + 0.5);
    }

    /** A mine that can't be used: missing worlds, invalid blocks or patterns, missing schematics. */
    public static class CompileException extends Exception {
        private final List<String> problems;

        public CompileException(String mine, List<String> problems) {
            super(mine + ": " + String.join("; ", problems));
            this.problems = List.copyOf(problems);
        }

        public List<String> problems() {
            return problems;
        }
    }

    /**
     * Builds the WorldEdit objects. Must run on the main thread (looks up worlds).
     *
     * @param schematicsDir folder that {@code schematic} regions' files are relative to
     * @param defaultDrops  {@code mine-defaults.drops}, on top of the mine's own
     * @param ruleRegistry  actions, targeters and conditions that rules may use
     */
    public static CompiledMine compile(MineDefinition mine, Drops defaultDrops, File schematicsDir,
            RuleRegistry ruleRegistry, Logger logger) throws CompileException {
        List<String> problems = new ArrayList<>();

        Map<String, CompiledRegion> regions = new LinkedHashMap<>();
        mine.regions().forEach((name, definition) -> {
            String path = "regions." + name;
            org.bukkit.World bukkitWorld = Bukkit.getWorld(definition.world());
            if (bukkitWorld == null) {
                problems.add(path + ".world: world '" + definition.world() + "' isn't loaded");
                return;
            }
            World world = BukkitAdapter.adapt(bukkitWorld);
            if (definition instanceof RegionDefinition.Schematic schematic) {
                CompiledRegion compiled = schematic(name, schematic, world, schematicsDir, problems, path);
                if (compiled != null)
                    regions.put(name, compiled);
            } else {
                regions.put(name, new CompiledRegion(name, world, Regions.toWorldEdit(definition, world), null, null, null,
                        null));
            }
        });

        Map<ResetPlan.StepRef, CompiledStep> steps = new HashMap<>();
        mine.variants().forEach((variantName, variant) -> {
            for (int i = 0; i < variant.steps().size(); i++) {
                Step step = variant.steps().get(i);
                String path = "variants." + variantName + ".steps[" + i + "]";
                CompiledRegion region = regions.get(step.region());
                if (region == null)
                    continue; // its region already has a problem
                Pattern pattern = pattern(step.content(), region.world(), problems, path);
                steps.put(new ResetPlan.StepRef(variantName, i), new CompiledStep(region, pattern, step.refill(),
                        step.content() instanceof Step.Schematic));
            }
        });

        World defaultWorld = regions.values().stream().map(CompiledRegion::world).findFirst().orElse(null);
        CompiledRules rules = CompiledRules.compile(mine, ruleRegistry,
                region -> regions.containsKey(region) ? regions.get(region).world() : null, defaultWorld, logger,
                problems);
        List<CompiledRule.Condition> breakRequires = CompiledRules.compileConditions(
                mine.settings().breakRequiresOrEmpty(), "settings.break-requires", ruleRegistry, logger, problems);
        List<CompiledDrops> extraDrops = new ArrayList<>();
        CompiledDrops own = CompiledRules.compileDrops(mine.drops(), "drops", ruleRegistry, logger, problems);
        if (own != null)
            extraDrops.add(own);
        CompiledDrops defaults = CompiledRules.compileDrops(defaultDrops, "mine-defaults.drops (config.yml)",
                ruleRegistry, logger, problems);
        if (defaults != null)
            extraDrops.add(defaults);
        CompiledRules.Audience messagesTo = CompiledRules.compileTargeter(
                Objects.requireNonNullElse(mine.settings().messagesTo(), MineSettings.NEAR_DEFAULT),
                "settings.messages-to", ruleRegistry, logger, problems);
        CompiledRules.Audience countdownTo = CompiledRules.compileTargeter(
                Objects.requireNonNullElse(mine.settings().countdownTo(), MineSettings.NEAR_DEFAULT),
                "settings.countdown-to", ruleRegistry, logger, problems);

        Location teleport = null;
        String multiplier = mine.settings().dropMultiplier();
        if (multiplier != null) {
            try {
                if (Expression.parse(multiplier).isCondition())
                    problems.add("settings.drop-multiplier: '" + multiplier + "' must be a number or math, not a comparison");
            } catch (Expression.ExpressionException e) {
                problems.add("settings.drop-multiplier: '" + multiplier + "' isn't valid math (" + e.getMessage() + ")");
            }
        }
        MineSettings.Position position = mine.settings().resetTeleportLocation();
        boolean toLocation = mine.settings().resetTeleport() == MineSettings.ResetTeleport.LOCATION;
        if (toLocation && position == null)
            problems.add("settings.reset-teleport-location: is required when reset-teleport is location");
        if (toLocation && position != null) {
            org.bukkit.World world = Bukkit.getWorld(position.world());
            if (world == null)
                problems.add("settings.reset-teleport-location.world: world '" + position.world() + "' isn't loaded");
            else
                teleport = new Location(world, position.x(), position.y(), position.z(), position.yaw(), position.pitch());
        }

        for (int i = 0; i < mine.blockSettings().size(); i++) {
            String block = mine.blockSettings().get(i).block();
            try {
                BaseBlockParser.parse(block);
            } catch (InputParseException | IllegalArgumentException e) {
                problems.add("block-settings[" + i + "].block: '" + block + "' isn't a valid block (" + e.getMessage()
                        + ")");
            }
        }

        if (!problems.isEmpty())
            throw new CompileException(mine.name(), problems);
        return new CompiledMine(mine, regions, steps, rules, breakRequires, teleport, List.copyOf(extraDrops), messagesTo,
                countdownTo);
    }

    private static @Nullable Pattern pattern(Step.Content content, World world, List<String> problems, String path) {
        return switch (content) {
            case Step.Schematic ignored -> null;
            case Step.Blocks blocks -> {
                if (blocks.entries().isEmpty())
                    yield null;
                RandomPattern random = new RandomPattern();
                List<BaseBlock> parsed = new ArrayList<>();
                for (int i = 0; i < blocks.entries().size(); i++) {
                    BlockEntry entry = blocks.entries().get(i);
                    try {
                        BaseBlock block = BaseBlockParser.parse(entry.block());
                        random.add(block, entry.weight());
                        parsed.add(block);
                    } catch (InputParseException | IllegalArgumentException e) {
                        problems.add(path + ".blocks[" + i + "].block: '" + entry.block() + "' isn't a valid block ("
                                + e.getMessage() + ")");
                    }
                }
                yield VeinPlanner.hasVeins(blocks.entries()) && parsed.size() == blocks.entries().size()
                        ? new VeinPattern(blocks.entries(), parsed) : random;
            }
            case Step.Pattern p -> {
                try {
                    yield parsePattern(p.pattern(), world);
                } catch (InputParseException | RuntimeException e) {
                    problems.add(path + ".pattern: '" + p.pattern() + "' isn't a valid pattern (" + e.getMessage() + ")");
                    yield null;
                }
            }
        };
    }

    /** Parses a WorldEdit pattern like {@code //set} does. @param world the world it's used in, if loaded */
    public static Pattern parsePattern(String pattern, @Nullable World world) throws InputParseException {
        ParserContext context = new ParserContext();
        if (world != null) {
            context.setWorld(world);
            context.setExtent(world);
        }
        context.setRestricted(false);
        context.setPreferringWildcard(false);
        return WorldEdit.getInstance().getPatternFactory().parseFromInput(pattern, context);
    }

    /** Why {@code pattern} can't be used in the world {@code worldName}, or null if it can. */
    public static @Nullable String patternProblem(String pattern, String worldName) {
        org.bukkit.World bukkitWorld = Bukkit.getWorld(worldName);
        try {
            parsePattern(pattern, bukkitWorld == null ? null : BukkitAdapter.adapt(bukkitWorld));
            return null;
        } catch (InputParseException | RuntimeException e) {
            return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        }
    }

    /** The blocks a region covers (for schematics their bounds), or null if it can't be made. */
    public static @Nullable Region shape(RegionDefinition definition, org.bukkit.World world, File schematicsDir) {
        World adapted = BukkitAdapter.adapt(world);
        try {
            if (!(definition instanceof RegionDefinition.Schematic schematic))
                return Regions.toWorldEdit(definition, adapted);
            CompiledRegion compiled = schematic("", schematic, adapted, schematicsDir, new ArrayList<>(), "");
            return compiled == null ? null : compiled.region();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static @Nullable CompiledRegion schematic(String name, RegionDefinition.Schematic definition, World world,
            File schematicsDir, List<String> problems, String path) {
        File file = new File(schematicsDir, definition.file());
        ClipboardFormat format = ClipboardFormats.findByFile(file);
        if (!file.isFile() || format == null) {
            problems.add(path + ".file: '" + definition.file() + "' isn't a schematic in " + schematicsDir.getName() + "/");
            return null;
        }
        Clipboard clipboard;
        try (ClipboardReader reader = format.getReader(new FileInputStream(file))) {
            clipboard = reader.read();
        } catch (IOException | RuntimeException e) {
            problems.add(path + ".file: can't read '" + definition.file() + "': " + e.getMessage());
            return null;
        }

        BlockVector3 origin = Regions.vec(definition.origin());
        AffineTransform transform = new AffineTransform().rotateY(-definition.rotate());
        return new CompiledRegion(name, world, pastedBounds(clipboard, transform, origin, world), clipboard,
                transform, origin, shape(clipboard, transform, origin));
    }

    /** World positions of a pasted schematic's non-air blocks. */
    private static Set<BlockVector3> shape(Clipboard clipboard, AffineTransform transform,
            BlockVector3 origin) {
        Set<BlockVector3> shape = new HashSet<>();
        for (BlockVector3 position : clipboard.getRegion()) {
            if (clipboard.getBlock(position).getBlockType().getMaterial().isAir())
                continue;
            shape.add(transform.apply(position.subtract(clipboard.getOrigin()).toVector3()).toBlockPoint().add(origin));
        }
        return Set.copyOf(shape);
    }

    /** Where a pasted schematic ends up: its clipboard bounds, rotated around the clipboard origin, moved to origin. */
    private static Region pastedBounds(Clipboard clipboard, AffineTransform transform, BlockVector3 origin,
            World world) {
        BlockVector3 min = clipboard.getMinimumPoint().subtract(clipboard.getOrigin());
        BlockVector3 max = clipboard.getMaximumPoint().subtract(clipboard.getOrigin());
        BlockVector3 a = transform.apply(min.toVector3()).toBlockPoint().add(origin);
        BlockVector3 b = transform.apply(max.toVector3()).toBlockPoint().add(origin);
        return new CuboidRegion(world, a.getMinimum(b), a.getMaximum(b));
    }
}
