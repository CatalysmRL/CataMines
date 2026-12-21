package me.catalysmrl.catamines.reset;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One-off action bar texts (hits left, a full inventory, the {@code actionbar} action). The countdown, which is sent
 * again every second, waits a moment after one so it doesn't cover it right away.
 */
public final class ActionBars {

    /** How long the countdown leaves a player's action bar alone after another text. */
    private static final long HOLD_MILLIS = 2000;
    private static final Map<UUID, Long> held = new ConcurrentHashMap<>();
    /** The text each player got last through {@link #send}. */
    private static final Map<UUID, Component> last = new ConcurrentHashMap<>();

    private ActionBars() {
    }

    public static void send(Player player, Component text) {
        held.put(player.getUniqueId(), System.currentTimeMillis() + HOLD_MILLIS);
        last.put(player.getUniqueId(), text);
        player.sendActionBar(text);
    }

    /**
     * Empties the player's action bar right away if it still shows {@code text} (nothing else was sent through
     * {@link #send} since), and lets the countdown show again.
     */
    public static void clear(Player player, Component text) {
        if (!last.remove(player.getUniqueId(), text))
            return;
        held.remove(player.getUniqueId());
        player.sendActionBar(Component.empty());
    }

    /** Whether another text is showing in the player's action bar, so the countdown waits. */
    static boolean held(Player player) {
        Long until = held.get(player.getUniqueId());
        if (until == null)
            return false;
        if (until > System.currentTimeMillis())
            return true;
        held.remove(player.getUniqueId(), until);
        return false;
    }
}
