package me.catalysmrl.catamines.reset;

import me.catalysmrl.catamines.rules.RuleDispatcher;
import me.catalysmrl.catamines.rules.RuleRegistry;
import me.catalysmrl.catamines.worldedit.CompiledMine;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.function.mask.ExistingBlockMask;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.function.mask.MaskIntersection;
import com.sk89q.worldedit.function.mask.Masks;
import com.sk89q.worldedit.function.mask.RegionMask;
import com.sk89q.worldedit.function.operation.Operation;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.session.ClipboardHolder;
import me.catalysmrl.catamines.api.ResetCause;
import me.catalysmrl.catamines.api.event.CataMineResetCompleteEvent;
import me.catalysmrl.catamines.api.event.CataMineResetEvent;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.model.MineDefaults;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

/**
 * Resets mines: rolls a plan, fills the regions through WorldEdit and records the result.
 * <p>
 * With FAWE the filling runs async (FAWE supports that); with plain WorldEdit it runs on the main thread.
 * Everything else (compiling, state, teleporting players) happens on the main thread.
 */
public final class MineResetter {

    public enum Result { RESET, ALREADY_RESETTING, CANCELLED }

    private final Plugin plugin;
    private final MineRegistry registry;
    private final File schematicsDir;
    private final boolean async;
    private final RuleRegistry ruleRegistry;
    private final SplittableRandom random = new SplittableRandom();
    private final Map<String, Compiled> compiled = new ConcurrentHashMap<>();
    private volatile MineDefaults defaults = MineDefaults.NONE;
    private final Map<String, Failure> failures = new ConcurrentHashMap<>();
    // Async fills still running, so shutdown can wait for them
    private final AtomicInteger runningFills = new AtomicInteger();
    private volatile boolean stopping;
    // Plain WorldEdit resets being filled over several ticks
    private final java.util.Set<SpreadFill> spreading = new java.util.LinkedHashSet<>();
    private volatile int msPerTick = 10;

    public MineResetter(Plugin plugin, MineRegistry registry, File schematicsDir, boolean async,
            RuleRegistry ruleRegistry) {
        this.plugin = plugin;
        this.registry = registry;
        this.schematicsDir = schematicsDir;
        this.async = async;
        this.ruleRegistry = ruleRegistry;
    }

    /**
     * The compiled form of a mine's current definition, cached until the definition changes. Main thread only.
     */
    /** The mine as it runs, with {@code mine-defaults} filled in, even if it can't be compiled. */
    public MineDefinition effective(Mine mine) {
        return defaults.applyTo(mine.definition());
    }

    public CompiledMine compile(Mine mine) throws CompiledMine.CompileException {
        MineDefinition definition = mine.definition();
        Compiled cached = compiled.get(mine.name());
        if (cached != null && cached.source() == definition)
            return cached.mine();
        // Failures are cached too: block breaks ask for the compiled mine all the time.
        Failure failure = failures.get(mine.name());
        if (failure != null && failure.definition() == definition)
            throw failure.exception();
        try {
            // The mine as it runs: with mine-defaults filled in
            CompiledMine fresh = CompiledMine.compile(defaults.applyTo(definition), schematicsDir, ruleRegistry,
                    plugin.getLogger());
            compiled.put(mine.name(), new Compiled(definition, fresh));
            failures.remove(mine.name());
            return fresh;
        } catch (CompiledMine.CompileException e) {
            failures.put(mine.name(), new Failure(definition, e));
            plugin.getLogger().warning("Mine " + mine.name() + " can't be used: " + String.join("; ", e.problems()));
            throw e;
        }
    }

    /**
     * Compiles every mine ahead of time. The first block/pattern parse initializes WorldEdit's registries, which
     * would otherwise cause a lag spike on the first reset. Also reports broken mines (logged by compile).
     */
    public void warmUp(java.util.Collection<Mine> mines) {
        for (Mine mine : mines) {
            try {
                compile(mine);
            } catch (CompiledMine.CompileException ignored) {
            }
        }
    }

