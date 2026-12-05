package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.engine.ResetPlan;
import me.catalysmrl.catamines.model.MineDefinition;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/** A loaded mine: its current definition plus runtime state. Edits replace the (immutable) definition. */
public final class Mine {

    private volatile MineDefinition definition;
    private final MineState state;
    private final AtomicBoolean resetting = new AtomicBoolean();
    // The plan a running reset is placing (resets can take a while without FAWE)
    private volatile @Nullable ResetPlan placing;

    Mine(MineDefinition definition, MineState state) {
        this.definition = Objects.requireNonNull(definition);
        this.state = Objects.requireNonNull(state);
    }

    public String name() {
        return definition.name();
    }

    public MineDefinition definition() {
        return definition;
    }

    void setDefinition(MineDefinition definition) {
        this.definition = Objects.requireNonNull(definition);
    }

    public MineState state() {
        return state;
    }

    /** @return false if a reset is already running */
    public boolean tryStartReset() {
        return resetting.compareAndSet(false, true);
    }

    /** The running reset has rolled {@code plan} and starts placing it. */
    public void placing(ResetPlan plan) {
        placing = plan;
    }

    public void finishReset() {
        placing = null;
        resetting.set(false);
    }

    /**
     * What the mine's blocks came from: the plan a running reset is placing, else the last reset's. While a reset
     * runs, parts it hasn't reached yet still hold older blocks; {@link ResetPlan#sourceOf} then falls back to other
     * steps and variants.
     */
    public ResetPlan currentPlan() {
        ResetPlan plan = placing;
        return plan != null ? plan : state.lastPlan();
    }

    public boolean isResetting() {
        return resetting.get();
    }
}
