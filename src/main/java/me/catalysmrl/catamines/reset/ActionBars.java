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

    private ActionBars() {
    }

    public static void send(Player player, Component text) {
        held.put(player.getUniqueId(), System.currentTimeMillis() + HOLD_MILLIS);
        player.sendActionBar(text);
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
