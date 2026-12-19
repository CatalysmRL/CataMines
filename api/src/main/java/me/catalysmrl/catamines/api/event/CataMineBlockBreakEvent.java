package me.catalysmrl.catamines.api.event;

import me.catalysmrl.catamines.api.CataMine;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/**
 * A player breaks a block of a mine (main thread), before the mine's {@code on-break} rules and custom drops.
 * Cancelling it skips those rules and drops; the block still breaks and still counts for blocks left. To stop the
 * break itself, cancel {@link #getBreakEvent()}.
 */
public class CataMineBlockBreakEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final CataMine mine;
    private final String variant;
    private final BlockBreakEvent breakEvent;
    private boolean cancelled;

    public CataMineBlockBreakEvent(Player player, CataMine mine, String variant, BlockBreakEvent breakEvent) {
        super(player);
        this.mine = mine;
        this.variant = variant;
        this.breakEvent = breakEvent;
    }

    /** The mine (a view of it, see {@link CataMine}). */
    public CataMine getMine() {
        return mine;
    }

    public String getMineName() {
        return mine.name();
    }

    /** The variant whose step placed the block. */
    public String getVariant() {
        return variant;
    }

    public Block getBlock() {
        return breakEvent.getBlock();
    }

    public BlockBreakEvent getBreakEvent() {
        return breakEvent;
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
