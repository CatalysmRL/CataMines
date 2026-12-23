package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.engine.ResetPlanner;
import me.catalysmrl.catamines.model.MineDefinition;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * What a mine remembers between resets. Stored in {@code data/mines/<mine>.yml}, separate from the mine file, so
 * hand-written mine files only change when the mine itself is edited.
 * <p>
 * Thread-safe: block breaks (main thread) and resets (async with FAWE) both touch it.
 */
public final class MineState {

    private final Map<String, Integer> cycles = new HashMap<>();
    private ResetPlan lastPlan = ResetPlan.EMPTY;
    // The next reset, rolled ahead so warnings and placeholders know it. Null: not rolled yet
    private ResetPlan nextPlan;
    // The rolled plan that comes after a next reset forced to a variant. Null: the next reset isn't forced
    private ResetPlan planAfterForced;
    private long lastReset;
    private long created;
    private long totalBlocks;
    private long remainingBlocks;

    /** Cycle positions for {@code cycle} roll modes. Only use while holding this object's lock. */
    synchronized Map<String, Integer> cycles() {
        return cycles;
    }

    public synchronized Map<String, Integer> cyclesSnapshot() {
        return Map.copyOf(cycles);
    }

    public synchronized ResetPlan lastPlan() {
        return lastPlan;
    }

    /** Epoch millis of when the mine was created, 0 if not known. */
    public synchronized long created() {
        return created;
    }

    public synchronized void setCreated(long created) {
        this.created = created;
    }

    /** Epoch millis of the last reset, 0 if never. */
    public synchronized long lastReset() {
        return lastReset;
    }

    public synchronized long totalBlocks() {
        return totalBlocks;
    }

    public synchronized long remainingBlocks() {
        return remainingBlocks;
    }

    /** Blocks left in percent, 100 if the mine was never reset or is empty by design. */
    public synchronized double remainingPercent() {
        return totalBlocks <= 0 ? 100 : remainingBlocks * 100.0 / totalBlocks;
    }

    /**
     * The next reset's plan. Rolled once (updating stored cycle positions) and kept until that reset, so what
     * warnings announce is what comes. Rolled again if the mine was edited so it no longer fits, or its steps were
     * moved, added or removed ({@link #rollAgain}).
     */
    public synchronized ResetPlan nextPlan(MineDefinition mine, RandomGenerator random) {
        if (planAfterForced != null && !ResetPlanner.fits(nextPlan, mine)) {
            nextPlan = planAfterForced;
            planAfterForced = null;
        }
        if (nextPlan == null || !ResetPlanner.fits(nextPlan, mine))
            nextPlan = ResetPlanner.plan(mine, cycles, random);
        return nextPlan;
    }

    /** The next reset's plan if it was rolled already, else null. */
    public synchronized ResetPlan peekNextPlan() {
        return nextPlan;
    }

    /** Forgets what was rolled ahead, also a forced next variant, so the next reset is rolled from the mine as it is. */
    synchronized void rollAgain() {
        nextPlan = null;
        planAfterForced = null;
    }

    synchronized void setNextPlan(ResetPlan plan) {
        nextPlan = plan;
    }

    /** The plan for the reset that starts now: the one rolled ahead. The reset after it is rolled anew. */
    public synchronized ResetPlan takeNextPlan(MineDefinition mine, RandomGenerator random) {
        ResetPlan plan = nextPlan(mine, random);
        nextPlan = planAfterForced;
        planAfterForced = null;
        return plan;
    }

    /**
     * Makes the next reset fill only {@code variant} (it must exist). The plan rolled ahead comes after it.
     *
     * @return false if nothing changed: only this variant comes next already, or none of its steps were rolled
     */
    public synchronized boolean forceNextVariant(MineDefinition mine, String variant, RandomGenerator random) {
        ResetPlan rolled = nextPlan(mine, random);
        if (rolled.variants().equals(List.of(variant)))
            return false;
        ResetPlan forced = ResetPlanner.planVariant(mine, variant, cycles, random);
        if (forced.steps().isEmpty())
            return false;
        if (planAfterForced == null)
            planAfterForced = rolled;
        nextPlan = forced;
        return true;
    }

    /** The rolled plan that comes after a forced next reset, null if the next reset isn't forced. */
    synchronized ResetPlan planAfterForced() {
        return planAfterForced;
    }

