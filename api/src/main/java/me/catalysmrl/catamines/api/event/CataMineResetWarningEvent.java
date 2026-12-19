package me.catalysmrl.catamines.api.event;

import me.catalysmrl.catamines.api.CataMine;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** A warning time of a mine's reset timer passed ({@code warning-times} or an {@code on-warning} rule), main thread. Once per warning time. */
public class CataMineResetWarningEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final CataMine mine;
    private final long secondsLeft;

    public CataMineResetWarningEvent(CataMine mine, long secondsLeft) {
        this.mine = mine;
        this.secondsLeft = secondsLeft;
    }

    /** The mine (a view of it, see {@link CataMine}). */
    public CataMine getMine() {
        return mine;
    }

    /** Seconds until the reset. */
    public long getSecondsLeft() {
        return secondsLeft;
    }

    public String getMineName() {
        return mine.name();
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
