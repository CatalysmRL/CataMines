package me.catalysmrl.catamines.api.event;

import me.catalysmrl.catamines.api.CataMine;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** A mine's settings, regions or blocks were changed and saved (by a command, the menu or an undo), main thread. */
public class CataMineChangeEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final CataMine mine;

    public CataMineChangeEvent(CataMine mine) {
        this.mine = mine;
    }

    /** The mine, as it is now. */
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
