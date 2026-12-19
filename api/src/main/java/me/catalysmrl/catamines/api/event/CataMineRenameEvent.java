package me.catalysmrl.catamines.api.event;

import me.catalysmrl.catamines.api.CataMine;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** A mine was renamed, main thread. */
public class CataMineRenameEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final CataMine mine;
    private final String oldName;

    public CataMineRenameEvent(CataMine mine, String oldName) {
        this.mine = mine;
        this.oldName = oldName;
    }

    /** The mine under its new name. */
    public CataMine getMine() {
        return mine;
    }

    /** Its name before. */
    public String getOldName() {
        return oldName;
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
