package me.catalysmrl.catamines.api;

/** Why a mine resets. Available to rules as {@code <reset.cause>} (lower case). */
public enum ResetCause {
    /** The mine's reset timer ran out. */
    TIMER,
    /** Fewer blocks are left than {@code remaining-below}. */
    REMAINING,
    /** {@code /cm reset}, also from the menu. */
    COMMAND,
    /** Another plugin, through {@code CataMines.getInstance().getResetter().reset(mine, ResetCause.PLUGIN)}. */
    PLUGIN
}
