package me.catalysmrl.catamines.api.event;

import me.catalysmrl.catamines.api.CataMine;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** A mine was created (by a command, the menu, a copy or an undo), main thread. */
public class CataMineCreateEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final CataMine mine;

    public CataMineCreateEvent(CataMine mine) {
        this.mine = mine;
    }

    /** The new mine. */
    public CataMine getMine() {
        return mine;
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
