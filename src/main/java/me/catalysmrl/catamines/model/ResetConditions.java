package me.catalysmrl.catamines.model;

import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.Optional;

/**
 * When a mine resets. Any condition that is met triggers a reset; with none, the mine only resets manually.
 *
 * @param timer     time between resets
 * @param remaining the mine resets once this many blocks (or this percent of them) or fewer are left
 */
public record ResetConditions(@Nullable Duration timer, @Nullable BlocksLeft remaining) {

    public static final ResetConditions NONE = new ResetConditions(null, null);

    public ResetConditions withTimer(@Nullable Duration timer) {
        return new ResetConditions(timer, remaining);
    }

    public ResetConditions withRemaining(@Nullable BlocksLeft remaining) {
        return new ResetConditions(timer, remaining);
    }

    public Optional<Duration> timerOptional() {
        return Optional.ofNullable(timer);
    }

    public Optional<BlocksLeft> remainingOptional() {
        return Optional.ofNullable(remaining);
    }
}
