package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.Optional;

/**
 * When a mine resets. Any condition that is met triggers a reset; with none, the mine only resets manually.
 *
 * @param timer          time between resets
 * @param remainingBelow percentage (0-100) of blocks left below which the mine resets
 */
public record ResetConditions(@Nullable Duration timer, @Nullable Double remainingBelow) {

    public static final ResetConditions NONE = new ResetConditions(null, null);

    public ResetConditions withTimer(@Nullable Duration timer) {
        return new ResetConditions(timer, remainingBelow);
    }

    public ResetConditions withRemainingBelow(@Nullable Double remainingBelow) {
        return new ResetConditions(timer, remainingBelow);
    }

    public Optional<Duration> timerOptional() {
        return Optional.ofNullable(timer);
    }

    public Optional<Double> remainingBelowOptional() {
        return Optional.ofNullable(remainingBelow);
    }
}
