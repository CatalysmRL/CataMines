package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.engine.ResetPlanner;
import me.catalysmrl.catamines.model.MineDefinition;

import java.util.HashMap;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * What a mine remembers between resets. Stored in {@code data/<mine>.yml}, separate from the mine file, so
 * hand-written mine files only change when the mine itself is edited.
 * <p>
 * Thread-safe: block breaks (main thread) and resets (async with FAWE) both touch it.
 */
public final class MineState {

    private final Map<String, Integer> cycles = new HashMap<>();
    private ResetPlan lastPlan = ResetPlan.EMPTY;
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

    /** Rolls the next reset, updating stored cycle positions. */
    public synchronized ResetPlan rollPlan(MineDefinition mine, RandomGenerator random) {
        return ResetPlanner.plan(mine, cycles, random);
    }

    /** After a variant was renamed: the last reset and the variant's step cycle keep pointing at it. */
    public synchronized void renameVariant(String from, String to) {
        lastPlan = new ResetPlan(lastPlan.steps().stream()
                .map(ref -> ref.variant().equals(from) ? new ResetPlan.StepRef(to, ref.index()) : ref).toList());
        Integer cycle = cycles.remove(ResetPlanner.stepsCycleKey(from));
        if (cycle != null)
            cycles.put(ResetPlanner.stepsCycleKey(to), cycle);
    }

    /** After two steps of a variant swapped places: the last reset keeps pointing at the same steps. */
    public synchronized void swapSteps(String variant, int a, int b) {
        lastPlan = new ResetPlan(lastPlan.steps().stream().map(ref -> {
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
