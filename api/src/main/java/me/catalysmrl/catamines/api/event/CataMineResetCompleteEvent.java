package me.catalysmrl.catamines.api.event;

import me.catalysmrl.catamines.api.ResetCause;
import me.catalysmrl.catamines.api.CataMine;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/** A mine has been reset and filled (main thread), right after its {@code on-reset} rules ran. */
public class CataMineResetCompleteEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final CataMine mine;
    private final ResetCause cause;
    private final List<String> variants;
    private final long blocks;

    public CataMineResetCompleteEvent(CataMine mine, ResetCause cause, List<String> variants, long blocks) {
        this.mine = mine;
        this.cause = cause;
        this.variants = List.copyOf(variants);
        this.blocks = blocks;
    }

    /** The mine (a view of it, see {@link CataMine}). */
    public CataMine getMine() {
        return mine;
    }

    public String getMineName() {
        return mine.name();
    }

    public ResetCause getCause() {
        return cause;
    }

    /** The variants this reset rolled (usually one). */
    public List<String> getVariants() {
        return variants;
    }

    /** How many blocks the mine has now (its blocks-left count starts here). */
    public long getBlocks() {
        return blocks;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
