package me.catalysmrl.catamines.runtime;

import me.catalysmrl.catamines.model.MineDefinition;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/** A loaded mine: its current definition plus runtime state. Edits replace the (immutable) definition. */
public final class Mine {

    private volatile MineDefinition definition;
    private final MineState state;
    private final AtomicBoolean resetting = new AtomicBoolean();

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

    public void finishReset() {
        resetting.set(false);
    }

    public boolean isResetting() {
        return resetting.get();
    }
}
