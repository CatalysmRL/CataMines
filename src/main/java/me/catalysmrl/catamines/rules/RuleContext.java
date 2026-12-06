package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.engine.rules.Placeholders;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.Variables;
import me.catalysmrl.catamines.utils.helper.CompatibilityProvider;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;

/**
 * Everything a rule can see when a trigger fires.
 *
 * @param player     the player that caused the event ({@code @trigger}); null for e.g. {@code on-reset}
 * @param location   where it happened: the broken block, or the mine's first region for resets
 * @param blockType  the broken block's type id (like {@code minecraft:diamond_ore}); null if no block
 * @param breakEvent the break event, for actions like {@code canceldrops}; null for other triggers
 * @param extra      trigger-specific placeholders, like {@code warning.time}
 */
public record RuleContext(String trigger, Mine mine, CompiledMine compiled, @Nullable String variant,
        @Nullable Player player, Location location, @Nullable String blockType,
        @Nullable BlockBreakEvent breakEvent, Map<String, String> extra) {

    public RuleContext {
        extra = Map.copyOf(extra);
    }

    /** The same context with more trigger-specific placeholders. */
    public RuleContext withExtra(Map<String, String> more) {
        Map<String, String> merged = new java.util.HashMap<>(extra);
        merged.putAll(more);
        return new RuleContext(trigger, mine, compiled, variant, player, location, blockType, breakEvent, merged);
    }

    /** The same context once the event is over (after a delay), so nothing changes the finished event. */
    public RuleContext later() {
        return breakEvent == null ? this
                : new RuleContext(trigger, mine, compiled, variant, player, location, blockType, null, extra);
    }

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
            case "mine.players" -> String.valueOf(org.bukkit.Bukkit.getOnlinePlayers().stream()
                    .filter(p -> compiled.contains(p.getLocation())).count());
            case "variant.name" -> variant;
            case "block.type" -> blockType == null ? null : blockType.substring(blockType.indexOf(':') + 1)
                    .toLowerCase(Locale.ROOT);
            case "block.x" -> String.valueOf(location.getBlockX());
            case "block.y" -> String.valueOf(location.getBlockY());
            case "block.z" -> String.valueOf(location.getBlockZ());
            case "mine.next-reset", "mine.next-reset-short", "mine.next-reset-long", "mine.next-reset-seconds" -> {
                OptionalLong seconds = CataMines.getInstance().getResetScheduler()
                        .secondsUntilReset(mine, System.currentTimeMillis());
                if (seconds.isEmpty())
                    yield "-";
                yield key.endsWith("-seconds") ? String.valueOf(seconds.getAsLong())
                        : time(seconds.getAsLong(), key.substring("mine.next-reset".length()), target);
            }
            case "warning.time", "warning.time-short", "warning.time-long" -> {
                String seconds = extra.get("warning.seconds");
                yield seconds == null ? null
                        : time(Long.parseLong(seconds), key.substring("warning.time".length()), target);
            }
            default -> key.startsWith("var.") ? variable(key.substring(4), target) : extra.get(key);
        };
    }

    /** {@code <var.scope.name>}: the value, or 0 if it isn't set. */
    private @Nullable String variable(String written, @Nullable Target target) {
        Variables.Ref ref;
        try {
            ref = Variables.parse(written);
        } catch (IllegalArgumentException e) {
            return null;
        }
        String value = CataMines.getInstance().getVariables().get(ref, mine.name(), playerId(target));
        return value == null ? "0" : value;
    }

    /** The player whose variables {@code player.} scopes use: the target's, else the trigger's. */
    public @Nullable java.util.UUID playerId(@Nullable Target target) {
        Player p = target != null && target.player() != null ? target.player() : player;
        return p == null ? null : p.getUniqueId();
    }

    /** @param style "", "-short" or "-long", in the language of the target (or trigger) player */
    private String time(long seconds, String style, @Nullable Target target) {
        Player viewer = target != null && target.player() != null ? target.player() : player;
        return Lang.get().time(seconds, style.isEmpty() ? "clock" : style.substring(1), viewer);
    }

    /** Who or where an action applies to. {@code player} is null for location-only targets. */
    public record Target(@Nullable Player player, Location location) {
    }
}
