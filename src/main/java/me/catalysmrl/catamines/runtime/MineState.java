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

    public synchronized void recordReset(ResetPlan plan, long time, long blocks) {
        this.lastPlan = plan;
        this.lastReset = time;
        this.totalBlocks = blocks;
        this.remainingBlocks = blocks;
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
            long remainingBlocks) {
        this.cycles.clear();
        this.cycles.putAll(cycles);
        this.lastPlan = lastPlan;
        this.lastReset = lastReset;
        this.totalBlocks = totalBlocks;
        this.remainingBlocks = Math.min(remainingBlocks, totalBlocks);
    }
}
