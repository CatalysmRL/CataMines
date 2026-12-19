package me.catalysmrl.catamines.api;

import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;

/**
 * A mine, as other plugins see it. It's a live view by name: every call reads the mine as it is now (after edits,
 * resets and {@code /cm reload}). If the mine is deleted or renamed, its methods throw
 * {@link IllegalStateException}; check {@link #exists()} or get it again with {@link CataMinesApi#mine(String)}.
 * <p>
 * Call it from the main server thread.
 */
public interface CataMine {

    /** The mine's name (its file name and what commands use). */
    String name();

    /** Whether the mine still exists under this name. */
    boolean exists();

    /** The display name as written in the mine file (MiniMessage or {@code &} codes), the name if it has none. */
    String displayName();

    /** The display name as text, in the language of {@code viewer} (null: the server's). */
    Component displayName(@Nullable CommandSender viewer);

    /** The names of the mine's regions. */
    List<String> regions();

    /** Whether the location is inside one of the mine's regions. */
    boolean contains(Location location);

    /** The players inside the mine's regions now. */
    Collection<Player> players();

    /** Blocks the last reset placed (in all regions). */
    long blocksTotal();

    /** Blocks left of those (mined blocks are subtracted). */
    long blocksLeft();

    /** Blocks left in percent of {@link #blocksTotal()}, 0 to 100. */
    double percentLeft();

    /** Seconds until the mine's timer resets it; empty if it has no timer or the timer is paused. */
    OptionalLong secondsUntilReset();

    /** When the mine was last reset; empty if it never was. */
    Optional<Instant> lastReset();

    /** The variants the last reset picked (one, or more with {@code variants-roll: each-region}). */
    List<String> currentVariants();

    /** The names of all the mine's variants. */
    List<String> variants();

    /** Whether the mine is filling right now. */
    boolean isResetting();

    /**
     * Resets the mine now ({@link ResetCause#PLUGIN}). Fires {@link me.catalysmrl.catamines.api.event.CataMineResetEvent}
     * like any reset. The future completes on the main thread once the mine is filled; it fails if the mine can't
     * be reset (a world isn't loaded, a block can't be read).
     */
    CompletableFuture<ResetResult> reset();

    /**
     * Like {@link #reset()}, with this variant instead of a rolled one.
     *
     * @throws IllegalArgumentException if the mine has no such variant
     */
    CompletableFuture<ResetResult> reset(String variant);
}
