package me.catalysmrl.catamines.api.event;

import me.catalysmrl.catamines.api.ResetCause;
import me.catalysmrl.catamines.runtime.Mine;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * A mine is about to reset (main thread). Cancelling it skips this reset; a timer reset then waits for the next
 * full timer cycle.
 */
public class CataMineResetEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Mine mine;
    private final ResetCause cause;
    private boolean cancelled;

    public CataMineResetEvent(Mine mine, ResetCause cause) {
        this.mine = mine;
        this.cause = cause;
    }

    public Mine getMine() {
        return mine;
    }

    public String getMineName() {
        return mine.name();
    }

    public ResetCause getCause() {
        return cause;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
