package me.catalysmrl.catamines.rules;

import me.catalysmrl.catamines.CataMines;
import me.catalysmrl.catamines.engine.rules.Placeholders;
import me.catalysmrl.catamines.lang.Lang;
import me.catalysmrl.catamines.lang.LegacyColors;
import me.catalysmrl.catamines.lang.SafeText;
import me.catalysmrl.catamines.runtime.Mine;
import me.catalysmrl.catamines.runtime.Variables;
import me.catalysmrl.catamines.utils.helper.CompatibilityProvider;
import me.catalysmrl.catamines.worldedit.CompiledMine;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.block.Block;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.regex.Matcher;

/**
 * Everything a rule can see when a trigger fires.
 *
 * @param player     the player that caused the event ({@code @trigger}); null for e.g. {@code on-reset}
 * @param location   where it happened: the broken block, or the mine's first region for resets
 * @param blockType  the broken block's type id (like {@code minecraft:diamond_ore}); null if no block
 * @param event      the break, place or interact event, for actions like {@code cancel} and {@code canceldrops};
 *                   null for other triggers and once the event is over
 * @param extra      trigger-specific placeholders, like {@code warning.time}
 */
public record RuleContext(String trigger, Mine mine, CompiledMine compiled, @Nullable String variant,
        @Nullable Player player, Location location, @Nullable String blockType,
        @Nullable Event event, Map<String, String> extra) {

    public RuleContext {
        extra = Map.copyOf(extra);
    }

    /** The block the event is about (broken, placed or clicked), or null without one. */
    public @Nullable Block eventBlock() {
        if (event instanceof BlockEvent blockEvent)
            return blockEvent.getBlock();
        return event instanceof PlayerInteractEvent interact ? interact.getClickedBlock() : null;
    }

    /** The same context with more trigger-specific placeholders. */
    public RuleContext withExtra(Map<String, String> more) {
        Map<String, String> merged = new HashMap<>(extra);
        merged.putAll(more);
        return new RuleContext(trigger, mine, compiled, variant, player, location, blockType, event, merged);
    }

    /** The same context once the event is over (after a delay), so nothing changes the finished event. */
    public RuleContext later() {
        return event == null ? this
                : new RuleContext(trigger, mine, compiled, variant, player, location, blockType, null, extra);
    }

    /** The {@code @trigger} target: the player, or "nobody" at the event location. */
    public Target triggerTarget() {
        return new Target(player, player != null ? player.getLocation() : location);
    }

    /**
     * Where a rule call keeps the {@link #resolveText} form of {@code param.x} (as {@code text:param.x}). Placeholders
     * can't contain {@code :}, so rules only see the plain form.
     */
    public static final String TEXT_FORM = "text:";
    /** Own placeholders that can hold what a player wrote (on a name tag). */
    private static final Set<String> TYPED_BY_PLAYERS = Set.of("mob.name", "killer.name");
    /** Stands in for {@code %} in values put in, so PlaceholderAPI doesn't read placeholders inside values. */
    private static final char PERCENT = '';

    /**
     * Replaces CataMines placeholders, then PlaceholderAPI ones (for the target's player, else the trigger). For
     * commands, numbers, items and the like; text shown to players goes through {@link #resolveText}. PlaceholderAPI
     * values lose quotes, brackets and backslashes ({@link SafeText#inArgument}): they can be written by players
     * and must not change what a command or item string means.
     */
    public String resolve(String text, @Nullable Target target) {
        return resolve(text, target, false);
    }

    /**
     * Like {@link #resolve}, for text shown as a message: the result is MiniMessage for
     * {@link Lang#parseResolved}. The text's own {@code &} codes and tags work, the values put in stay plain text
     * (see {@link SafeText}). Only the mine's display name and {@code <param.x>} (texts written by admins) keep
     * their formatting.
     */
    public String resolveText(String text, @Nullable Target target) {
        return resolve(LegacyColors.toMiniMessage(text), target, true);
    }

    private String resolve(String text, @Nullable Target target, boolean forText) {
        String resolved = Placeholders.apply(text, key -> {
            String value = forText ? textPlaceholder(key, target) : placeholder(key, target);
            // Another plugin's values and mob names can hold what players typed: they mustn't change what a
            // command means
            if (!forText && value != null && (externalPlaceholder(key) != null || TYPED_BY_PLAYERS.contains(key)))
                value = SafeText.inArgument(value);
            return value == null ? null : value.replace('%', PERCENT);
        });
        if (CompatibilityProvider.isPapiEnabled() && resolved.indexOf('%') >= 0) {
            Player papiPlayer = target != null && target.player() != null ? target.player() : player;
            // One placeholder at a time, so a value is never read again as a placeholder or escaped twice
            Matcher m = PlaceholderAPI.getPlaceholderPattern().matcher(resolved);
            StringBuilder sb = new StringBuilder();
            while (m.find()) {
                String value = PlaceholderAPI.setPlaceholders(papiPlayer, m.group());
                if (!value.equals(m.group()))
                    value = forText ? SafeText.colored(value) : SafeText.inArgument(value);
                m.appendReplacement(sb, Matcher.quoteReplacement(value.replace('%', PERCENT)));
            }
            m.appendTail(sb);
            resolved = sb.toString();
        }
        return resolved.replace(PERCENT, '%');
    }

    private @Nullable String textPlaceholder(String key, @Nullable Target target) {
        if (key.equals("mine.display-name")) {
            Player viewer = target != null && target.player() != null ? target.player() : player;
            return Lang.get().nameAsMiniMessage(mine.definition().displayName(), viewer);
        }
        if (key.startsWith("param.") && extra.containsKey(TEXT_FORM + key))
            return extra.get(TEXT_FORM + key);
        String value = placeholder(key, target);
        return value == null ? null : SafeText.plain(value);
    }

    private @Nullable String placeholder(String key, @Nullable Target target) {
        return switch (key) {
            case "trigger.name" -> player == null ? null : player.getName();
            case "trigger.uuid" -> player == null ? null : player.getUniqueId().toString();
            case "stats.blocks" -> player == null ? null
                    : String.valueOf(CataMines.getInstance().getStats().blocks(player.getUniqueId(), null));
            case "stats.mine-blocks" -> player == null ? null
                    : String.valueOf(CataMines.getInstance().getStats().blocks(player.getUniqueId(), mine.name()));
            case "stats.mine-total" -> String.valueOf(CataMines.getInstance().getStats().total(mine.name()));
            case "target.name" -> target == null || target.player() == null ? null : target.player().getName();
            case "mine.name" -> mine.name();
            case "mine.display-name" -> mine.definition().displayName();
            case "mine.remaining" -> String.valueOf(mine.state().remainingBlocks());
            case "mine.total" -> String.valueOf(mine.state().totalBlocks());
            case "mine.mined" -> String.valueOf(mine.state().totalBlocks() - mine.state().remainingBlocks());
            case "mine.remaining-percent" -> String.valueOf(Math.round(mine.state().remainingPercent()));
            case "mine.players" -> String.valueOf(Bukkit.getOnlinePlayers().stream()
                    .filter(p -> compiled.contains(p.getLocation())).count());
            case "variant.name" -> variant;
            case "mine.variant" -> String.join(", ", mine.currentPlan().variants());
            case "mine.next-variant" -> String.join(", ", CataMines.getInstance().getResetter().nextPlan(mine).variants());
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
            case "mine.players-near" -> playersNear(10);
            default -> key.startsWith("var.") ? variable(key.substring(4), target)
                    : key.startsWith("mine.players-near-") ? playersNear(key.substring("mine.players-near-".length()))
                    : extra.containsKey(key) ? extra.get(key)
                    : external(key, target);
        };
    }

    /** {@code <mine.players-near-20>}: players within that many blocks of the mine (inside counts too). */
    private @Nullable String playersNear(String distance) {
        try {
            return playersNear(Math.clamp(Double.parseDouble(distance), 0, 1000));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String playersNear(double distance) {
        return String.valueOf(Bukkit.getOnlinePlayers().stream()
                .filter(p -> compiled.isNear(p.getLocation(), distance)).count());
    }

    /** Another plugin's placeholder ({@code <prefix.key>}), raw; null if there's none or it failed. */
    private @Nullable String external(String key, @Nullable Target target) {
        RuleComponents.Placeholder placeholder = externalPlaceholder(key);
        if (placeholder == null)
            return null;
        try {
            return placeholder.value(this, target, key.substring(key.indexOf('.') + 1));
        } catch (RuntimeException e) {
            CataMines.getInstance().getLogger().log(Level.WARNING,
                    "The placeholder <" + key + "> of another plugin failed", e);
            return null;
        }
    }

    private static @Nullable RuleComponents.Placeholder externalPlaceholder(String key) {
        int dot = key.indexOf('.');
        CataMines plugin = CataMines.getInstance();
        return dot <= 0 || plugin == null || plugin.getRuleRegistry() == null ? null
                : plugin.getRuleRegistry().placeholder(key.substring(0, dot));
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
    public @Nullable UUID playerId(@Nullable Target target) {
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
