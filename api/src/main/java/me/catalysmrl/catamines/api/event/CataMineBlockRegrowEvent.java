package me.catalysmrl.catamines.api.event;

import me.catalysmrl.catamines.api.CataMine;
import org.bukkit.block.Block;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** A mined block grew back ({@code regenerate}), main thread. */
public class CataMineBlockRegrowEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final CataMine mine;
    private final Block block;

    public CataMineBlockRegrowEvent(CataMine mine, Block block) {
        this.mine = mine;
        this.block = block;
    }

    /** The mine (a view of it, see {@link CataMine}). */
    public CataMine getMine() {
        return mine;
    }

    /** The block, as it is now. */
    public Block getBlock() {
        return block;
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
