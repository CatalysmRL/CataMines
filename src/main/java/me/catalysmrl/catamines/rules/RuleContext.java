package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.engine.rules.Placeholders;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.utils.helper.CompatibilityProvider;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Everything a rule can see when a trigger fires.
 *
 * @param player     the player that caused the event ({@code @trigger}); null for e.g. {@code on-reset}
 * @param location   where it happened: the broken block, or the mine's first region for resets
 * @param blockType  the broken block's type id (like {@code minecraft:diamond_ore}); null if no block
 * @param breakEvent the break event, for actions like {@code canceldrops}; null for other triggers
 */
public record RuleContext(String trigger, Mine mine, CompiledMine compiled, @Nullable String variant,
        @Nullable Player player, Location location, @Nullable String blockType,
        @Nullable BlockBreakEvent breakEvent) {

    /** The {@code @trigger} target: the player, or "nobody" at the event location. */
    public Target triggerTarget() {
        return new Target(player, player != null ? player.getLocation() : location);
    }

    /** Replaces CataMines placeholders, then PlaceholderAPI ones (for the target's player, else the trigger). */
    public String resolve(String text, @Nullable Target target) {
        String resolved = Placeholders.apply(text, key -> placeholder(key, target));
        Player papiPlayer = target != null && target.player() != null ? target.player() : player;
        if (CompatibilityProvider.isPapiEnabled() && resolved.indexOf('%') >= 0)
            resolved = PlaceholderAPI.setPlaceholders(papiPlayer, resolved);
        return resolved;
    }

    private @Nullable String placeholder(String key, @Nullable Target target) {
        return switch (key) {
            case "trigger.name" -> player == null ? null : player.getName();
            case "trigger.uuid" -> player == null ? null : player.getUniqueId().toString();
            case "target.name" -> target == null || target.player() == null ? null : target.player().getName();
            case "mine.name" -> mine.name();
            case "mine.display-name" -> mine.definition().displayName();
            case "mine.remaining" -> String.valueOf(mine.state().remainingBlocks());
            case "mine.total" -> String.valueOf(mine.state().totalBlocks());
            case "mine.remaining-percent" -> String.valueOf(Math.round(mine.state().remainingPercent()));
            case "variant.name" -> variant;
            case "block.type" -> blockType == null ? null : blockType.substring(blockType.indexOf(':') + 1)
                    .toLowerCase(Locale.ROOT);
            case "block.x" -> String.valueOf(location.getBlockX());
            case "block.y" -> String.valueOf(location.getBlockY());
            case "block.z" -> String.valueOf(location.getBlockZ());
            default -> null;
        };
    }

    /** Who or where an action applies to. {@code player} is null for location-only targets. */
    public record Target(@Nullable Player player, Location location) {
    }
}
