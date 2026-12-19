package me.catalysmrl.catamines.api;

/** How a reset asked for with {@link CataMine#reset()} ended. */
public enum ResetResult {
    /** The mine was reset and filled. */
    RESET,
    /** The mine was already resetting; nothing more happened. */
    ALREADY_RESETTING,
    /** A listener of {@link me.catalysmrl.catamines.api.event.CataMineResetEvent} cancelled it. */
    CANCELLED
}
