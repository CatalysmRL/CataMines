package me.catalysmrl.catamines.reset;

import me.catalysmrl.catamines.rules.RuleDispatcher;
import me.catalysmrl.catamines.rules.RuleRegistry;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import me.catalysmrl.catamines.worldedit.CutRegion;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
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
import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.api.ResetCause;
import me.catalysmrl.catamines.api.event.CataMineResetCompleteEvent;
import me.catalysmrl.catamines.api.event.CataMineResetEvent;
import me.catalysmrl.catamines.apiimpl.MineView;
import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.model.MineDefaults;
import me.catalysmrl.catamines.model.MineDefinition;
import me.catalysmrl.catamines.model.MineSettings;
import me.catalysmrl.catamines.model.Step;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.MineRegistry;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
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
    private volatile boolean stopping;
    // Plain WorldEdit resets being filled over several ticks
    private final Set<SpreadFill> spreading = new LinkedHashSet<>();
    // Resets with a reset-style, filling a piece per tick
    private final Set<StyledRun> styled = ConcurrentHashMap.newKeySet();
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
            CompiledMine fresh = CompiledMine.compile(defaults.applyTo(definition), defaults.drops(), schematicsDir,
                    ruleRegistry, plugin.getLogger());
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
    public void warmUp(Collection<Mine> mines) {
        for (Mine mine : mines) {
            try {
                compile(mine);
            } catch (CompiledMine.CompileException ignored) {
            }
        }
    }

    /** Why a mine can't be used (it's suspended: no resets, no rules), or an empty list if it's fine. */
    public List<String> problems(Mine mine) {
        try {
            compile(mine);
            return List.of();
        } catch (CompiledMine.CompileException e) {
            return e.problems();
        }
    }

    /**
     * The problems {@code definition} would have (with {@code mine-defaults} filled in), e.g. to check an edit before
     * saving it. Nothing is cached.
     */
    public List<String> check(MineDefinition definition) {
        try {
            CompiledMine.compile(defaults.applyTo(definition), defaults.drops(), schematicsDir, ruleRegistry,
                    plugin.getLogger());
            return List.of();
        } catch (CompiledMine.CompileException e) {
            return e.problems();
        }
    }

    /**
     * The plan the mine's next reset will fill (unless it's forced to a variant), rolled now if it wasn't yet. Main
     * thread only.
     */
    public ResetPlan nextPlan(Mine mine) {
        return mine.state().nextPlan(mine.definition(), random);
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
     * Called on disable: starts no more resets and stops the ones still running, without waiting for them. Waiting
     * would hold up the shutdown, and with FAWE it can't even help: FAWE needs the main thread to finish. A mine
     * left half filled is filled again by its next reset.
     */
    /** How long {@link #shutdown()} waits for running async fills. */
    private static final long SHUTDOWN_WAIT_MILLIS = 3000;
    private final AtomicInteger asyncRunning = new AtomicInteger();

    public void shutdown() {
        stopping = true;
        for (SpreadFill fill : List.copyOf(spreading))
            fill.stop();
        for (StyledRun run : List.copyOf(styled))
            run.stop();
        // Let fills that are running finish (bounded: a FAWE fill may wait for the main thread, which waits here)
        long until = System.currentTimeMillis() + SHUTDOWN_WAIT_MILLIS;
        synchronized (asyncRunning) {
            while (asyncRunning.get() > 0) {
                long left = until - System.currentTimeMillis();
                if (left <= 0) {
                    plugin.getLogger().warning("A mine was still filling when the server stopped; its next reset fills it again");
                    break;
                }
                try {
                    asyncRunning.wait(left);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    /** Async work counted in {@link #asyncRunning}, so {@link #shutdown()} can wait for it. Skipped once stopping. */
    private Runnable counted(Runnable work) {
        return () -> {
            asyncRunning.incrementAndGet();
            try {
                if (!stopping)
                    work.run();
            } finally {
                synchronized (asyncRunning) {
                    if (asyncRunning.decrementAndGet() == 0)
                        asyncRunning.notifyAll();
                }
            }
        };
    }

    /** How many milliseconds per tick plain WorldEdit resets may use ({@code reset-ms-per-tick} in config.yml). */
    public void setMsPerTick(int msPerTick) {
        this.msPerTick = Math.max(1, msPerTick);
    }

    /** {@code mine-defaults} of {@code config.yml}, with the hologram defaults and presets of {@code holograms.yml}. */
    public MineDefaults defaults() {
        return defaults;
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
        return reset(mine, cause, null);
    }

    /**
     * Like {@link #reset(Mine, ResetCause)}, but fills {@code variant} (it must exist) instead of the variant rolled
     * for the next reset. That roll stays for the reset after this one.
     */
    public CompletableFuture<Result> reset(Mine mine, ResetCause cause, @Nullable String variant) {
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
        if (!new CataMineResetEvent(MineView.of(mine), cause).callEvent()) {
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
        ResetPlan plan = variant != null && compiledMine.definition().variants().containsKey(variant)
                ? mine.state().rollVariant(compiledMine.definition(), variant, random)
                : mine.state().takeNextPlan(compiledMine.definition(), random);
        mine.placing(plan);
        List<CompiledMine.CompiledStep> steps = new ArrayList<>();
        for (ResetPlan.StepRef ref : plan.steps())
            compiledMine.step(ref).ifPresent(step -> steps.add(step.forReset(random.nextLong())));
        begin(mine, plan, startedAt);

        // A reset-style fills a piece per tick, while someone is there to see it
        MineSettings settings = compiledMine.definition().settings();
        if (settings.resetStyle() != null && settings.resetStyle() != MineSettings.ResetStyle.INSTANT
                && watched(compiledMine)) {
            Duration time = settings.resetTime() == null ? Duration.ofSeconds(3)
                    : settings.resetTime();
            new StyledRun(mine, cause, compiledMine, plan, steps, startedAt, future, new StyledFill(steps,
                    settings.resetStyle(), (int) (time.toMillis() / 50), random.nextLong())).start();
            return future;
        }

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
                        () -> finish(mine, cause, compiledMine, plan, steps, startedAt, blocks, future, true));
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
            Bukkit.getScheduler().runTaskAsynchronously(plugin, counted(fill));
        } else {
            new SpreadFill(mine, cause, compiledMine, plan, steps, startedAt, future).start();
        }
        return future;
    }

    /**
     * The reset starts: the timer starts over from here (so countdowns don't wait for the filling) and the next reset
     * is rolled. Main thread.
     */
    private void begin(Mine mine, ResetPlan plan, long startedAt) {
        mine.state().resetStarted(startedAt);
        nextPlan(mine); // roll the next reset now, so warnings and placeholders can tell what comes
        registry.saveState(mine);
    }

    /**
     * The mine is filled: blocks left, the reset message and {@code on-reset} rules (they see the new blocks), glow.
     * Main thread.
     */
    private void finish(Mine mine, ResetCause cause, CompiledMine compiledMine, ResetPlan plan, List<CompiledMine.CompiledStep> steps,
            long startedAt, long blocks, CompletableFuture<Result> future, boolean moveTrapped) {
        mine.state().recordReset(plan, startedAt, blocks);
        registry.saveState(mine);
        mine.finishReset();
        try {
            // Before moving trapped players: rules targeting players in the mine must still find them
            if (MineSettings.on(compiledMine.definition().settings().resetMessage()))
                Broadcasts.reset(mine, compiledMine);
            if (plugin instanceof CataMines cataMines && cataMines.getMineMobs() != null)
                cataMines.getMineMobs().reset(mine);
            RuleDispatcher.fireReset(mine, compiledMine, plan, cause);
            if (plugin instanceof CataMines cataMines && cataMines.getBlockHealth() != null)
                cataMines.getBlockHealth().reset(mine);
            if (plugin instanceof CataMines cataMines)
                cataMines.refreshGlow(mine);
            new CataMineResetCompleteEvent(MineView.of(mine), cause, plan.variants(), blocks).callEvent();
        } finally {
            if (moveTrapped) // spread resets move them while filling
                moveTrappedPlayers(compiledMine, steps);
            future.complete(Result.RESET);
        }
    }

    /**
     * A plain WorldEdit reset, filled in pieces over several ticks so big mines don't freeze the server: every tick
     * fills 16x16x16 sections (step after step, in order) until {@link #msPerTick} is used up. The chunks of the next
     * sections are loaded in the background first and kept loaded until the reset is done, so a section never waits
     * for a chunk to load from disk. Players are moved out of a section as soon as it's filled. Main thread only.
     */
    private final class SpreadFill implements Runnable {

        /** How many sections ahead chunks are loaded. */
        private static final int LOOKAHEAD = 256;
        /** How many chunks may be loading at once. */
        private static final int MAX_LOADING = 16;

        private final Mine mine;
        private final ResetCause cause;
        private final CompiledMine compiledMine;
        private final ResetPlan plan;
        private final List<CompiledMine.CompiledStep> steps;
        private final long startedAt;
        private final CompletableFuture<Result> future;
        private final List<Section> sections;
        /** The chunks of each section whose chunks were asked for (same order as {@link #sections}). */
        private final List<List<ChunkRef>> sectionChunks = new ArrayList<>();
        /** The next section to fill. */
        private int next;
        /** Chunks asked for, and those loaded and held by a ticket. */
        private final Set<ChunkRef> requested = new HashSet<>();
        private final Set<ChunkRef> ready = new HashSet<>();
        private volatile BukkitTask task;
        private boolean done;

        SpreadFill(Mine mine, ResetCause cause, CompiledMine compiledMine, ResetPlan plan,
                List<CompiledMine.CompiledStep> steps, long startedAt, CompletableFuture<Result> future) {
            this.mine = mine;
            this.cause = cause;
            this.compiledMine = compiledMine;
            this.plan = plan;
            this.steps = steps;
            this.startedAt = startedAt;
            this.future = future;
            this.sections = sections(steps);
        }

        /** Fills the first sections right away (small, loaded mines are done at once), the rest on the next ticks. */
        void start() {
            spreading.add(this);
            run();
            if (next < sections.size() && spreading.contains(this))
                task = Bukkit.getScheduler().runTaskTimer(plugin, this, 1, 1);
        }

        @Override
        public void run() {
            requestChunks();
            List<Section> filled = new ArrayList<>();
            long until = System.nanoTime() + msPerTick * 1_000_000L;
            try {
                do {
                    if (next >= sectionChunks.size() || !ready.containsAll(sectionChunks.get(next)))
                        break; // its chunks are still loading
                    Section section = sections.get(next++);
                    section.fill();
                    filled.add(section);
                } while (next < sections.size() && System.nanoTime() < until);
            } catch (Throwable t) {
                stop();
                mine.finishReset();
                plugin.getLogger().log(Level.SEVERE, "Failed to reset mine " + mine.name(), t);
                future.completeExceptionally(t);
                return;
            }
            if (!stopping)
                moveOutOf(compiledMine, steps, filled);
            if (next >= sections.size()) {
                long blocks = countBlocks(steps); // while the chunks are still held
                stop();
                if (stopping) {
                    // Shutting down: keep the state (saved on disable), skip messages, rules and events
                    mine.state().recordReset(plan, startedAt, blocks);
                    mine.finishReset();
                } else {
                    finish(mine, cause, compiledMine, plan, steps, startedAt, blocks, future, false);
                }
            }
        }

        /** Asks for the chunks of the next sections to be loaded in the background, a few at a time. */
        private void requestChunks() {
            if (stopping)
                return;
            int loading = requested.size() - ready.size();
            while (loading < MAX_LOADING && sectionChunks.size() < sections.size()
                    && sectionChunks.size() < next + LOOKAHEAD) {
                List<ChunkRef> chunks = sections.get(sectionChunks.size()).chunks();
                sectionChunks.add(chunks);
                for (ChunkRef chunk : chunks) {
                    if (!requested.add(chunk))
                        continue;
                    loading++;
                    chunk.world().getChunkAtAsync(chunk.x(), chunk.z(), true).whenComplete((loaded, error) -> {
                        if (done)
                            return;
                        // Hold it until the reset is done (a failed load is loaded by the fill itself)
                        if (error == null)
                            chunk.world().addPluginChunkTicket(chunk.x(), chunk.z(), plugin);
                        ready.add(chunk);
                    });
                }
            }
        }

        /** Fills everything that's left at once (on shutdown). */
        private void stop() {
            done = true;
            spreading.remove(this);
            if (task != null)
                task.cancel();
            for (ChunkRef chunk : requested)
                chunk.world().removePluginChunkTicket(chunk.x(), chunk.z(), plugin);
        }
    }

    private record ChunkRef(World world, int x, int z) {
    }

    /** How close someone must be for a reset-style to be used; without anyone around the mine fills at once. */
    private static final double WATCH_DISTANCE = 96;

    private static boolean watched(CompiledMine compiled) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (compiled.isNear(player.getLocation(), WATCH_DISTANCE))
                return true;
        }
        return false;
    }

    /**
     * Runs a {@link StyledFill}: a window per tick, on the main thread or (FAWE) async. If filling a window takes
     * longer than a tick, the next one waits, so the reset only gets slower, never overlaps. Players are moved out
     * of each window on the main thread right after it's filled.
     */
    private final class StyledRun implements Runnable {

        private final Mine mine;
        private final ResetCause cause;
        private final CompiledMine compiledMine;
        private final ResetPlan plan;
        private final List<CompiledMine.CompiledStep> steps;
        private final long startedAt;
        private final CompletableFuture<Result> future;
        private final StyledFill fill;
        private final AtomicBoolean busy = new AtomicBoolean();
        private int tick;
        private volatile boolean done;
        private BukkitTask task;

        StyledRun(Mine mine, ResetCause cause, CompiledMine compiledMine, ResetPlan plan,
                List<CompiledMine.CompiledStep> steps, long startedAt, CompletableFuture<Result> future,
                StyledFill fill) {
            this.mine = mine;
            this.cause = cause;
            this.compiledMine = compiledMine;
            this.plan = plan;
            this.steps = steps;
            this.startedAt = startedAt;
            this.future = future;
            this.fill = fill;
        }

        void start() {
            styled.add(this);
            task = async ? Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, counted(this), 0, fill.period())
                    : Bukkit.getScheduler().runTaskTimer(plugin, this, 0, fill.period());
            if (done) // finished before the task was stored, so stop() couldn't cancel it
                task.cancel();
        }

        @Override
        public void run() {
            if (done || !busy.compareAndSet(false, true))
                return; // finished, or the last window is still being filled
            try {
                if (stopping) {
                    stop(); // a mine left half filled is filled again by its next reset
                    return;
                }
                StyledFill.Window window = fill.window(tick);
                if (window != null) {
                    fill.fill(window);
                    onMain(() -> moveOutOf(window));
                }
                if (++tick >= fill.ticks()) {
                    long blocks = countBlocks(steps);
                    stop();
                    onMain(() -> finish(mine, cause, compiledMine, plan, steps, startedAt, blocks, future, true));
                }
            } catch (Throwable t) {
                stop();
                onMain(() -> {
                    mine.finishReset();
                    plugin.getLogger().log(Level.SEVERE, "Failed to reset mine " + mine.name(), t);
                    future.completeExceptionally(t);
                });
            } finally {
                busy.set(false);
            }
        }

        void stop() {
            done = true;
            styled.remove(this);
            if (task != null)
                task.cancel();
        }

        private void onMain(Runnable action) {
            if (stopping)
                return;
            if (Bukkit.isPrimaryThread())
                action.run();
            else
                Bukkit.getScheduler().runTask(plugin, action);
        }

        /**
         * Players whose feet or head are in blocks this window placed: lifted onto the new layer when rising (with
         * {@code reset-teleport: top}), else moved like after any reset.
         */
        private void moveOutOf(StyledFill.Window window) {
            MineSettings.ResetTeleport mode = compiledMine.definition().settings().resetTeleport();
            if (mode == MineSettings.ResetTeleport.NONE)
                return;
            for (Player player : Bukkit.getOnlinePlayers()) {
                Location location = player.getLocation();
                BlockVector3 feet = BlockVector3.at(location.getBlockX(), location.getBlockY(), location.getBlockZ());
                BlockVector3 head = feet.add(0, 1, 0);
                for (CompiledMine.CompiledStep step : steps) {
                    if (!step.places() || !step.region().world().getName().equals(location.getWorld().getName()))
                        continue;
                    boolean inside = window.contains(feet) && covers(step, feet)
                            || window.contains(head) && covers(step, head);
                    if (!inside)
                        continue;
                    if (fill.style() == MineSettings.ResetStyle.RISING && mode == MineSettings.ResetTeleport.TOP) {
                        Location lifted = location.clone();
                        lifted.setY(window.max() + 1);
                        player.teleport(lifted);
                    } else {
                        player.teleport(teleportTarget(compiledMine, steps, step, location));
                    }
                    break;
                }
            }
        }
    }

    /** One piece of a spread reset: a step applied to one 16x16x16 section, or a whole schematic paste. */
    private record Section(CompiledMine.CompiledStep step, @Nullable CuboidRegion area,
            @Nullable List<BlockVector3> positions) {

        /** The blocks it may change. */
        BlockVector3 min() {
            if (area != null)
                return area.getMinimumPoint();
            if (positions != null)
                return BlockVector3.at(positions.getFirst().x() >> 4 << 4, positions.getFirst().y() >> 4 << 4,
                        positions.getFirst().z() >> 4 << 4);
            return step.region().region().getMinimumPoint();
        }

        BlockVector3 max() {
            if (area != null)
                return area.getMaximumPoint();
            if (positions != null)
                return min().add(15, 15, 15);
            return step.region().region().getMaximumPoint();
        }

        /** Its chunks and the ones around them (placing a block updates its neighbors). */
        List<ChunkRef> chunks() {
            World world = BukkitAdapter.adapt(step.region().world());
            BlockVector3 min = min();
            BlockVector3 max = max();
            List<ChunkRef> chunks = new ArrayList<>();
            for (int x = (min.x() >> 4) - 1; x <= (max.x() >> 4) + 1; x++)
                for (int z = (min.z() >> 4) - 1; z <= (max.z() >> 4) + 1; z++)
                    chunks.add(new ChunkRef(world, x, z));
            return chunks;
        }

        /** Whether filling it puts a block at {@code position}. */
        boolean fills(BlockVector3 position) {
            if (!step.places() || !position.containedWithin(min(), max()))
                return false;
            return area != null || covers(step, position);
        }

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
                    if (step.refill() == Step.Refill.AIR) {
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
                TreeMap<Long, List<BlockVector3>> bySection = new TreeMap<>();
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

    static void paste(EditSession session, CompiledMine.CompiledRegion region) throws WorldEditException {
        ClipboardHolder holder = new ClipboardHolder(region.schematic());
        holder.setTransform(region.transform());
        Operation paste = holder.createPaste(session).to(region.origin()).ignoreAirBlocks(false).build();
        Operations.complete(paste);
    }

    /** A schematic used as a shape: fill only where it has blocks. */
    static void fillShape(EditSession session, CompiledMine.CompiledStep step, Iterable<BlockVector3> positions)
            throws WorldEditException {
        for (BlockVector3 position : positions) {
            if (step.refill() == Step.Refill.AIR && !session.getBlock(position).getBlockType().getMaterial().isAir())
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
                } else if (step.pattern() != null && region.region() instanceof CutRegion cut) {
                    // Through a mask: FAWE only knows its own region types
                    Mask mask = new RegionMask(cut);
                    if (step.refill() == Step.Refill.AIR)
                        mask = new MaskIntersection(mask, Masks.negate(new ExistingBlockMask(session)));
                    session.replaceBlocks(cut.getBoundingBox(), mask, step.pattern());
                } else if (step.pattern() != null && step.refill() == Step.Refill.AIR) {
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

    /**
     * Whether a step fills this position: a schematic's shape when filling one, else its whole region (a paste's air
     * replaces what was there too).
     */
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
                player.teleport(teleportTarget(compiled, steps, step, location));
                break;
            }
        }
    }

    /** Moves players out of sections a spread reset just filled (feet or head inside). */
    private static void moveOutOf(CompiledMine compiled, List<CompiledMine.CompiledStep> steps,
            List<Section> filled) {
        if (filled.isEmpty() || compiled.definition().settings().resetTeleport() == MineSettings.ResetTeleport.NONE)
            return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            Location location = player.getLocation();
            BlockVector3 feet = BlockVector3.at(location.getBlockX(), location.getBlockY(), location.getBlockZ());
            BlockVector3 head = feet.add(0, 1, 0);
            for (Section section : filled) {
                if (!section.step().region().world().getName().equals(location.getWorld().getName())
                        || !(section.fills(feet) || section.fills(head)))
                    continue;
                player.teleport(teleportTarget(compiled, steps, section.step(), location));
                break;
            }
        }
    }

    /**
     * On top of the step's region, or the mine's reset location. On top means above every region the reset fills
     * there, so a layer placed on the player's region (like an arena floor on its stone) doesn't bury them.
     */
    private static Location teleportTarget(CompiledMine compiled, List<CompiledMine.CompiledStep> steps,
            CompiledMine.CompiledStep step, Location location) {
        Location target = compiled.resetTeleportLocation();
        if (compiled.definition().settings().resetTeleport() == MineSettings.ResetTeleport.TOP || target == null) {
            target = location.clone();
            target.setY(step.region().region().getMaximumPoint().y() + 1);
            lift(steps, target);
        }
        return target;
    }

    /** Moves the spot up until neither the feet nor the head are in a region one of the steps fills. */
    private static void lift(List<CompiledMine.CompiledStep> steps, Location spot) {
        // A pass that moves lifts the spot above one more region, so steps.size() passes are enough
        for (int pass = 0; pass <= steps.size(); pass++) {
            boolean moved = false;
            for (CompiledMine.CompiledStep other : steps) {
                if (!other.places())
                    continue;
                int top = other.region().region().getMaximumPoint().y() + 1;
                if (top > spot.getY() && (other.region().contains(spot)
                        || other.region().contains(spot.clone().add(0, 1, 0)))) {
                    spot.setY(top);
                    moved = true;
                }
            }
            if (!moved)
                return;
        }
    }
}