    /** Why a mine can't be used (it's suspended: no resets, no rules), or an empty list if it's fine. */
    public java.util.List<String> problems(Mine mine) {
        try {
            compile(mine);
            return java.util.List.of();
        } catch (CompiledMine.CompileException e) {
            return e.problems();
        }
    }

    /**
     * The problems {@code definition} would have (with {@code mine-defaults} filled in), e.g. to check an edit before
     * saving it. Nothing is cached.
     */
    public java.util.List<String> check(MineDefinition definition) {
        try {
            CompiledMine.compile(defaults.applyTo(definition), schematicsDir, ruleRegistry, plugin.getLogger());
            return java.util.List.of();
        } catch (CompiledMine.CompileException e) {
            return e.problems();
        }
    }

    /** Drops cached compilations, e.g. after a reload or when a world loads (problems may be fixed now). */
    public void clearCache() {
        compiled.clear();
        failures.clear();
    }

    private record Failure(MineDefinition definition, CompiledMine.CompileException exception) {
    }

    /** @param source the mine's own definition, to notice edits ({@code mine} has the defaults filled in) */
    private record Compiled(MineDefinition source, CompiledMine mine) {
    }

    /**
     * Called on disable: starts no more resets and waits (up to {@code maxMillis}) for mines that are being filled
     * async, so a reset isn't cut off halfway.
     */
    public void shutdown(long maxMillis) {
        stopping = true;
        for (SpreadFill fill : List.copyOf(spreading))
            fill.finishNow();
        long until = System.currentTimeMillis() + maxMillis;
        synchronized (runningFills) {
            while (runningFills.get() > 0) {
                long left = until - System.currentTimeMillis();
                if (left <= 0) {
                    plugin.getLogger().warning(runningFills.get() + " mine reset(s) didn't finish before the shutdown");
                    return;
                }
                try {
                    runningFills.wait(left);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    /** How many milliseconds per tick plain WorldEdit resets may use ({@code reset-ms-per-tick} in config.yml). */
    public void setMsPerTick(int msPerTick) {
        this.msPerTick = Math.max(1, msPerTick);
    }

    /** Sets {@code mine-defaults} (from {@code config.yml}); recompiles every mine. */
    public void setDefaults(MineDefaults defaults) {
        this.defaults = defaults;
        clearCache();
    }

    /**
     * Starts a reset. Call on the main thread. The future completes on the main thread once the mine is filled;
     * it fails with {@link CompiledMine.CompileException} if the mine can't be compiled.
     */
    public CompletableFuture<Result> reset(Mine mine, ResetCause cause) {
        if (stopping || !mine.tryStartReset())
            return CompletableFuture.completedFuture(Result.ALREADY_RESETTING);

        CompletableFuture<Result> future = new CompletableFuture<>();
        CompiledMine compiledMine;
        try {
            compiledMine = compile(mine);
        } catch (CompiledMine.CompileException e) {
            mine.finishReset();
            future.completeExceptionally(e);
            return future;
        }

        // Before rolling, so a cancelled reset doesn't move cycles along
        if (!new CataMineResetEvent(mine, cause).callEvent()) {
            if (cause == ResetCause.TIMER) {
                // Wait for the next full timer cycle instead of asking again every tick
                mine.state().skipReset(System.currentTimeMillis());
                registry.saveState(mine);
            }
            mine.finishReset();
            return CompletableFuture.completedFuture(Result.CANCELLED);
        }

        // The reset counts from when it started, so the timer doesn't drift by however long filling takes
        long startedAt = System.currentTimeMillis();
        ResetPlan plan = mine.state().rollPlan(compiledMine.definition(), random);
        List<CompiledMine.CompiledStep> steps = new ArrayList<>();
        for (ResetPlan.StepRef ref : plan.steps())
            compiledMine.step(ref).ifPresent(steps::add);

        Runnable fill = () -> {
            try {
                long blocks = fill(steps);
                if (stopping) {
                    // The server is shutting down: no more main thread tasks. Keep the state (saved on disable),
                    // skip messages, rules and events.
                    mine.state().recordReset(plan, startedAt, blocks);
                    mine.finishReset();
                    return;
                }
                Bukkit.getScheduler().runTask(plugin,
                        () -> finish(mine, cause, compiledMine, plan, steps, startedAt, blocks, future));
            } catch (Throwable t) {
                if (stopping) {
                    mine.finishReset();
                    plugin.getLogger().log(Level.SEVERE, "Failed to reset mine " + mine.name(), t);
                    return;
                }
                Bukkit.getScheduler().runTask(plugin, () -> {
                    mine.finishReset();
                    plugin.getLogger().log(Level.SEVERE, "Failed to reset mine " + mine.name(), t);
                    future.completeExceptionally(t);
                });
            }
        };

        if (async) {
            runningFills.incrementAndGet();
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try {
                    fill.run();
                } finally {
                    synchronized (runningFills) {
                        runningFills.decrementAndGet();
                        runningFills.notifyAll();
                    }
                }
            });
        } else {
            new SpreadFill(mine, cause, compiledMine, plan, steps, startedAt, future).start();
        }
        return future;
    }

    private void finish(Mine mine, ResetCause cause, CompiledMine compiledMine, ResetPlan plan, List<CompiledMine.CompiledStep> steps,
            long startedAt, long blocks, CompletableFuture<Result> future) {
        mine.state().recordReset(plan, startedAt, blocks);
        registry.saveState(mine);
        mine.finishReset();
        try {
            // Before moving trapped players: rules targeting players in the mine must still find them
            if (MineSettings.on(compiledMine.definition().settings().resetMessage()))
                Broadcasts.reset(mine, compiledMine);
            RuleDispatcher.fireReset(mine, compiledMine, plan, cause);
            new CataMineResetCompleteEvent(mine, cause, plan.variants(), blocks).callEvent();
        } finally {
            moveTrappedPlayers(compiledMine, steps);
            future.complete(Result.RESET);
        }
    }

    /**
     * A plain WorldEdit reset, filled in pieces over several ticks so big mines don't freeze the server: every tick
     * fills 16x16x16 sections (step after step, in order) until {@link #msPerTick} is used up. Main thread only.
     */
    private final class SpreadFill implements Runnable {

        private final Mine mine;
        private final ResetCause cause;
        private final CompiledMine compiledMine;
        private final ResetPlan plan;
        private final List<CompiledMine.CompiledStep> steps;
        private final long startedAt;
        private final CompletableFuture<Result> future;
        private final java.util.ArrayDeque<Section> sections;
        private org.bukkit.scheduler.BukkitTask task;

        SpreadFill(Mine mine, ResetCause cause, CompiledMine compiledMine, ResetPlan plan,
                List<CompiledMine.CompiledStep> steps, long startedAt, CompletableFuture<Result> future) {
            this.mine = mine;
            this.cause = cause;
            this.compiledMine = compiledMine;
            this.plan = plan;
            this.steps = steps;
            this.startedAt = startedAt;
            this.future = future;
            this.sections = new java.util.ArrayDeque<>(sections(steps));
        }

        /** Fills the first sections right away (small mines are done at once), the rest on the next ticks. */
        void start() {
            spreading.add(this);
            run();
            if (!sections.isEmpty() && spreading.contains(this))
                task = Bukkit.getScheduler().runTaskTimer(plugin, this, 1, 1);
        }

        @Override
        public void run() {
            long until = System.nanoTime() + msPerTick * 1_000_000L;
            try {
                do {
                    Section section = sections.poll();
                    if (section != null)
                        section.fill();
                } while (!sections.isEmpty() && System.nanoTime() < until);
            } catch (Throwable t) {
                stop();
                mine.finishReset();
                plugin.getLogger().log(Level.SEVERE, "Failed to reset mine " + mine.name(), t);
                future.completeExceptionally(t);
                return;
            }
            if (sections.isEmpty()) {
                stop();
                if (stopping) {
                    // Shutting down: keep the state (saved on disable), skip messages, rules and events
                    mine.state().recordReset(plan, startedAt, countBlocks(steps));
                    mine.finishReset();
                } else {
                    finish(mine, cause, compiledMine, plan, steps, startedAt, countBlocks(steps), future);
                }
            }
        }

        /** Fills everything that's left at once (on shutdown). */
        void finishNow() {
            if (task != null)
                task.cancel();
            while (!sections.isEmpty() && spreading.contains(this))
                run();
        }

        private void stop() {
            spreading.remove(this);
            if (task != null)
                task.cancel();
        }
    }

    /** One piece of a spread reset: a step applied to one 16x16x16 section, or a whole schematic paste. */
    private record Section(CompiledMine.CompiledStep step, @Nullable CuboidRegion area,
            @Nullable List<BlockVector3> positions) {

        void fill() throws WorldEditException {
            CompiledMine.CompiledRegion region = step.region();
            try (EditSession session = WorldEdit.getInstance().newEditSessionBuilder()
                    .world(region.world()).maxBlocks(-1).build()) {
                if (area == null && positions == null) {
                    paste(session, region);
                } else if (positions != null) {
                    fillShape(session, step, positions);
                } else {
                    Mask mask = region.region() instanceof CuboidRegion ? null : new RegionMask(region.region());
                    if (step.replace() == Step.Replace.AIR) {
                        Mask air = Masks.negate(new ExistingBlockMask(session));
                        mask = mask == null ? air : new MaskIntersection(mask, air);
                    }
                    if (mask == null)
                        session.setBlocks((Region) area, step.pattern());
                    else
                        session.replaceBlocks(area, mask, step.pattern());
                }
            }
        }
    }

    /** Splits the steps into sections, step after step, so later steps still overwrite earlier ones. */
    private static List<Section> sections(List<CompiledMine.CompiledStep> steps) {
        List<Section> sections = new ArrayList<>();
        for (CompiledMine.CompiledStep step : steps) {
            CompiledMine.CompiledRegion region = step.region();
            if (step.paste() && region.schematic() != null) {
                sections.add(new Section(step, null, null)); // pasted in one go
            } else if (step.pattern() != null && region.shape() != null) {
                java.util.TreeMap<Long, List<BlockVector3>> bySection = new java.util.TreeMap<>();
                for (BlockVector3 position : region.shape())
                    bySection.computeIfAbsent(sectionKey(position.x() >> 4, position.y() >> 4, position.z() >> 4),
                            k -> new ArrayList<>()).add(position);
                bySection.values().forEach(positions -> sections.add(new Section(step, null, positions)));
            } else if (step.pattern() != null) {
                BlockVector3 min = region.region().getMinimumPoint();
                BlockVector3 max = region.region().getMaximumPoint();
                for (int sx = min.x() >> 4; sx <= max.x() >> 4; sx++)
                    for (int sz = min.z() >> 4; sz <= max.z() >> 4; sz++)
                        for (int sy = max.y() >> 4; sy >= min.y() >> 4; sy--) // top down
                            sections.add(new Section(step, new CuboidRegion(region.world(),
                                    BlockVector3.at(Math.max(min.x(), sx << 4), Math.max(min.y(), sy << 4),
                                            Math.max(min.z(), sz << 4)),
                                    BlockVector3.at(Math.min(max.x(), (sx << 4) + 15), Math.min(max.y(), (sy << 4) + 15),
                                            Math.min(max.z(), (sz << 4) + 15))), null));
            }
        }
        return sections;
    }

    private static long sectionKey(int x, int y, int z) {
        return ((long) x & 0x3FFFFF) << 42 | ((long) z & 0x3FFFFF) << 20 | ((long) y & 0xFFFFF);
    }

    private static void paste(EditSession session, CompiledMine.CompiledRegion region) throws WorldEditException {
        ClipboardHolder holder = new ClipboardHolder(region.schematic());
        holder.setTransform(region.transform());
        Operation paste = holder.createPaste(session).to(region.origin()).ignoreAirBlocks(false).build();
        Operations.complete(paste);
    }

    /** A schematic used as a shape: fill only where it has blocks. */
    private static void fillShape(EditSession session, CompiledMine.CompiledStep step, Iterable<BlockVector3> positions)
            throws WorldEditException {
        for (BlockVector3 position : positions) {
            if (step.replace() == Step.Replace.AIR && !session.getBlock(position).getBlockType().getMaterial().isAir())
                continue;
            session.setBlock(position, step.pattern().applyBlock(position));
        }
    }

    /** Fills every step in order and returns how many block positions the reset covered. */
    private static long fill(List<CompiledMine.CompiledStep> steps) throws WorldEditException {
        for (CompiledMine.CompiledStep step : steps) {
            CompiledMine.CompiledRegion region = step.region();
            try (EditSession session = WorldEdit.getInstance().newEditSessionBuilder()
                    .world(region.world()).maxBlocks(-1).build()) {
                if (step.paste() && region.schematic() != null) {
                    paste(session, region);
                } else if (step.pattern() != null && region.shape() != null) {
                    fillShape(session, step, region.shape());
                } else if (step.pattern() != null && step.replace() == Step.Replace.AIR) {
                    // Only refill mined-out spots, keep blocks that are still there
                    session.replaceBlocks(region.region(), Masks.negate(new ExistingBlockMask(session)),
                            step.pattern());
                } else if (step.pattern() != null) {
                    session.setBlocks(region.region(), step.pattern());
                }
            }
        }
        return countBlocks(steps);
    }

    /**
     * Counts positions covered by the steps that placed something, each position once: a position counts for the
     * last step whose region contains it.
     */
    static long countBlocks(List<CompiledMine.CompiledStep> steps) {
        long count = 0;
        for (int i = 0; i < steps.size(); i++) {
            CompiledMine.CompiledStep step = steps.get(i);
            if (!step.places())
                continue;
            for (BlockVector3 position : step.positions()) {
                boolean coveredLater = false;
                for (int j = i + 1; j < steps.size() && !coveredLater; j++) {
                    CompiledMine.CompiledStep later = steps.get(j);
                    coveredLater = later.places()
                            && later.region().world().getName().equals(step.region().world().getName())
                            && covers(later, position);
                }
                if (!coveredLater)
                    count++;
            }
        }
        return count;
    }

    /** Whether a step fills this position: a schematic's shape when filling one, else its whole region. */
    private static boolean covers(CompiledMine.CompiledStep step, BlockVector3 position) {
        if (!step.paste() && step.region().shape() != null)
            return step.region().shape().contains(position);
        return step.region().region().contains(position);
    }

    /**
     * Players inside a freshly filled region would suffocate. {@code settings.reset-teleport} decides: on top of the
     * region they're in, to a fixed location, or nowhere.
     */
    private static void moveTrappedPlayers(CompiledMine compiled, List<CompiledMine.CompiledStep> steps) {
        MineSettings.ResetTeleport mode = compiled.definition().settings().resetTeleport();
        if (mode == MineSettings.ResetTeleport.NONE)
            return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            Location location = player.getLocation();
            for (CompiledMine.CompiledStep step : steps) {
                if (!step.places() || !step.region().contains(location))
                    continue;
                Location target = compiled.resetTeleportLocation();
                if (mode == MineSettings.ResetTeleport.TOP || target == null) {
                    target = location.clone();
                    target.setY(step.region().region().getMaximumPoint().y() + 1);
                }
                player.teleport(target);
                break;
            }
        }
    }
}
