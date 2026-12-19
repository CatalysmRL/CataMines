package me.catalysmrl.catamines.api.rules;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Who or where a rule action applies to: a player (at their location), or only a location.
 *
 * @param player   the player, null for a location-only target
 * @param location where
 */
public record RuleTarget(@Nullable Player player, Location location) {

    public RuleTarget {
        Objects.requireNonNull(location);
    }

    public static RuleTarget of(Player player) {
        return new RuleTarget(player, player.getLocation());
    }

    public static RuleTarget of(Location location) {
        return new RuleTarget(null, location);
    }
}