    synchronized void setPlanAfterForced(ResetPlan plan) {
        planAfterForced = plan;
    }

    /**
     * A plan with only {@code variant}, for a reset forced to it. The plan rolled ahead stays for the reset after.
     */
    public synchronized ResetPlan rollVariant(MineDefinition mine, String variant, RandomGenerator random) {
        return ResetPlanner.planVariant(mine, variant, cycles, random);
    }

    /** After a variant was renamed: the last reset and the variant's step cycle keep pointing at it. */
    public synchronized void renameVariant(String from, String to) {
        lastPlan = renamed(lastPlan, from, to);
        if (nextPlan != null)
            nextPlan = renamed(nextPlan, from, to);
        if (planAfterForced != null)
            planAfterForced = renamed(planAfterForced, from, to);
        Integer cycle = cycles.remove(ResetPlanner.stepsCycleKey(from));
        if (cycle != null)
            cycles.put(ResetPlanner.stepsCycleKey(to), cycle);
    }

    /**
     * After two steps of a variant swapped places: the last reset keeps pointing at the same steps. The next
     * one is rolled again, as the mine's steps changed ({@link #rollAgain}).
     */
    public synchronized void swapSteps(String variant, int a, int b) {
        lastPlan = swapped(lastPlan, variant, a, b);
    }

    private static ResetPlan renamed(ResetPlan plan, String from, String to) {
        return new ResetPlan(plan.steps().stream()
                .map(ref -> ref.variant().equals(from) ? new ResetPlan.StepRef(to, ref.index()) : ref).toList());
    }

    private static ResetPlan swapped(ResetPlan plan, String variant, int a, int b) {
        return new ResetPlan(plan.steps().stream().map(ref -> {
            if (!ref.variant().equals(variant))
                return ref;
            return ref.index() == a ? new ResetPlan.StepRef(variant, b)
                    : ref.index() == b ? new ResetPlan.StepRef(variant, a) : ref;
        }).toList());
    }

    public synchronized void recordReset(ResetPlan plan, long time, long blocks) {
        this.lastPlan = plan;
        this.lastReset = time;
        this.totalBlocks = blocks;
        this.remainingBlocks = blocks;
        this.placed.clear(); // the reset filled over them
    }

    // ---- Blocks players placed ----

    /** A block position. */
    public record Pos(String world, int x, int y, int z) {
    }

    /** At most this many placed blocks are remembered per mine; more are treated like mine blocks. */
    public static final int MAX_PLACED = 100_000;

    /** Blocks players placed in the mine since the last reset, with their type id ({@code minecraft:stone}). */
    private final Map<Pos, String> placed = new HashMap<>();

    /** Remembers a block a player placed. */
    public synchronized void placed(Pos pos, String type) {
        if (placed.size() < MAX_PLACED || placed.containsKey(pos))
            placed.put(pos, type);
    }

    /** Whether a player placed this block (and it's still the type they placed). */
    public synchronized boolean isPlaced(Pos pos, String type) {
        return type.equals(placed.get(pos));
    }

    /** Forgets a placed block (it was broken). */
    public synchronized void unplaced(Pos pos) {
        placed.remove(pos);
    }

    synchronized Map<Pos, String> placedBlocks() {
        return placed;
    }

    public synchronized int placedCount() {
        return placed.size();
    }

    /** A reset started: the timer starts over from here, while the mine still fills. */
    public synchronized void resetStarted(long time) {
        this.lastReset = time;
    }

    /** A reset was skipped (cancelled by another plugin): the timer starts over, the blocks stay as they are. */
    public synchronized void skipReset(long time) {
        this.lastReset = time;
    }

    /** @return blocks left after the break */
    public synchronized long blockBroken() {
        if (remainingBlocks > 0)
            remainingBlocks--;
        return remainingBlocks;
    }

    synchronized void load(Map<String, Integer> cycles, ResetPlan lastPlan, long lastReset, long totalBlocks,
            long remainingBlocks, Map<Pos, String> placed) {
        this.placed.clear();
        this.placed.putAll(placed);
        this.cycles.clear();
        this.cycles.putAll(cycles);
        this.lastPlan = lastPlan;
        this.lastReset = lastReset;
        this.totalBlocks = totalBlocks;
        this.remainingBlocks = Math.min(remainingBlocks, totalBlocks);
    }
}
